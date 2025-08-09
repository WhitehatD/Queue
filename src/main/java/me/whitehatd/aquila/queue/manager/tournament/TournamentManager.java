package me.whitehatd.aquila.queue.manager.tournament;

import com.google.common.collect.ImmutableMap;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import me.whitehatd.aquila.queue.bridge.guild.Guild;
import me.whitehatd.aquila.queue.bridge.guild.GuildRepository;
import me.whitehatd.aquila.queue.bridge.tournament.*;
import me.whitehatd.aquila.queue.redis.RedisPublisher;
import redis.clients.jedis.Jedis;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TournamentManager {
    private final RedisPublisher redis;
    private final TournamentRepository repo;
    private final Map<String, Tournament> cache;
    private final Map<String, String> playerToTournament;
    private final TournamentAnnouncements announcements;
    private final GuildRepository guildRepository;
    private final TournamentCooldownService cds;

    public TournamentManager(RedisPublisher redis, TournamentRepository repo, GuildRepository guildRepository,
                             TournamentAnnouncements announcements, TournamentCooldownService cds) {
        this.redis = redis;
        this.repo = repo;
        this.cache = new ConcurrentHashMap<>();
        this.playerToTournament = new ConcurrentHashMap<>();
        this.announcements = announcements;
        this.guildRepository = guildRepository;
        this.cds = cds;
    }

    public Map<String, String> getPlayerToTournament() {
        return ImmutableMap.copyOf(playerToTournament);
    }

    public void saveTournament(Tournament t) {
        cache.put(t.getId(), t);
        // Cache in Redis
        CompletableFuture.runAsync(() -> {
            try (Jedis j = redis.getJedisPool().getResource()) {
                j.hset("tournaments", t.getId(), SupervisorLoader.GSON.toJson(t));
            }
        }, redis.getExecutorService());
    }

    public Tournament getTournament(String id) {
        return cache.get(id);
    }

    public Map<String, Tournament> getInMemoryTournaments() {
        return cache;
    }

    /**
     * Returns true if join succeeded; false if already in another tournament,
     * full, or not in WAITING state.
     */
    public synchronized boolean addPlayer(String tournamentId, String playerUuid) {
        if (playerToTournament.containsKey(playerUuid)) return false;

        Tournament t = cache.get(tournamentId);
        if (t == null || t.getState() != TournamentState.WAITING) return false;

        int needed = t.getNumberOfTeams() * t.getTeamSize();
        if (t.getPlayerIds().size() >= needed) return false;

        t.getPlayerIds().add(playerUuid);
        playerToTournament.put(playerUuid, tournamentId);
        saveTournament(t);

        return true;
    }

    /**
     * Add a player to a guild tournament with guild player limit restrictions.
     * Returns true if join succeeded; false if already in another tournament,
     * full, not in WAITING state, or exceeds guild player limit.
     */
    public synchronized boolean addGuildPlayer(String tournamentId, String playerUuid, String guildId) {
        if (playerToTournament.containsKey(playerUuid)) return false;

        Tournament t = cache.get(tournamentId);
        if (t == null || t.getState() != TournamentState.WAITING) return false;
        if (!t.isGuildTournament()) return false;

        int needed = t.getNumberOfTeams() * t.getTeamSize();
        if (t.getPlayerIds().size() >= needed) return false;

        // Check if adding this player would exceed the guild's player limit
        if (!t.addGuildPlayer(guildId, playerUuid)) return false;

        t.getPlayerIds().add(playerUuid);
        playerToTournament.put(playerUuid, tournamentId);
        saveTournament(t);

        return true;
    }

    /**
     * Creates a new guild tournament.
     * The maximum players per guild is automatically determined by the teamSize.
     */
    public Tournament createGuildTournament(String id, String gamemodeId, String creatorUuid,
                                      int numberOfTeams, int teamSize) {
        Tournament t = new Tournament();
        t.setId(id);
        t.setGamemodeId(gamemodeId);
        t.setCreatorUuid(creatorUuid);
        t.setNumberOfTeams(numberOfTeams);
        t.setTeamSize(teamSize);
        t.setCreatedAt(System.currentTimeMillis());
        t.setState(TournamentState.WAITING);

        // Guild tournament specific setup
        t.setGuildTournament(true);

        saveTournament(t);

        onTournamentCreated(t);

        cds.recordCreate(UUID.fromString(creatorUuid));

        return t;
    }

    /**
     * Creates a new regular tournament.
     */
    public Tournament createTournament(String id, String gamemodeId, String creatorUuid,
                                     int numberOfTeams, int teamSize) {
        Tournament t = new Tournament();
        t.setId(id);
        t.setGamemodeId(gamemodeId);
        t.setCreatorUuid(creatorUuid);
        t.setNumberOfTeams(numberOfTeams);
        t.setTeamSize(teamSize);
        t.setCreatedAt(System.currentTimeMillis());
        t.setState(TournamentState.WAITING);

        saveTournament(t);

        onTournamentCreated(t);

        cds.recordCreate(UUID.fromString(creatorUuid));
         
        return t;
    }

    /**
     * Removes a disconnected player from any WAITING or COUNTDOWN tournament,
     * aborting countdown if necessary.
     */
    public void removePlayerFromAllTournaments(String playerUuid) {
        String tid = playerToTournament.remove(playerUuid);
        if (tid == null) return;

        Tournament t = cache.get(tid);
        if (t == null) return;

        if (t.getState() == TournamentState.COUNTDOWN) {
            Services.loadIfPresent(CountdownService.class).cancelCountdown(tid);
            t.setState(TournamentState.WAITING);
        }
        if (t.getState() == TournamentState.WAITING) {
            t.getPlayerIds().remove(playerUuid);

            // If this is a guild tournament, remove player from guild mapping
            if (t.isGuildTournament()) {
                // Find which guild this player belongs to
                for (Map.Entry<String, List<String>> entry : t.getGuildToPlayerIds().entrySet()) {
                    if (entry.getValue().contains(playerUuid)) {
                        t.removeGuildPlayer(entry.getKey(), playerUuid);
                        break;
                    }
                }
            }

            saveTournament(t);
        }
    }

    /**
     * Mark tournament completed and clean up cache & Redis.
     * Now also records the tournament winners properly.
     */
    public void completeTournament(Tournament t) {
        // Set tournament state and end time
        t.setState(TournamentState.COMPLETED);
        t.setEndTime(System.currentTimeMillis());

        // Get the final match to determine winners
        if (t.getRounds() != null && !t.getRounds().isEmpty()) {
            TournamentRound finalRound = t.getRounds().getLast();
            if (finalRound.getMatches() != null && !finalRound.getMatches().isEmpty()) {
                TournamentMatch finalMatch = finalRound.getMatches().getFirst();

                // Get the winning team from the final match
                List<String> winningTeam = null;
                if (finalMatch.getWinnerTeamIndex() == 0) {
                    winningTeam = finalMatch.getTeamA();
                } else if (finalMatch.getWinnerTeamIndex() == 1) {
                    winningTeam = finalMatch.getTeamB();
                }

                // Set the winners based on tournament type
                if (t.isGuildTournament()) {
                    // For guild tournaments, set the winning guild name
                    if (winningTeam != null && !winningTeam.isEmpty()) {
                        // Find which guild these players belong to
                        for (Map.Entry<String, List<String>> entry : t.getGuildToPlayerIds().entrySet()) {
                            if (entry.getValue().contains(winningTeam.getFirst())) {
                                t.setWinningGuildId(entry.getKey());

                                Guild guild = guildRepository.find(entry.getKey());
                                if(guild != null) {
                                    guild.setTournamentWins(guild.getTournamentWins() + 1);
                                    guildRepository.save(entry.getKey(), guild);
                                }
                                break;
                            }
                        }
                    }
                } else {
                    if (winningTeam != null) {
                        t.setWinningPlayerIds(new ArrayList<>(winningTeam));
                    }
                }
            }
        }

        // Save the tournament with winner information
        repo.save(t.getId(), t);

        // Clean up
        removeTournament(t.getId());
        t.getPlayerIds().forEach(playerToTournament::remove);
    }

    public void onTournamentCreated(Tournament t) {
        // Start recurring public announcements while WAITING
        announcements.scheduleRecurringAnnouncement(t, 0);
    }

    /**
     * Cancel tournament (owner or admin), abort countdown, eject all players.
     */
    public void cancelTournament(String tournamentId) {
        Services.loadIfPresent(CountdownService.class)
                .cancelCountdown(tournamentId);

        Tournament t = cache.remove(tournamentId);
        if (t == null) return;
        t.setState(TournamentState.CANCELLED);
        repo.save(tournamentId, t);

        // cleanup Redis
        CompletableFuture.runAsync(() -> {
            try (Jedis j = redis.getJedisPool().getResource()) {
                j.hdel("tournaments", tournamentId);
            }
        });

        // eject all players
        t.getPlayerIds().forEach(playerToTournament::remove);
    }

    /**
     * Removes tournament from in-memory cache and Redis cache-hashmap
     */
    private void removeTournament(String tournamentId) {
        cache.remove(tournamentId);
        CompletableFuture.runAsync(() -> {
            try (Jedis j = redis.getJedisPool().getResource()) {
                j.hdel("tournaments", tournamentId);
            }
        });
    }

    public void shutdown() {
        for (String tid : cache.keySet()) {
            Tournament t = cache.get(tid);
            if (t.getState() != TournamentState.COMPLETED && t.getState() != TournamentState.CANCELLED) {
                cancelTournament(tid);
            }
        }
    }
}