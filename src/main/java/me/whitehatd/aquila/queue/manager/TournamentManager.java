package me.whitehatd.aquila.queue.manager;

import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.bridge.tournament.Tournament;
import me.whitehatd.aquila.queue.bridge.tournament.TournamentRepository;
import me.whitehatd.aquila.queue.bridge.tournament.TournamentState;
import me.whitehatd.aquila.queue.redis.RedisPublisher;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import redis.clients.jedis.Jedis;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@gg.supervisor.core.annotation.Component
@Slf4j
public class TournamentManager {

    private final RedisPublisher redisPublisher;

    @Getter
    private final Map<String, Tournament> inMemoryTournaments = new ConcurrentHashMap<>();

    public TournamentManager(RedisPublisher redisPublisher) {
        this.redisPublisher = redisPublisher;
    }

    /**
     * Create or update a Tournament in Redis (hset "tournaments").
     */
    public void saveTournament(Tournament t) {
        inMemoryTournaments.put(t.getId(), t);
        String json = SupervisorLoader.GSON.toJson(t);

        redisPublisher.getExecutorService().submit(() -> {
            try (Jedis jedis = redisPublisher.getJedisPool().getResource()) {
                jedis.hset("tournaments", t.getId(), json);
            } catch (Exception e) {
                log.warn("Failed to save tournament {} in Redis: {}", t.getId(), e.getMessage());
            }
        });
    }

    public Tournament getTournament(String id) {
        return inMemoryTournaments.get(id);
    }

    /**
     * Remove tournament from in-memory cache and Redis (when cancelled or done).
     */
    public void removeTournament(String tournamentId) {
        inMemoryTournaments.remove(tournamentId);
        redisPublisher.getExecutorService().submit(() -> {
            try (Jedis jedis = redisPublisher.getJedisPool().getResource()) {
                jedis.hdel("tournaments", tournamentId);
            } catch (Exception e) {
                log.warn("Failed to remove tournament {} from Redis: {}", tournamentId, e.getMessage());
            }
        });
    }

    /**
     * Completes the tournament: sets final state, endTime, saves to DB if desired,
     * then removes from Redis.
     */
    public void completeTournament(Tournament t) {
        t.setState(TournamentState.COMPLETED);
        t.setEndTime(System.currentTimeMillis());
        saveTournament(t); // final update in Redis

        Services.loadIfPresent(TournamentRepository.class).save(t.getId(), t);

        // Finally remove from "tournaments" so it no longer shows as ongoing
        removeTournament(t.getId());
        log.info("Tournament {} has been completed and removed from Redis.", t.getId());
    }

    /**
     * Cancels a waiting or in-progress tournament. Resets state, removes from Redis, etc.
     */
    public void cancelTournament(Tournament t) {
        t.setState(TournamentState.CANCELLED);
        saveTournament(t);
        removeTournament(t.getId());
        log.info("Tournament {} was cancelled.", t.getId());
    }

    /**
     * Send a visually appealing multiline broadcast with clickable link to join.
     * Uses style similar to your party invite approach.
     */
    public void broadcastTournament(Tournament t) {
        // Let's produce multiple lines:
        // e.g. a header line, info lines, then the clickable line.

        int needed = t.getNumberOfTeams() * t.getTeamSize();

        // 1) Header line
        Component header = net.kyori.adventure.text.Component.text("==========[ New Tournament ]==========")
                .color(NamedTextColor.GOLD);

        // 2) Info line
        Component info = Component.text("Needed: " + (needed - t.getPlayerIds().size()) + " players")
                .color(NamedTextColor.YELLOW);

        // 3) Join button
        // Clicking runs /tournament join <ID>
        Component joinButton = Component.text(" [Click to Join]")
                .color(NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/tournament join " + t.getId()));

        // 4) Combine
        Component messageLine = Component.text("Join the Tournament: ")
                .color(NamedTextColor.YELLOW)
                .append(joinButton);

        // Send them out
        Bukkit.getServer().sendMessage(header);
        Bukkit.getServer().sendMessage(info);
        Bukkit.getServer().sendMessage(messageLine);
        Bukkit.getServer().sendMessage(Component.text("====================================").color(NamedTextColor.GOLD));
    }
}
