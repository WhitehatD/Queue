package me.whitehatd.aquila.queue.manager;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import gg.supervisor.util.chat.Text;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.bridge.player.PlayerData;
import me.whitehatd.aquila.queue.bridge.player.PlayerRepository;
import me.whitehatd.aquila.queue.redis.RedisQueuePublisher;
import me.whitehatd.aquila.queue.redis.dto.MatchStartMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Slf4j
@Component
public class QueueManager {

    private final RedisQueuePublisher publisher;
    private final PlayerRepository playerRepository;
    private final QueuePlugin plugin;

    // Map of all active queues by match type and ranked status
    @Getter
    private final Map<QueueKey, Queue<QueueEntry>> queues = new ConcurrentHashMap<>();

    // Map to track which queue a player is currently in
    private final Map<UUID, QueueKey> playerQueueMap = new ConcurrentHashMap<>();

    // Cache for player ELO values
    private final Map<UUID, Integer> playerEloCache = new ConcurrentHashMap<>();

    // Default ELO range to expand by every check cycle
    @Getter @Setter
    private int eloExpansionRate = 5;

    @Getter @Setter
    private int initialEloRange = 25;

    // How often to check queues for matches (in milliseconds)
    private static final long QUEUE_CHECK_INTERVAL = 1000; // 1 second

    // Thread pools
    private final ExecutorService queueProcessingExecutor = Executors.newCachedThreadPool();
    private final AtomicBoolean running = new AtomicBoolean(true);

    public QueueManager(RedisQueuePublisher publisher, PlayerRepository playerRepository,
                        QueuePlugin plugin) {
        this.publisher = publisher;
        this.playerRepository = playerRepository;
        this.plugin = plugin;

        // Initialize queues for all match types and ranked/unranked
        for (MatchType type : MatchType.values()) {
            queues.put(new QueueKey(type, true), new ConcurrentLinkedQueue<>());
            queues.put(new QueueKey(type, false), new ConcurrentLinkedQueue<>());
        }

        // Start the queue processing task
        startQueueProcessing();
    }

    /**
     * Starts the queue processing in a background thread
     */
    private void startQueueProcessing() {
        queueProcessingExecutor.submit(() -> {
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                try {
                    processQueues();
                    Thread.sleep(QUEUE_CHECK_INTERVAL);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("Error in queue processing: ", e);
                }
            }
        });
        log.info("Started asynchronous queue processing");
    }

    /**
     * Processes all queues to find potential matches
     */
    private void processQueues() {
        for (Map.Entry<QueueKey, Queue<QueueEntry>> entry : queues.entrySet()) {
            QueueKey key = entry.getKey();
            Queue<QueueEntry> queue = entry.getValue();

            // For ranked queues, use ELO-based matching
            if (key.isRanked()) {
                processRankedQueue(key, queue);
            }
            // For unranked, simply match players in FIFO order if we have enough
            else {
                processUnrankedQueue(key, queue);
            }
        }
    }

    /**
     * Process a ranked queue using ELO-based matching
     */
    private void processRankedQueue(QueueKey key, Queue<QueueEntry> queue) {
        // Need at least 2 players for a 1v1 match, more for other types
        if (queue.size() < getRequiredPlayers(key.getMatchType())) {
            return;
        }

        List<QueueEntry> entries = new ArrayList<>(queue);

        // Sort by time in queue (oldest first)
        entries.sort(Comparator.comparingLong(QueueEntry::getJoinTime));

        // For each player in queue, try to find a suitable match
        for (int i = 0; i < entries.size(); i++) {
            QueueEntry entry = entries.get(i);

            // Skip if player no longer online or already matched
            if (!isValidPlayer(entry.getPlayerId())) {
                queue.remove(entry);
                playerQueueMap.remove(entry.getPlayerId());
                continue;
            }

            // Calculate ELO search range based on time in queue
            int searchRange = calculateEloRange(entry);
            int playerElo = getPlayerElo(entry.getPlayerId());

            // Find matches within ELO range
            List<QueueEntry> possibleMatches = entries.stream()
                    .filter(e -> e != entry)
                    .filter(e -> isValidPlayer(e.getPlayerId()))
                    .filter(e -> Math.abs(getPlayerElo(e.getPlayerId()) - playerElo) <= searchRange)
                    .collect(Collectors.toList());

            // If we have enough players for a match, create it
            if (possibleMatches.size() >= getRequiredPlayers(key.getMatchType()) - 1) {
                // Take the required number of players
                List<QueueEntry> matchedEntries = new ArrayList<>();
                matchedEntries.add(entry);

                // Sort possible matches by closest ELO
                possibleMatches.sort(Comparator.comparingInt(e ->
                        Math.abs(getPlayerElo(e.getPlayerId()) - playerElo)));

                // Take required number of players
                int playersNeeded = getRequiredPlayers(key.getMatchType()) - 1;
                for (int j = 0; j < playersNeeded && j < possibleMatches.size(); j++) {
                    matchedEntries.add(possibleMatches.get(j));
                }

                // Create teams based on match type
                createMatch(key.getMatchType(), matchedEntries, true);

                // Remove matched players from queue
                matchedEntries.forEach(e -> {
                    queue.remove(e);
                    playerQueueMap.remove(e.getPlayerId());
                });

                // Once we create a match, process the next batch
                break;
            }
        }
    }

    /**
     * Process an unranked queue using FIFO matching
     */
    private void processUnrankedQueue(QueueKey key, Queue<QueueEntry> queue) {
        int requiredPlayers = getRequiredPlayers(key.getMatchType());

        // If we have enough players for a match
        if (queue.size() >= requiredPlayers) {
            List<QueueEntry> matchedEntries = new ArrayList<>();

            // Take players from the queue in FIFO order
            for (int i = 0; i < requiredPlayers; i++) {
                QueueEntry entry = queue.poll();
                if (entry != null && isValidPlayer(entry.getPlayerId())) {
                    matchedEntries.add(entry);
                    playerQueueMap.remove(entry.getPlayerId());
                } else {
                    // If player is no longer valid, skip and take next
                    i--;
                }
            }

            // If we still have enough valid players, create the match
            if (matchedEntries.size() >= requiredPlayers) {
                createMatch(key.getMatchType(), matchedEntries, false);
            } else {
                // Put remaining valid players back in queue
                matchedEntries.forEach(queue::offer);
            }
        }
    }

    /**
     * Create a match with the given players
     */
    private void createMatch(MatchType matchType, List<QueueEntry> players, boolean ranked) {
        // Split players into two teams
        List<QueueEntry> teamA = new ArrayList<>();
        List<QueueEntry> teamB = new ArrayList<>();

        // Sort players by ELO for ranked matches to ensure balanced teams
        if (ranked) {
            players.sort(Comparator.comparingInt(e -> getPlayerElo(e.getPlayerId())));
        } else {
            // For unranked, shuffle for randomness
            Collections.shuffle(players);
        }

        // Divide players between teams
        for (int i = 0; i < players.size(); i++) {
            if (i % 2 == 0) {
                teamA.add(players.get(i));
            } else {
                teamB.add(players.get(i));
            }
        }

        // Convert player objects to UUIDs for the DTO
        List<String> teamAIds = teamA.stream()
                .map(e -> e.getPlayerId().toString())
                .collect(Collectors.toList());

        List<String> teamBIds = teamB.stream()
                .map(e -> e.getPlayerId().toString())
                .collect(Collectors.toList());

        // Prepare match start message
        MatchStartMessage matchStartMessage = new MatchStartMessage();
        matchStartMessage.setTeamA(teamAIds);
        matchStartMessage.setTeamB(teamBIds);
        matchStartMessage.setRanked(ranked);
        matchStartMessage.setMatchType(matchType.toString());
        matchStartMessage.setTournamentId(null); // Regular matchmaking
        matchStartMessage.setArenaId(null); // Let arena system pick an arena
        matchStartMessage.setMatchScheduledTime(System.currentTimeMillis());
        matchStartMessage.setExtraSettings(new HashMap<>());

        // Send match to Redis asynchronously
        queueProcessingExecutor.submit(() -> {
            publisher.sendMatchStart(matchStartMessage);
            log.info("Created {} {} match with {} players",
                    ranked ? "ranked" : "unranked",
                    matchType,
                    players.size());

            // Notify players (must be on main thread)
            Bukkit.getScheduler().runTask(plugin, () -> {
                players.forEach(entry -> {
                    Player player = Bukkit.getPlayer(entry.getPlayerId());
                    if (player != null) {
                        player.sendMessage(Text.translate("&aMatch found! Preparing arena..."));
                    }
                });
            });
        });
    }

    /**
     * Add a player to the queue
     */
    public boolean addToQueue(UUID playerId, MatchType matchType, boolean ranked) {
        // Check if player is already in a queue
        if (playerQueueMap.containsKey(playerId)) {
            return false;
        }

        // Check if player is online
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline()) {
            return false;
        }

        // Add player to appropriate queue (can be done async)
        queueProcessingExecutor.submit(() -> {
            QueueKey key = new QueueKey(matchType, ranked);
            QueueEntry entry = new QueueEntry(playerId);

            queues.get(key).offer(entry);
            playerQueueMap.put(playerId, key);

            // Send message on main thread
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player p = Bukkit.getPlayer(playerId);
                if (p != null) {
                    p.sendMessage(Text.translate("&aYou have joined the " +
                            (ranked ? "ranked" : "unranked") + " " +
                            matchType.toString().replace("_", " ") + " queue."));
                }
            });
        });

        return true;
    }

    /**
     * Remove a player from their current queue
     */
    public boolean removeFromQueue(UUID playerId) {
        QueueKey key = playerQueueMap.get(playerId);
        if (key == null) {
            return false;
        }

        // Process queue removal asynchronously
        queueProcessingExecutor.submit(() -> {
            Queue<QueueEntry> queue = queues.get(key);
            boolean removed = queue.removeIf(entry -> entry.getPlayerId().equals(playerId));

            if (removed) {
                playerQueueMap.remove(playerId);

                // Send message on main thread
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Player player = Bukkit.getPlayer(playerId);
                    if (player != null) {
                        player.sendMessage(Text.translate("&cYou have left the queue."));
                    }
                });
            }
        });

        return true;
    }

    /**
     * Check if player is in a queue
     */
    public boolean isInQueue(UUID playerId) {
        return playerQueueMap.containsKey(playerId);
    }

    /**
     * Get queue information for a player
     */
    public QueueKey getPlayerQueue(UUID playerId) {
        return playerQueueMap.get(playerId);
    }

    /**
     * Get the number of players in a specific queue
     */
    public int getQueueSize(MatchType matchType, boolean ranked) {
        QueueKey key = new QueueKey(matchType, ranked);
        return queues.getOrDefault(key, new ConcurrentLinkedQueue<>()).size();
    }

    /**
     * Calculate ELO range based on time in queue
     */
    public int calculateEloRange(QueueEntry entry) {
        long timeInQueue = System.currentTimeMillis() - entry.getJoinTime();
        // Convert to seconds and multiply by expansion rate
        int eloRange = Math.min(1000, (int)(timeInQueue / 1000) * eloExpansionRate + initialEloRange);

        // Ensure we don't search for negative ELO values
        UUID playerId = entry.getPlayerId();
        int playerElo = getPlayerElo(playerId);
        if (playerElo - eloRange < 0) {
            // Adjust range to prevent searching below 0
            eloRange = playerElo;
        }

        return eloRange;
    }

    /**
     * Get current ELO range for a player in queue
     */
    public int getCurrentEloRange(UUID playerId) {
        QueueKey key = getPlayerQueue(playerId);
        if (key == null || !key.isRanked()) {
            return 0;
        }

        for (QueueEntry entry : queues.get(key)) {
            if (entry.getPlayerId().equals(playerId)) {
                return calculateEloRange(entry);
            }
        }
        return initialEloRange;
    }

    /**
     * Get number of players required for a match type
     */
    private int getRequiredPlayers(MatchType matchType) {
        switch (matchType) {
            case ONE_VS_ONE: return 2;
            case TWO_VS_TWO: return 4;
            case THREE_VS_THREE: return 6;
            case FOUR_VS_FOUR: return 8;
            case PARTY_VS_PARTY: return 2; // Minimum for party vs party
            default: return 2;
        }
    }

    /**
     * Get player's ELO rating with caching
     */
    public int getPlayerElo(UUID playerId) {
        return playerEloCache.computeIfAbsent(playerId, id -> {
            if (playerRepository == null) {
                return 1000; // Default ELO
            }

            PlayerData data = playerRepository.find(id.toString());
            return data != null ? data.getElo() : 1000;
        });
    }

    /**
     * Clear a player's cached ELO (call after match completion)
     */
    public void clearPlayerEloCache(UUID playerId) {
        playerEloCache.remove(playerId);
    }

    /**
     * Check if player is still valid (online and not in another match)
     */
    private boolean isValidPlayer(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        return player != null && player.isOnline();
    }

    /**
     * Shutdown queue manager properly
     */
    public void shutdown() {
        // Signal threads to stop
        running.set(false);

        // Shutdown the executor services
        queueProcessingExecutor.shutdownNow();
        try {
            queueProcessingExecutor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        queues.clear();
        playerQueueMap.clear();
        playerEloCache.clear();
        log.info("Queue manager shutdown complete");
    }

    /**
     * Key for identifying a specific queue
     */
    @Data
    public static class QueueKey {
        private final MatchType matchType;
        private final boolean ranked;
    }

    /**
     * Queue entry representing a player in queue
     */
    @Data
    public static class QueueEntry {
        private final UUID playerId;
        private final long joinTime;

        public QueueEntry(UUID playerId) {
            this.playerId = playerId;
            this.joinTime = System.currentTimeMillis();
        }
    }
}