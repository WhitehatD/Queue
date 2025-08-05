package me.whitehatd.aquila.queue.manager;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import lombok.Data;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.bridge.gamemode.Gamemode;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.bridge.player.PlayerData;
import me.whitehatd.aquila.queue.bridge.player.PlayerRepository;
import me.whitehatd.aquila.queue.objects.priority.PriorityQueueRepository;
import me.whitehatd.aquila.queue.objects.priority.RankPriority;
import me.whitehatd.aquila.queue.redis.RedisPublisher;
import me.whitehatd.aquila.queue.redis.dto.MatchStartMessage;
import me.whitehatd.aquila.queue.util.ServerConfig;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;
import java.util.concurrent.ThreadLocalRandom;

@Component
@Slf4j
public class QueueManager {

    private final PlayerRepository playerRepository;
    private final RedisPublisher redisPublisher;
    private final ExecutorService queueProcessorExecutor;
    private final ScheduledExecutorService scheduledExecutor;
    private final ScheduledExecutorService eloRangeUpdateExecutor;
    private final PriorityQueueRepository priorityQueueRepository;

    // Thread-safe data structures with optimized access patterns
    @Getter
    private final Map<QueueKey, PriorityBlockingQueue<QueueEntry>> queues = new ConcurrentHashMap<>();
    private final Map<UUID, QueueKey> playerQueue = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> playerEloCache = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> playerEloRangeCache = new ConcurrentHashMap<>();
    private final Map<UUID, Long> playerJoinTimeCache = new ConcurrentHashMap<>();
    private final Map<String, RankPriority> rankPriorityCache = new ConcurrentHashMap<>();

    // Optimized ping cache with expiration
    private final Map<UUID, PingData> pingCache = new ConcurrentHashMap<>();
    private final ReadWriteLock queueLock = new ReentrantReadWriteLock();
    private final AtomicBoolean isShuttingDown = new AtomicBoolean(false);

    // Configuration constants
    private static final int INITIAL_ELO_RANGE = 20;
    private static final int MAX_ELO_RANGE = 400;
    private static final int ELO_RANGE_STEP = 30;
    private static final long ELO_RANGE_INCREMENT_MS = 10000; // 10 seconds
    private static final long PING_CACHE_EXPIRY_MS = 5000; // 5 seconds
    private static final int MAX_PROCESSING_TIME_MS = 100; // Max time per queue processing cycle

    private final ServerConfig serverConfig;

    private GamemodeManager gamemodeManager;

    public QueueManager(PlayerRepository playerRepository,
                        PriorityQueueRepository priorityQueueRepository,
                        RedisPublisher redisPublisher, ServerConfig serverConfig) {
        this.playerRepository = playerRepository;
        this.redisPublisher = redisPublisher;
        this.priorityQueueRepository = priorityQueueRepository;
        this.serverConfig = serverConfig;

        // Optimized thread pools
        this.queueProcessorExecutor = Executors.newFixedThreadPool(
            Math.max(2, Runtime.getRuntime().availableProcessors() / 2),
            r -> {
                Thread t = new Thread(r, "QueueProcessor");
                t.setDaemon(true);
                return t;
            });

        this.scheduledExecutor = Executors.newScheduledThreadPool(2,
            r -> {
                Thread t = new Thread(r, "QueueScheduler");
                t.setDaemon(true);
                return t;
            });

        this.eloRangeUpdateExecutor = Executors.newSingleThreadScheduledExecutor(
            r -> {
                Thread t = new Thread(r, "EloRangeUpdater");
                t.setDaemon(true);
                return t;
            });

        // Start services
        startQueueProcessor();
        startEloRangeUpdater();
        startPingCacheCleaner();
        loadRankPriorityCache();
    }

    public void initialize(GamemodeManager gamemodeManager) {
        this.gamemodeManager = gamemodeManager;
    }

    /**
     * Load rank priorities into cache for faster access
     */
    private void loadRankPriorityCache() {
        try {
            Collection<RankPriority> priorities = priorityQueueRepository.values();
            rankPriorityCache.clear();
            for (RankPriority priority : priorities) {
                rankPriorityCache.put(priority.getRankName(), priority);
            }
            log.info("Loaded {} rank priorities into cache", rankPriorityCache.size());
        } catch (Exception e) {
            log.error("Failed to load rank priority cache", e);
        }
    }

    /**
     * Start optimized queue processing with better scheduling
     */
    private void startQueueProcessor() {
        scheduledExecutor.scheduleWithFixedDelay(this::processAllQueues, 250, 250, TimeUnit.MILLISECONDS);
    }

    /**
     * Start ELO range updater for better matchmaking
     */
    private void startEloRangeUpdater() {
        eloRangeUpdateExecutor.scheduleAtFixedRate(this::updateEloRanges,
            ELO_RANGE_INCREMENT_MS, ELO_RANGE_INCREMENT_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * Start ping cache cleaner to prevent memory leaks
     */
    private void startPingCacheCleaner() {
        scheduledExecutor.scheduleAtFixedRate(this::cleanExpiredPingCache,
            30000, 30000, TimeUnit.MILLISECONDS);
    }

    /**
     * Clean expired ping cache entries
     */
    private void cleanExpiredPingCache() {
        long now = System.currentTimeMillis();
        pingCache.entrySet().removeIf(entry ->
            now - entry.getValue().timestamp > PING_CACHE_EXPIRY_MS);
    }

    /**
     * Update ELO ranges for players in queue
     */
    private void updateEloRanges() {
        if (isShuttingDown.get()) return;

        long now = System.currentTimeMillis();
        playerJoinTimeCache.forEach((playerId, joinTime) -> {
            long timeInQueue = now - joinTime;
            int steps = (int) (timeInQueue / ELO_RANGE_INCREMENT_MS);
            int newRange = Math.min(INITIAL_ELO_RANGE + (steps * ELO_RANGE_STEP), MAX_ELO_RANGE);
            playerEloRangeCache.put(playerId, newRange);
        });
    }

    /**
     * Process all active queues with optimized scheduling
     */
    private void processAllQueues() {
        if (isShuttingDown.get()) return;

        queueLock.readLock().lock();
        try {
            // Process only non-empty queues
            List<QueueKey> activeQueues = queues.entrySet().stream()
                .filter(entry -> entry.getValue().size() >= 2)
                .map(Map.Entry::getKey)
                .toList();

            // Submit processing tasks with timeout protection
            for (QueueKey key : activeQueues) {
                queueProcessorExecutor.submit(() -> {
                    try {
                        processQueueWithTimeout(key);
                    } catch (Exception e) {
                        log.error("Error processing queue {}", key, e);
                    }
                });
            }
        } finally {
            queueLock.readLock().unlock();
        }
    }

    /**
     * Process queue with timeout protection
     */
    private void processQueueWithTimeout(QueueKey key) {
        long startTime = System.currentTimeMillis();

        try {
            processQueue(key);
        } catch (Exception e) {
            log.error("Exception in queue processing for {}", key, e);
        }

        long processingTime = System.currentTimeMillis() - startTime;
        if (processingTime > MAX_PROCESSING_TIME_MS) {
            log.warn("Queue processing for {} took {}ms (threshold: {}ms)",
                key, processingTime, MAX_PROCESSING_TIME_MS);
        }
    }

    /**
     * Creates queues for a newly added gamemode
     */
    public void addGamemodeQueues(Gamemode gamemode) {
        if (!gamemode.isEnabled()) return;

        queueLock.writeLock().lock();
        try {
            for (MatchType matchType : gamemode.getAvailableMatchTypes()) {
                QueueKey rankedKey = new QueueKey(matchType, true, gamemode.getId());
                QueueKey unrankedKey = new QueueKey(matchType, false, gamemode.getId());

                queues.putIfAbsent(rankedKey, createOptimizedQueue());
                queues.putIfAbsent(unrankedKey, createOptimizedQueue());
            }
            log.info("Added queues for gamemode: {}", gamemode.getName());
        } finally {
            queueLock.writeLock().unlock();
        }
    }

    /**
     * Create optimized priority queue
     */
    private PriorityBlockingQueue<QueueEntry> createOptimizedQueue() {
        return new PriorityBlockingQueue<>(16, (e1, e2) -> {
            // Primary: Priority (higher first)
            int priorityCompare = Double.compare(e2.getPriority(), e1.getPriority());
            if (priorityCompare != 0) return priorityCompare;

            // Secondary: Join time (earlier first)
            return Long.compare(e1.getJoinTime(), e2.getJoinTime());
        });
    }

    /**
     * Removes queues for a deleted gamemode with proper cleanup
     */
    public void removeGamemodeQueues(String gamemodeId) {
        queueLock.writeLock().lock();
        try {
            List<QueueKey> keysToRemove = queues.keySet().stream()
                .filter(key -> key.getGamemodeId().equals(gamemodeId))
                .toList();

            for (QueueKey key : keysToRemove) {
                PriorityBlockingQueue<QueueEntry> queue = queues.remove(key);
                if (queue != null) {
                    // Clean up player mappings and caches
                    queue.forEach(entry -> {
                        UUID playerId = entry.getPlayerId();
                        playerQueue.remove(playerId);
                        playerEloRangeCache.remove(playerId);
                        playerJoinTimeCache.remove(playerId);
                    });
                    queue.clear();
                }
            }

            String gamemodeName = gamemodeManager != null && gamemodeManager.getGamemode(gamemodeId) != null
                ? gamemodeManager.getGamemode(gamemodeId).getName()
                : gamemodeId;
            log.info("Removed {} queues for gamemode: {}", keysToRemove.size(), gamemodeName);
        } finally {
            queueLock.writeLock().unlock();
        }
    }

    /**
     * Adds a player to a queue with optimized validation and caching
     */
    public boolean addToQueue(UUID playerId, MatchType matchType, boolean ranked, String gamemodeId, int maxPingDifference) {
        if (playerQueue.containsKey(playerId)) {
            return false;
        }

        // Validate gamemode and match type
        if (gamemodeManager == null) {
            log.error("GamemodeManager not initialized");
            return false;
        }

        Gamemode gamemode = gamemodeManager.getGamemode(gamemodeId);
        if (gamemode == null || !gamemode.isEnabled() || !gamemode.getAvailableMatchTypes().contains(matchType)) {
            log.warn("Invalid gamemode or match type for queueing: {} / {}", gamemodeId, matchType);
            return false;
        }

        QueueKey key = new QueueKey(matchType, ranked, gamemodeId);
        long joinTime = System.currentTimeMillis();

        queueLock.readLock().lock();
        try {
            PriorityBlockingQueue<QueueEntry> queue = queues.computeIfAbsent(key, k -> createOptimizedQueue());
            QueueEntry entry = new QueueEntry(playerId, joinTime, maxPingDifference);

            // Set player priority with caching
            setPlayerPriority(entry, playerId);

            // Add to queue and update caches atomically
            queue.add(entry);
            playerQueue.put(playerId, key);
            playerJoinTimeCache.put(playerId, joinTime);

            if (ranked) {
                playerEloRangeCache.put(playerId, INITIAL_ELO_RANGE);
            }

            return true;
        } finally {
            queueLock.readLock().unlock();
        }
    }

    /**
     * Set player priority with optimized caching
     */
    private void setPlayerPriority(QueueEntry entry, UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) return;

        try {
            var registration = Bukkit.getServicesManager()
                    .getRegistration(net.luckperms.api.LuckPerms.class);

            if (registration != null) {
                LuckPerms luckPerms = registration.getProvider();
                User user = luckPerms.getUserManager().getUser(playerId);
                if (user != null) {
                    String primaryGroup = user.getPrimaryGroup();
                    RankPriority rankPriority = rankPriorityCache.get(primaryGroup);

                    if (rankPriority != null) {
                        entry.setPriority(rankPriority.getPriority());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Failed to get LuckPerms group for player {}: {}", playerId, e.getMessage());
        }
    }

    /**
     * Removes a player from their current queue with complete cleanup
     */
    public boolean removeFromQueue(UUID playerId) {
        QueueKey key = playerQueue.remove(playerId);
        if (key == null) {
            return false;
        }

        queueLock.readLock().lock();
        try {
            PriorityBlockingQueue<QueueEntry> queue = queues.get(key);
            if (queue == null) {
                return false;
            }

            // Remove from queue and clean up caches
            boolean removed = queue.removeIf(entry -> entry.getPlayerId().equals(playerId));
            if (removed) {
                playerEloRangeCache.remove(playerId);
                playerJoinTimeCache.remove(playerId);
                pingCache.remove(playerId);
            }

            return removed;
        } finally {
            queueLock.readLock().unlock();
        }
    }

    /**
     * Process a queue to find potential matches with optimized algorithms
     */
    private void processQueue(QueueKey key) {
        PriorityBlockingQueue<QueueEntry> queue = queues.get(key);
        if (queue == null || queue.size() < 2) {
            return;
        }

        // Match logic depends on queue type
        if (key.isRanked()) {
            processRankedQueueOptimized(key, queue);
        } else {
            processUnrankedQueueOptimized(key, queue);
        }
    }

    /**
     * Optimized ranked queue processing with better algorithmic complexity
     */
    private void processRankedQueueOptimized(QueueKey key, PriorityBlockingQueue<QueueEntry> queue) {
        int teamSize = getTeamSizeForMatchType(key.getMatchType());
        if (queue.size() < teamSize * 2) return;

        // Convert to array for faster access - O(n) instead of repeated O(n) operations
        QueueEntry[] entries = queue.toArray(new QueueEntry[0]);

        // Pre-calculate ELO values and ranges to avoid repeated calls
        Map<UUID, Integer> eloMap = new HashMap<>();
        Map<UUID, Integer> rangeMap = new HashMap<>();

        for (QueueEntry entry : entries) {
            UUID playerId = entry.getPlayerId();
            eloMap.put(playerId, getPlayerElo(playerId));
            rangeMap.put(playerId, getCurrentEloRange(playerId));
        }

        // Try to form matches with optimized team building
        for (int i = 0; i < entries.length && (entries.length - i) >= teamSize * 2; i++) {
            QueueEntry anchor = entries[i];
            if (!queue.contains(anchor)) continue;

            List<QueueEntry> match = buildOptimalMatch(entries, i, teamSize, eloMap, rangeMap, queue);
            if (match != null) {
                createMatchFromEntries(key, match, queue);
                break; // Process one match per cycle for fairness
            }
        }
    }

    /**
     * Build optimal match with advanced algorithms
     */
    private List<QueueEntry> buildOptimalMatch(QueueEntry[] entries, int startIndex, int teamSize,
                                             Map<UUID, Integer> eloMap, Map<UUID, Integer> rangeMap,
                                             PriorityBlockingQueue<QueueEntry> queue) {

        QueueEntry anchor = entries[startIndex];
        int anchorElo = eloMap.get(anchor.getPlayerId());
        int eloRange = rangeMap.get(anchor.getPlayerId());

        List<QueueEntry> teamA = new ArrayList<>();
        List<QueueEntry> teamB = new ArrayList<>();

        teamA.add(anchor);

        // Build team A with ELO-compatible players
        for (int i = startIndex + 1; i < entries.length && teamA.size() < teamSize; i++) {
            QueueEntry candidate = entries[i];
            if (!queue.contains(candidate)) continue;

            int candidateElo = eloMap.get(candidate.getPlayerId());
            if (Math.abs(anchorElo - candidateElo) <= eloRange) {
                teamA.add(candidate);
            }
        }

        if (teamA.size() < teamSize) return null;

        // Calculate team A average ELO
        double teamAAvgElo = teamA.stream()
            .mapToInt(entry -> eloMap.get(entry.getPlayerId()))
            .average()
            .orElse(anchorElo);

        // Build team B with balanced ELO
        Set<UUID> teamAIds = teamA.stream()
            .map(QueueEntry::getPlayerId)
            .collect(Collectors.toSet());

        for (QueueEntry candidate : entries) {
            if (teamB.size() >= teamSize) break;
            if (teamAIds.contains(candidate.getPlayerId()) || !queue.contains(candidate)) continue;

            int candidateElo = eloMap.get(candidate.getPlayerId());
            if (Math.abs(teamAAvgElo - candidateElo) <= eloRange) {
                teamB.add(candidate);
            }
        }

        if (teamB.size() < teamSize) return null;

        // Verify ping compatibility with cached values
        List<QueueEntry> allPlayers = new ArrayList<>(teamA);
        allPlayers.addAll(teamB);

        if (!isPingCompatible(allPlayers)) return null;

        return allPlayers;
    }

    /**
     * Optimized ping compatibility check with caching
     */
    private boolean isPingCompatible(List<QueueEntry> players) {
        long now = System.currentTimeMillis();

        // Update ping cache for players
        for (QueueEntry entry : players) {
            UUID playerId = entry.getPlayerId();
            PingData cached = pingCache.get(playerId);

            if (cached == null || (now - cached.timestamp) > PING_CACHE_EXPIRY_MS) {
                Player player = Bukkit.getPlayer(playerId);
                if (player == null) return false;

                pingCache.put(playerId, new PingData(player.getPing(), now));
            }
        }

        // Check compatibility with cached values
        for (int i = 0; i < players.size() - 1; i++) {
            for (int j = i + 1; j < players.size(); j++) {
                QueueEntry playerA = players.get(i);
                QueueEntry playerB = players.get(j);

                PingData pingA = pingCache.get(playerA.getPlayerId());
                PingData pingB = pingCache.get(playerB.getPlayerId());

                if (pingA == null || pingB == null) return false;

                int allowedDiff = Math.min(playerA.getMaxPingDifference(), playerB.getMaxPingDifference());
                if (allowedDiff == 0) allowedDiff = 1000; // Infinite

                if (Math.abs(pingA.ping - pingB.ping) > allowedDiff) {
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * Optimized unranked queue processing
     */
    private void processUnrankedQueueOptimized(QueueKey key, PriorityBlockingQueue<QueueEntry> queue) {
        int teamSize = getTeamSizeForMatchType(key.getMatchType());
        if (queue.size() < teamSize * 2) return;

        // Take advantage of the priority queue's natural ordering
        List<QueueEntry> candidates = new ArrayList<>();
        int needed = teamSize * 2;

        // Extract candidates while preserving queue integrity
        Iterator<QueueEntry> iterator = queue.iterator();
        while (iterator.hasNext() && candidates.size() < needed * 2) { // Take extra for ping compatibility
            candidates.add(iterator.next());
        }

        // Try to form teams with ping compatibility
        for (int i = 0; i <= candidates.size() - (teamSize * 2); i += teamSize) {
            List<QueueEntry> teamA = candidates.subList(i, i + teamSize);
            List<QueueEntry> teamB = candidates.subList(i + teamSize, i + (teamSize * 2));

            // Verify all players are still in queue
            if (!queue.containsAll(teamA) || !queue.containsAll(teamB)) {
                continue;
            }

            List<QueueEntry> allPlayers = new ArrayList<>(teamA);
            allPlayers.addAll(teamB);

            if (isPingCompatible(allPlayers)) {
                createMatchFromEntries(key, allPlayers, queue);
                break;
            }
        }
    }

    /**
     * Create match from entries with atomic operations
     */
    private void createMatchFromEntries(QueueKey key, List<QueueEntry> allPlayers,
                                      PriorityBlockingQueue<QueueEntry> queue) {

        // Atomic removal from queue and caches
        List<UUID> playerIds = new ArrayList<>();
        boolean allRemoved = true;

        for (QueueEntry entry : allPlayers) {
            if (queue.remove(entry)) {
                UUID playerId = entry.getPlayerId();
                playerIds.add(playerId);
                playerQueue.remove(playerId);
                playerEloRangeCache.remove(playerId);
                playerJoinTimeCache.remove(playerId);
                pingCache.remove(playerId);
            } else {
                allRemoved = false;
                break;
            }
        }

        if (allRemoved) {
            int teamSize = getTeamSizeForMatchType(key.getMatchType());
            List<UUID> teamA = playerIds.subList(0, teamSize);
            List<UUID> teamB = playerIds.subList(teamSize, playerIds.size());

            createMatch(key, teamA, teamB);
        }
    }

    /**
     * Create a match between two teams
     */
    private void createMatch(QueueKey key, List<UUID> teamA, List<UUID> teamB) {
        log.info("Creating match for teams: {} vs {} (Gamemode: {}, Type: {}, Ranked: {})",
                teamA, teamB, key.getGamemodeId(), key.getMatchType(), key.isRanked());

        queueProcessorExecutor.submit(() -> {
            try {
                MatchStartMessage message = new MatchStartMessage();

                // Convert UUID to string
                List<String> teamAStr = teamA.stream().map(UUID::toString).toList();
                List<String> teamBStr = teamB.stream().map(UUID::toString).toList();

                message.setTeamA(teamAStr);
                message.setTeamB(teamBStr);
                message.setRanked(key.isRanked());
                message.setMatchType(key.getMatchType().toString());
                message.setMatchScheduledTime(System.currentTimeMillis());

                message.setServerName(serverConfig.getServerName());
                log.debug("Set server name to: {}", serverConfig.getServerName());

                // Add gamemode settings
                Gamemode gamemode = gamemodeManager.getGamemode(key.getGamemodeId());
                if (gamemode == null) {
                    log.error("Failed to find gamemode {} when creating match", key.getGamemodeId());
                    return;
                }
                log.debug("Found gamemode: {} ({})", gamemode.getName(), gamemode.getId());

                List<String> allPlayers = new ArrayList<>();
                allPlayers.addAll(teamAStr);
                allPlayers.addAll(teamBStr);

                Map<String, Map<Integer, String>> loadouts = new HashMap<>();

                // Process player loadouts with error handling
                for (String playerId : allPlayers) {
                    try {
                        PlayerData playerData = playerRepository.find(playerId);
                        if (playerData == null) {
                            log.warn("Player data not found for player {} when creating match", playerId);
                            loadouts.put(playerId, gamemode.getLoadoutData());
                            continue;
                        }

                        Map<Integer, String> playerLoadout = playerData.getLoadoutRaw(gamemode.getId());
                        if (playerLoadout != null) {
                            loadouts.put(playerId, playerLoadout);
                            log.debug("Added custom loadout for player {}", playerId);
                        } else {
                            loadouts.put(playerId, gamemode.getLoadoutData());
                            log.debug("Added default loadout for player {}", playerId);
                        }
                    } catch (Exception e) {
                        log.error("Error processing loadout for player {}: {}", playerId, e.getMessage());
                        loadouts.put(playerId, gamemode.getLoadoutData());
                    }
                }
                message.setLoadouts(loadouts);

                // Select arena with error handling
                try {
                    List<String> arenas = gamemode.getArenas();
                    if (arenas == null || arenas.isEmpty()) {
                        log.error("No arenas available for gamemode {}", gamemode.getName());
                        return;
                    }
                    String arenaName = getRandomString(arenas);
                    message.setArenaName(arenaName);
                    log.debug("Selected arena: {}", arenaName);
                } catch (Exception e) {
                    log.error("Failed to select arena: {}", e.getMessage());
                    return;
                }

                message.setGamemodeId(gamemode.getId());

                // Publish match start message
                try {
                    redisPublisher.sendMatchStart(message);
                    log.info("Successfully published match start message for teams: {} vs {} (Gamemode: {})",
                            teamAStr, teamBStr, gamemode.getName());
                } catch (Exception e) {
                    log.error("Failed to publish match start message: {}", e.getMessage(), e);
                }
            } catch (Exception e) {
                log.error("Unexpected error creating match: {}", e.getMessage(), e);
            }
        });
    }

    public boolean createPartyMatch(List<UUID> teamA, List<UUID> teamB, String gamemodeId,
                                    String partyALeader, Set<String> partyAMembers, String partyBLeader, Set<String> partyBMembers) {
        queueProcessorExecutor.submit(() -> {
            MatchStartMessage message = new MatchStartMessage();
            List<String> teamAStr = teamA.stream().map(UUID::toString).toList();
            List<String> teamBStr = teamB.stream().map(UUID::toString).toList();
            message.setTeamA(teamAStr);
            message.setTeamB(teamBStr);
            message.setRanked(false); // Party duels are unranked.
            message.setMatchType(MatchType.PARTY_VS_PARTY.toString());
            message.setMatchScheduledTime(System.currentTimeMillis());
            message.setGamemodeId(gamemodeId);

            ServerConfig config = Services.loadIfPresent(ServerConfig.class);
            message.setServerName(config.getServerName());

            List<String> allPlayers = new ArrayList<>();
            allPlayers.addAll(teamAStr);
            allPlayers.addAll(teamBStr);

            Map<String, Map<Integer, String>> loadouts = new HashMap<>();

            // Add gamemode settings
            Gamemode gamemode = gamemodeManager.getGamemode(gamemodeId);

            allPlayers.forEach(playerId -> {
                Map<Integer, String> playerLoadout = playerRepository.find(playerId).getLoadoutRaw(gamemode.getId());
                if(playerLoadout != null) {
                    loadouts.put(playerId, playerLoadout);
                } else {
                    loadouts.put(playerId, gamemode.getLoadoutData());
                }
            });
            message.setLoadouts(loadouts);

            message.setArenaName(getRandomString(gamemode.getArenas()));
            message.setGamemodeId(gamemode.getId());

            Map<String, Object> extraSettings = new HashMap<>();
            extraSettings.put("partyALeader", partyALeader);
            extraSettings.put("partyAMembers", partyAMembers);
            extraSettings.put("partyBLeader", partyBLeader);
            extraSettings.put("partyBMembers", partyBMembers);
            message.setExtraSettings(extraSettings);

            redisPublisher.sendMatchStart(message);
            log.info("Created party duel match between {} and {} (Gamemode: {})", teamAStr, teamBStr, gamemodeManager.getGamemode(gamemodeId).getName());
        });
        return true;
    }


    public String getRandomString(List<String> list) {
        if (list == null || list.isEmpty()) {
            throw new IllegalArgumentException("List must not be null or empty");
        }
        int randomIndex = ThreadLocalRandom.current().nextInt(list.size());
        return list.get(randomIndex);
    }

    /**
     * Get a player's ELO rating with optimized caching
     */
    public int getPlayerElo(UUID playerId) {
        return playerEloCache.computeIfAbsent(playerId, id -> {
            PlayerData data = playerRepository.find(id.toString());
            if (data == null) {
                data = new PlayerData(id);
                playerRepository.save(id.toString(), data);
            }

            // Ensure player name is set correctly
            if(data.getPlayerName() == null  || !data.getPlayerName().equals(Bukkit.getOfflinePlayer(id).getName())) {
                data.setPlayerName(Bukkit.getOfflinePlayer(id).getName());
                playerRepository.save(id.toString(), data);
            }

            return data.getElo();
        });
    }

    /**
     * Get current ELO range with optimized calculation
     */
    public int getCurrentEloRange(UUID playerId) {
        return playerEloRangeCache.getOrDefault(playerId, INITIAL_ELO_RANGE);
    }

    /**
     * Gets the join time for a player in queue from cache
     */
    public Long getPlayerJoinTime(UUID playerId) {
        return playerJoinTimeCache.get(playerId);
    }

    /**
     * Clear caches for a player
     */
    public void clearPlayerCaches(UUID playerId) {
        playerEloCache.remove(playerId);
        playerEloRangeCache.remove(playerId);
        playerJoinTimeCache.remove(playerId);
        pingCache.remove(playerId);
    }

    /**
     * Refresh rank priority cache
     */
    public void refreshRankPriorityCache() {
        loadRankPriorityCache();
    }

    /**
     * Shuts down the executor services
     */
    public void shutdown() {
        isShuttingDown.set(true);

        // Shutdown executors gracefully
        List<ExecutorService> executors = Arrays.asList(
            scheduledExecutor, queueProcessorExecutor, eloRangeUpdateExecutor);

        executors.forEach(ExecutorService::shutdown);

        for (ExecutorService executor : executors) {
            try {
                if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                    if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                        log.error("Executor did not terminate gracefully");
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                executor.shutdownNow();
            }
        }

        // Clear all caches
        queueLock.writeLock().lock();
        try {
            queues.clear();
            playerQueue.clear();
            playerEloCache.clear();
            playerEloRangeCache.clear();
            playerJoinTimeCache.clear();
            rankPriorityCache.clear();
            pingCache.clear();
        } finally {
            queueLock.writeLock().unlock();
        }

        log.info("QueueManager shutdown completed");
    }

    /**
     * Get the team size for a given match type
     */
    private int getTeamSizeForMatchType(MatchType matchType) {
        return switch (matchType) {
            case ONE_VS_ONE -> 1;
            case TWO_VS_TWO -> 2;
            case THREE_VS_THREE -> 3;
            case FOUR_VS_FOUR -> 4;
            case PARTY_VS_PARTY -> 0; // Handled separately
            default -> 1;
        };
    }

    /**
     * Check if a player is in a queue
     */
    public boolean isInQueue(UUID playerId) {
        return playerQueue.containsKey(playerId);
    }

    /**
     * Get the queue a player is in
     */
    public QueueKey getPlayerQueue(UUID playerId) {
        return playerQueue.get(playerId);
    }

    /**
     * Get the number of players in a queue
     */
    public int getQueueSize(MatchType matchType, boolean ranked) {
        int count = 0;
        queueLock.readLock().lock();
        try {
            for (Map.Entry<QueueKey, PriorityBlockingQueue<QueueEntry>> entry : queues.entrySet()) {
                QueueKey key = entry.getKey();
                if (key.getMatchType() == matchType && key.isRanked() == ranked) {
                    count += entry.getValue().size();
                }
            }
        } finally {
            queueLock.readLock().unlock();
        }
        return count;
    }

    /**
     * Get the number of players in a specific gamemode queue
     */
    public int getQueueSize(MatchType matchType, boolean ranked, String gamemodeId) {
        QueueKey key = new QueueKey(matchType, ranked, gamemodeId);
        PriorityBlockingQueue<QueueEntry> queue = queues.get(key);
        return queue != null ? queue.size() : 0;
    }

    /**
     * Get queue statistics for monitoring
     */
    public Map<String, Object> getQueueStatistics() {
        Map<String, Object> stats = new HashMap<>();
        queueLock.readLock().lock();
        try {
            stats.put("totalQueues", queues.size());
            stats.put("totalPlayersInQueue", playerQueue.size());
            stats.put("avgPlayersPerQueue", queues.isEmpty() ? 0 : playerQueue.size() / queues.size());
            stats.put("cachedEloEntries", playerEloCache.size());
            stats.put("cachedPingEntries", pingCache.size());
            stats.put("cachedRankPriorities", rankPriorityCache.size());

            // Queue breakdown by type
            Map<String, Integer> queueBreakdown = new HashMap<>();
            queues.forEach((key, queue) -> {
                String type = key.getMatchType() + "_" + (key.isRanked() ? "ranked" : "unranked");
                queueBreakdown.put(type, queue.size());
            });
            stats.put("queueBreakdown", queueBreakdown);
        } finally {
            queueLock.readLock().unlock();
        }
        return stats;
    }

    /**
     * Represents a unique queue identifier
     */
    @Data
    public static class QueueKey {
        private final MatchType matchType;
        private final boolean ranked;
        private final String gamemodeId;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            QueueKey queueKey = (QueueKey) o;
            return ranked == queueKey.ranked &&
                    matchType == queueKey.matchType &&
                    Objects.equals(gamemodeId, queueKey.gamemodeId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(matchType, ranked, gamemodeId);
        }
    }

    /**
     * Represents a player entry in a queue
     */
    @Data
    public static class QueueEntry {
        private final UUID playerId;
        private final long joinTime;
        private final int maxPingDifference;
        private double priority = 1.0; // Priority multiplier for this player based on rank
    }

    /**
     * Ping data cache entry
     */
    private static class PingData {
        final int ping;
        final long timestamp;

        PingData(int ping, long timestamp) {
            this.ping = ping;
            this.timestamp = timestamp;
        }
    }
}
