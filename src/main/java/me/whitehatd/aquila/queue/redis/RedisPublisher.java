package me.whitehatd.aquila.queue.redis;

import gg.supervisor.core.loader.SupervisorLoader;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.redis.dto.MatchStartMessage;
import me.whitehatd.aquila.queue.redis.dto.tournament.TournamentWaitMessage;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Central Redis publisher for queue<->arena communication.
 */
@Slf4j
@Getter
public class RedisPublisher {

    // Channel name constants
    private static final String CHANNEL_MATCH_START = "arena.match.start";
    private static final String CHANNEL_MATCH_WAIT = "arena.match.wait";
    private static final String CHANNEL_MATCH_SPECTATE = "arena.match.spectate";

    private final JedisPool jedisPool;
    private final ExecutorService executorService;
    private final AtomicBoolean isRunning = new AtomicBoolean(true);

    public RedisPublisher(String host, int port, String password) {
        this.executorService = Executors.newCachedThreadPool();
        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(100);
        poolConfig.setMaxIdle(25);
        poolConfig.setMinIdle(5);
        poolConfig.setTestOnBorrow(true);
        poolConfig.setTestOnReturn(true);
        poolConfig.setTestWhileIdle(true);
        this.jedisPool = new JedisPool(poolConfig, host, port, 2000, password);

        log.info("Initialized Redis publisher connected to {}:{}", host, port);
    }

    /**
     * Sends a standard match start: teleports players to arena server.
     */
    public void sendMatchStart(MatchStartMessage message) {
        publishAsync(CHANNEL_MATCH_START, message);
        log.info("Queued match start message for teams of size {}/{}",
                message.getTeamA().size(), message.getTeamB().size());
    }

    public void sendTournamentWait(TournamentWaitMessage message) {
        publishAsync(CHANNEL_MATCH_WAIT, message);
        log.info("Queued tournament wait message for tournament: {}", message.getTournamentId());
    }

    /**
     * Publishes a spectate request.
     */
    public void publishSpectateRequest(SpectateDTO dto) {
        // Set the incoming server name so the response can be routed back correctly
        publishAsync(CHANNEL_MATCH_SPECTATE, dto);
        log.info("Queued spectate request for spectator: {} to match: {} from server: {}",
                dto.getSpectatorUUID(), dto.getMatchId(), dto.getIncomingServer());
    }

    /**
     * Generic async publish helper with retry mechanism.
     */
    private <T> void publishAsync(String channel, T dto) {
        if (!isRunning.get()) {
            log.warn("Attempt to publish to {} while publisher is shutting down", channel);
            return;
        }

        String json = SupervisorLoader.GSON.toJson(dto);
        executorService.submit(() -> {
            int retries = 0;
            boolean published = false;

            while (!published && retries < 3 && isRunning.get()) {
                try (Jedis jedis = jedisPool.getResource()) {
                    jedis.publish(channel, json);
                    published = true;
                    log.debug("Successfully published message to channel: {}", channel);
                } catch (Exception e) {
                    retries++;
                    log.warn("Failed to publish to {} (attempt {}/3): {}", channel, retries, e.getMessage());

                    if (retries < 3) {
                        try {
                            // Exponential backoff: 100ms, 300ms, 900ms
                            Thread.sleep((long) Math.pow(3, retries - 1) * 100);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            return;
                        }
                    }
                }
            }

            if (!published) {
                log.error("Failed to publish message to {} after 3 attempts", channel);
            }
        });
    }

    /**
     * Shuts down Redis connections and executor.
     */
    public void shutdown() {
        isRunning.set(false);
        executorService.shutdownNow();
        jedisPool.close();
        log.info("Redis publisher shut down");
    }
}
