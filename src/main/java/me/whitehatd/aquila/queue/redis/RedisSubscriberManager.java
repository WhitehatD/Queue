package me.whitehatd.aquila.queue.redis;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import lombok.Getter;
import lombok.extern.java.Log;
import me.whitehatd.aquila.queue.redis.dto.ArenaReadyMessage;
import me.whitehatd.aquila.queue.redis.subscriber.RecreatePartySubscriber;
import me.whitehatd.aquila.queue.redis.subscriber.RedisArenaReadySubscriber;
import me.whitehatd.aquila.queue.redis.subscriber.RedisSpectateResponseSubscriber;
import me.whitehatd.aquila.queue.redis.subscriber.RedisTournamentMatchCompleteSubscriber;
import me.whitehatd.aquila.queue.util.ServerConfig;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPubSub;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

@Log
@Component
public class RedisSubscriberManager {

    // Channel name constants (base names without server names)
    private static final String CHANNEL_ARENA_READY = "queue.arena.ready.";
    private static final String CHANNEL_SPECTATE_RESPONSE = "spectate.response.";
    private static final String CHANNEL_TOURNAMENT_MATCH_COMPLETE = "tournament.match.complete.";
    private static final String CHANNEL_PARTY_RECREATE = "queue.party.recreate.";

    private final JedisPool jedisPool;
    private final ExecutorService executorService;
    private final ServerConfig config;
    private final AtomicBoolean isRunning = new AtomicBoolean(true);

    @Getter
    private final List<ArenaReadyMessage> pendingData;

    public RedisSubscriberManager(RedisPublisher publisher, ServerConfig config) {
        // Reuse the publisher's JedisPool and ExecutorService.
        this.jedisPool = publisher.getJedisPool();
        this.executorService = publisher.getExecutorService();
        this.pendingData = new ArrayList<>();
        this.config = config;

        log.info("Initializing Redis subscriber manager for server: " + config.getServerName());

        start();
    }

    private void subscribe(String channel, JedisPubSub subscriber) {
        while (isRunning.get()) {
            try (Jedis jedis = jedisPool.getResource()) {
                log.info("Subscribing to Redis channel: " + channel);
                jedis.subscribe(subscriber, channel);
            } catch (Exception e) {
                if (isRunning.get()) {
                    log.severe("Redis subscription to " + channel + " failed: " + e.getMessage());
                    e.printStackTrace();

                    // Wait before attempting to reconnect
                    try {
                        Thread.sleep(5000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }
    }

    public void subscribeToArenaReady(ServerConfig config) {
        String channel = CHANNEL_ARENA_READY + config.getServerName();
        RedisArenaReadySubscriber subscriber = new RedisArenaReadySubscriber();
        subscribe(channel, subscriber);
    }

    public void subscribeToSpectateResponse(ServerConfig config) {
        String channel = CHANNEL_SPECTATE_RESPONSE + config.getServerName();
        RedisSpectateResponseSubscriber subscriber = new RedisSpectateResponseSubscriber();
        subscribe(channel, subscriber);
    }

    public void subscribeToTournamentMatchComplete(ServerConfig config) {
        String channel = CHANNEL_TOURNAMENT_MATCH_COMPLETE + config.getServerName();
        RedisTournamentMatchCompleteSubscriber subscriber = new RedisTournamentMatchCompleteSubscriber();
        subscribe(channel, subscriber);
    }

    public void subscribeToRecreateParty(ServerConfig config) {
        String channel = CHANNEL_PARTY_RECREATE + config.getServerName();
        RecreatePartySubscriber subscriber = new RecreatePartySubscriber();
        subscribe(channel, subscriber);
    }

    /**
     * Starts subscriptions in parallel using the shared executor.
     */
    private void start() {
        // Reset the running flag if it was previously shut down
        isRunning.set(true);

        executorService.submit(() -> subscribeToArenaReady(config));
        executorService.submit(() -> subscribeToSpectateResponse(config));
        executorService.submit(() -> subscribeToRecreateParty(config));
        executorService.submit(() -> subscribeToTournamentMatchComplete(config));

        log.info("Started all Redis subscriptions for server: " + config.getServerName());
    }

    public void shutdown() {
        isRunning.set(false);
        log.info("Redis subscriber manager shutting down");
    }
}
