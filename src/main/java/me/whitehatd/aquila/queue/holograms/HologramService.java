package me.whitehatd.aquila.queue.holograms;

import gg.supervisor.core.annotation.Component;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.bridge.guild.Guild;
import me.whitehatd.aquila.queue.bridge.guild.GuildRepository;
import me.whitehatd.aquila.queue.bridge.match.Match;
import me.whitehatd.aquila.queue.bridge.match.MatchRepository;
import me.whitehatd.aquila.queue.bridge.player.PlayerData;
import me.whitehatd.aquila.queue.bridge.player.PlayerRepository;
import me.whitehatd.aquila.queue.manager.GamemodeManager;
import me.whitehatd.aquila.queue.bridge.gamemode.Gamemode;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import eu.decentsoftware.holograms.api.DHAPI;
import eu.decentsoftware.holograms.api.holograms.Hologram;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * Manages DecentHolograms-based holograms in the Queue (lobby) server.
 * - Personal stats hologram (per-player)
 * - Guild leaderboard hologram (per-player, clickable to toggle boards)
 * - Global top players by wins hologram
 * - Global top players by ELO hologram
 * - Per-player clickable hologram cycling top players by wins for each gamemode
 */
@Slf4j
@Component
public class HologramService {

    private final QueuePlugin plugin;
    private final PlayerRepository playerRepository;
    private final GuildRepository guildRepository;

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

    // Per-player holograms
    private final Map<UUID, Hologram> personalHolograms = new ConcurrentHashMap<>();
    private final Map<UUID, Hologram> guildHolograms = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> guildToggleBattleWins = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> playerGamemodeIndex = new ConcurrentHashMap<>();

    // Global holograms
    private Hologram topWinsHologram;
    private Hologram topEloHologram;

    // Cached leaderboards and rankings
    private volatile List<Map.Entry<String, Integer>> topPlayersByWins = List.of(); // playerId -> wins
    private volatile List<Map.Entry<String, Integer>> topPlayersByElo = List.of(); // playerId -> elo
    private volatile List<Map.Entry<String, Integer>> topGuildsByTournamentWins = List.of(); // guildId -> wins
    private volatile List<Map.Entry<String, Integer>> topGuildsByBattleWins = List.of(); // guildId -> wins

    // Rank maps for personal metrics
    private volatile Map<String, Integer> rankByWins = Map.of();
    private volatile Map<String, Integer> rankByElo = Map.of();
    private volatile Map<String, Integer> rankByBlocksTraversed = Map.of();

    private final HologramLocationRepository locationRepository;

    public HologramService(QueuePlugin plugin,
                           PlayerRepository playerRepository,
                           GuildRepository guildRepository,
                           HologramLocationRepository locationRepository) {
        this.plugin = plugin;
        this.playerRepository = playerRepository;
        this.guildRepository = guildRepository;
        this.locationRepository = locationRepository;

        // Start periodic refresh
        scheduler.scheduleAtFixedRate(this::refreshLeaderboardsSafe, 5, 60, TimeUnit.SECONDS);

        // Initialize or rebuild holograms a bit after enable so config loads
        Bukkit.getScheduler().runTaskLater(plugin, this::initializeGlobalHolograms, 40L);
    }

    // ================== PUBLIC API ==================

    public void handlePlayerJoin(Player player) {
        // Ensure caches ready
        if (topPlayersByWins.isEmpty()) refreshLeaderboardsSafe();

        // Personal stats hologram
        Hologram personal = buildOrUpdatePersonal(player);
        if (personal != null) showToPlayer(personal, player);

        // Per-player guild LB hologram (default: tournament wins)
        guildToggleBattleWins.put(player.getUniqueId(), false);
        Hologram guildHolo = buildOrUpdateGuildHologram(player, false);
        if (guildHolo != null) showToPlayer(guildHolo, player);

    }

    public void handlePlayerQuit(Player player) {
        UUID id = player.getUniqueId();
        destroyHologram(personalHolograms.remove(id));
        destroyHologram(guildHolograms.remove(id));
        guildToggleBattleWins.remove(id);
        playerGamemodeIndex.remove(id);
    }

    public void onGuildHologramClick(Player player) {
        UUID id = player.getUniqueId();
        boolean next = !guildToggleBattleWins.getOrDefault(id, false);
        guildToggleBattleWins.put(id, next);
        Hologram updated = buildOrUpdateGuildHologram(player, next);
        if (updated != null) showToPlayer(updated, player);
    }

    // ================== INTERNAL: BUILD/UPDATE ==================

    private void initializeGlobalHolograms() {
        try {
            refreshLeaderboardsSafe();
            // top wins
            Location lw = loadLocation(LocationKey.TOP_WINS);
            if (lw != null) {
            if (topWinsHologram == null) {
                topWinsHologram = DHAPI.createHologram("top_players_wins", lw, List.of(
                        "&6&lAQUILA &7| &fTop Players",
                        "&7by Wins",
                        "&8",
                        "&7Loading..."
                ));
            }
            DHAPI.setHologramLines(topWinsHologram, buildTopPlayersByWinsLines());
            }
            // top elo
            Location le = loadLocation(LocationKey.TOP_ELO);
            if (le != null) {
            if (topEloHologram == null) {
                topEloHologram = DHAPI.createHologram("top_players_elo", le, List.of(
                        "&6&lAQUILA &7| &fTop Players",
                        "&7by ELO",
                        "&8",
                        "&7Loading..."
                ));
            }
            DHAPI.setHologramLines(topEloHologram, buildTopPlayersByEloLines());
            }
        } catch (Throwable t) {
            log.warn("Failed to initialize global holograms: {}", t.getMessage());
        }
    }

    private Hologram buildOrUpdatePersonal(Player player) {
        try {
            Location loc = loadLocation(LocationKey.PERSONAL);
            if (loc == null) return null;
            String name = "personal_" + player.getUniqueId();
            Hologram h = personalHolograms.compute(player.getUniqueId(), (k, existing) -> {
                if (existing == null) {
                    return DHAPI.createHologram(name, loc, List.of(
                            "&6&lAQUILA &7| &fYour Stats",
                            "&8",
                            "&7Loading..."
                    ));
                }
                return existing;
            });
            h.setDefaultVisibleState(false);
            h.setShowPlayer(player);
            List<String> lines = buildPersonalLines(player);
            List<String> combined = new ArrayList<>();
            combined.add("&6&lAQUILA &7| &fYour Stats");
            combined.addAll(lines);
            DHAPI.setHologramLines(h, combined);
            return h;
        } catch (Throwable t) {
            log.warn("Failed to (re)build personal hologram: {}", t.getMessage());
            return null;
        }
    }

    private Hologram buildOrUpdateGuildHologram(Player player, boolean battleWins) {
        try {
            Location loc = loadLocation(LocationKey.GUILD);
            if (loc == null) return null;
            String name = "guild_lb_" + player.getUniqueId();
            Hologram h = guildHolograms.compute(player.getUniqueId(), (k, existing) -> {
                if (existing == null) {
                    return DHAPI.createHologram(name, loc, List.of(
                            "&6&lAQUILA &7| &fGuild Leaderboard",
                            "&8",
                            "&7Loading..."
                    ));
                }
                return existing;
            });
            h.setDefaultVisibleState(false);
            h.setShowPlayer(player);
            List<String> lines = battleWins ? buildTopGuildsByBattleWinsLines() : buildTopGuildsByTournamentWinsLines();
            String title = battleWins ? "&6&lGuild Leaderboard &7| &fBattle Wins" : "&6&lGuild Leaderboard &7| &fTournament Wins";
            List<String> combined = new ArrayList<>();
            combined.add("&6&lAQUILA &7| &fGuild Leaderboard");
            combined.add(title);
            combined.add("&8");
            combined.addAll(lines);
            combined.add("&7Click to toggle view");
            DHAPI.setHologramLines(h, combined);
            return h;
        } catch (Throwable t) {
            log.warn("Failed to (re)build guild hologram: {}", t.getMessage());
            return null;
        }
    }

    // ================== BUILD LINES ==================

    private List<String> buildPersonalLines(Player player) {
        PlayerData d = playerRepository.find(player.getUniqueId().toString());
        if (d == null) return List.of("&cNo data available.");

        int wins = d.getMatchesWon();
        int elo = d.getElo();
        int blocks = d.getTotalBlocksTraversed();
        int rWins = rankByWins.getOrDefault(player.getUniqueId().toString(), -1);
        int rElo = rankByElo.getOrDefault(player.getUniqueId().toString(), -1);
        int rWalk = rankByBlocksTraversed.getOrDefault(player.getUniqueId().toString(), -1);

        return List.of(
                "&fPlayer: &d" + player.getName(),
                "&fWins: &a" + wins + (rWins > 0 ? " &6(#" + rWins + ")" : ""),
                "&fELO: &b" + elo + (rElo > 0 ? " &6(#" + rElo + ")" : ""),
                "&fWalking: &e" + blocks + " steps" + (rWalk > 0 ? " &6(#" + rWalk + ")" : ""),
                "&8",
                "&fDamage Dealt: &e" + formatDouble(d.getTotalDamageDealt()),
                "&fArrows Shot: &e" + d.getTotalArrowsShot() + " &8| &7Hit: &e" + d.getTotalArrowsHit(),
                "&fJumps: &e" + d.getTotalJumps() + " &8| &fSprint: &e" + formatDouble(d.getTotalSprintDistance()) + " blocks"
        );
    }

    private List<String> buildTopPlayersByWinsLines() {
        List<String> out = new ArrayList<>();
        out.add("&6&lAQUILA &7| &fTop Players");
        out.add("&7by Wins");
        out.add("&8");
        int i = 1;
        for (var e : topPlayersByWins.stream().limit(10).toList()) {
            String name = safeName(e.getKey());
            out.add("&6#" + (i++) + " &f" + name + " &7- &a" + e.getValue() + " wins");
        }
        return out;
    }

    private List<String> buildTopPlayersByEloLines() {
        List<String> out = new ArrayList<>();
        out.add("&6&lAQUILA &7| &fTop Players");
        out.add("&7by ELO");
        out.add("&8");
        int i = 1;
        for (var e : topPlayersByElo.stream().limit(10).toList()) {
            String name = safeName(e.getKey());
            out.add("&6#" + (i++) + " &f" + name + " &7- &b" + e.getValue() + " elo");
        }
        return out;
    }

    private List<String> buildTopGuildsByTournamentWinsLines() {
        List<String> out = new ArrayList<>();
        out.add("&8");
        int i = 1;
        for (var e : topGuildsByTournamentWins.stream().limit(10).toList()) {
            String name = guildName(e.getKey());
            out.add("&6#" + (i++) + " &f" + name + " &7- &a" + e.getValue() + " wins");
        }
        return out;
    }

    private List<String> buildTopGuildsByBattleWinsLines() {
        List<String> out = new ArrayList<>();
        out.add("&8");
        int i = 1;
        for (var e : topGuildsByBattleWins.stream().limit(10).toList()) {
            String name = guildName(e.getKey());
            out.add("&6#" + (i++) + " &f" + name + " &7- &a" + e.getValue() + " wins");
        }
        return out;
    }

    private String safeName(String playerId) {
        try {
            PlayerData d = playerRepository.find(playerId);
            if (d != null && d.getPlayerName() != null && !d.getPlayerName().isEmpty()) return d.getPlayerName();
            return Optional.ofNullable(Bukkit.getOfflinePlayer(UUID.fromString(playerId)).getName()).orElse("Unknown");
        } catch (Exception e) {
            return "Unknown";
        }
    }

    private String guildName(String guildId) {
        Guild g = guildRepository.find(guildId);
        return g != null ? g.getName() : guildId;
    }

    private String formatDouble(double d) {
        return String.format("%.2f", d);
    }

    private void showToPlayer(Hologram hologram, Player player) {
        try {
            hologram.show(player, 0);
        } catch (Throwable t) {
            log.warn("Failed to show hologram to {}: {}", player.getName(), t.getMessage());
        }
    }

    private void destroyHologram(Hologram h) {
        try { if (h != null) h.delete(); } catch (Throwable ignored) {}
    }

    // ================== DATA REFRESH ==================

    private void refreshLeaderboardsSafe() {
        try {
            refreshLeaderboards();
        } catch (Throwable t) {
            log.warn("Failed to refresh leaderboards: {}", t.getMessage());
        }
    }

    private void refreshLeaderboards() {
        // Players by total wins and ELO
        Collection<String> keys = playerRepository.keys();
        List<PlayerData> all = keys.stream().map(playerRepository::find).filter(Objects::nonNull).toList();

        this.topPlayersByWins = all.stream()
                .sorted(Comparator.comparingInt(PlayerData::getMatchesWon).reversed())
                .map(d -> Map.entry(d.getUuid().toString(), d.getMatchesWon()))
                .collect(Collectors.toList());

        this.topPlayersByElo = all.stream()
                .sorted(Comparator.comparingInt(PlayerData::getElo).reversed())
                .map(d -> Map.entry(d.getUuid().toString(), d.getElo()))
                .collect(Collectors.toList());

        // Rank maps
        this.rankByWins = buildRankMap(this.topPlayersByWins);
        this.rankByElo = buildRankMap(this.topPlayersByElo);
        this.rankByBlocksTraversed = buildRankMap(
                all.stream()
                        .sorted(Comparator.comparingInt(PlayerData::getTotalBlocksTraversed).reversed())
                        .map(d -> Map.entry(d.getUuid().toString(), d.getTotalBlocksTraversed()))
                        .toList());

        // Guild leaderboards
        Collection<String> gKeys = guildRepository.keys();
        List<Guild> guilds = gKeys.stream().map(guildRepository::find).filter(Objects::nonNull).toList();
        this.topGuildsByTournamentWins = guilds.stream()
                .sorted(Comparator.comparingInt(Guild::getTournamentWins).reversed())
                .map(g -> Map.entry(g.getId(), g.getTournamentWins()))
                .collect(Collectors.toList());
        // Battle wins: sum of all member player wins
        Map<String, Integer> guildToWins = new HashMap<>();
        for (Guild g : guilds) {
            int sumWins = 0;
            for (UUID member : g.getMembers()) {
                PlayerData d = playerRepository.find(member.toString());
                if (d != null) sumWins += d.getMatchesWon();
            }
            // include leader as a member for completeness
            if (g.getLeader() != null) {
                PlayerData leaderData = playerRepository.find(g.getLeader().toString());
                if (leaderData != null) sumWins += leaderData.getMatchesWon();
            }
            guildToWins.put(g.getId(), sumWins);
        }
        this.topGuildsByBattleWins = guildToWins.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .toList();

        // Push updates for global holograms if present
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (topWinsHologram != null) {
                DHAPI.setHologramLines(topWinsHologram, buildTopPlayersByWinsLines());
            }
            if (topEloHologram != null) {
                DHAPI.setHologramLines(topEloHologram, buildTopPlayersByEloLines());
            }
            // update personal/guild/mode holograms for online players
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (personalHolograms.containsKey(p.getUniqueId())) buildOrUpdatePersonal(p);
                if (guildHolograms.containsKey(p.getUniqueId())) buildOrUpdateGuildHologram(p, guildToggleBattleWins.getOrDefault(p.getUniqueId(), false));
            }
        });
    }

    private Map<String, Integer> buildRankMap(List<Map.Entry<String, Integer>> sortedList) {
        Map<String, Integer> map = new HashMap<>();
        int rank = 1;
        for (var e : sortedList) map.put(e.getKey(), rank++);
        return map;
    }

    private Location loadLocation(LocationKey key) {
        HologramLocation stored = locationRepository.find(key.name());
        if (stored == null || stored.getWorld() == null) return null;
        if (Bukkit.getWorld(stored.getWorld()) == null) return null;
        return new Location(
                Bukkit.getWorld(stored.getWorld()),
                stored.getX(), stored.getY(), stored.getZ(), stored.getYaw(), stored.getPitch());
    }

    private void saveLocation(LocationKey key, Location loc) {
        HologramLocation hl = new HologramLocation();
        hl.setId(key.name());
        hl.setWorld(loc.getWorld().getName());
        hl.setX(loc.getX());
        hl.setY(loc.getY());
        hl.setZ(loc.getZ());
        hl.setYaw(loc.getYaw());
        hl.setPitch(loc.getPitch());
        hl.setUpdatedAt(System.currentTimeMillis());
        locationRepository.save(hl.getId(), hl);
    }

    public enum LocationKey {
        PERSONAL("holograms.personal"),
        GUILD("holograms.guild"),
        TOP_WINS("holograms.topWins"),
        TOP_ELO("holograms.topElo");
        public final String path;
        LocationKey(String path) { this.path = path; }
    }

    // ================== Management Helpers ==================

    public void relocate(LocationKey key, Location loc) {
        saveLocation(key, loc);
        Bukkit.getScheduler().runTask(plugin, () -> refreshPositions(key));
    }

    private void refreshPositions(LocationKey key) {
        switch (key) {
            case TOP_WINS -> {
                if (topWinsHologram != null) topWinsHologram.delete();
                topWinsHologram = null;
                initializeGlobalHolograms();
            }
            case TOP_ELO -> {
                if (topEloHologram != null) topEloHologram.delete();
                topEloHologram = null;
                initializeGlobalHolograms();
            }
            case PERSONAL -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    destroyHologram(personalHolograms.remove(p.getUniqueId()));
                    buildOrUpdatePersonal(p);
                }
            }
            case GUILD -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    destroyHologram(guildHolograms.remove(p.getUniqueId()));
                    buildOrUpdateGuildHologram(p, guildToggleBattleWins.getOrDefault(p.getUniqueId(), false));
                }
            }
        }
    }

    public void shutdown() {
        try { scheduler.shutdownNow(); } catch (Exception ignored) {}
        try { if (topWinsHologram != null) topWinsHologram.delete(); } catch (Exception ignored) {}
        try { if (topEloHologram != null) topEloHologram.delete(); } catch (Exception ignored) {}
        for (Hologram h : personalHolograms.values()) try { if (h != null) h.delete(); } catch (Exception ignored) {}
        for (Hologram h : guildHolograms.values()) try { if (h != null) h.delete(); } catch (Exception ignored) {}
        personalHolograms.clear();
        guildHolograms.clear();
    }
}


