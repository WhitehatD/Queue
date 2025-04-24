package me.whitehatd.aquila.queue.redis;

import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import lombok.Getter;
import lombok.extern.java.Log;
import me.whitehatd.aquila.queue.redis.dto.ArenaReadyMessage;
import me.whitehatd.aquila.queue.redis.subscriber.RecreatePartySubscriber;
import me.whitehatd.aquila.queue.redis.subscriber.RedisArenaReadySubscriber;
import me.whitehatd.aquila.queue.redis.subscriber.RedisSpectateResponseSubscriber;
import me.whitehatd.aquila.queue.redis.subscriber.RedisTournamentMatchCompleteSubscriber;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Log
public class RedisSubscriberManager {

    private final JedisPool jedisPool;
    private final ExecutorService executorService;

    @Getter
    private final List<ArenaReadyMessage> pendingData;

    public RedisSubscriberManager(RedisPublisher publisher) {
        // Reuse the publisher's JedisPool and ExecutorService.
        this.jedisPool = publisher.getJedisPool();
        this.executorService = publisher.getExecutorService();
        this.pendingData = new ArrayList<>();
    }

    public void subscribeToArenaReady() {
        try (Jedis jedis = jedisPool.getResource()) {
            // Use the arena-ready subscriber from the queue side.
            RedisArenaReadySubscriber subscriber = new RedisArenaReadySubscriber();
            log.info("Subscribing to Redis channel: arena.ready");
            jedis.subscribe(subscriber, "arena.ready");
        } catch (Exception e) {
            log.severe("Redis subscription to 'arena.ready' failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void subscribeToSpectateResponse() {
        try (Jedis jedis = jedisPool.getResource()) {
            // Use the spectate-response subscriber from the queue side.
            RedisSpectateResponseSubscriber subscriber = new RedisSpectateResponseSubscriber();
            log.info("Subscribing to Redis channel: spectate.response");
            jedis.subscribe(subscriber, "spectate.response");
        } catch (Exception e) {
            log.severe("Redis subscription to 'spectate.response' failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void subscribeToTournamentMatchComplete() {
        try (Jedis jedis = jedisPool.getResource()) {
            // Use the spectate-response subscriber from the queue side.
            RedisTournamentMatchCompleteSubscriber subscriber = new RedisTournamentMatchCompleteSubscriber();
            log.info("Subscribing to Redis channel: tournament.match.complete");
            jedis.subscribe(subscriber, "tournament.match.complete");
        } catch (Exception e) {
            log.severe("Redis subscription to 'tournament.match.complete' failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void subscribeToRecreateParty() {
        try (Jedis jedis = jedisPool.getResource()) {
            RecreatePartySubscriber subscriber = new RecreatePartySubscriber();
            log.info("Subscribing to Redis channel: queue.party.recreate");
            jedis.subscribe(subscriber, "queue.party.recreate");
        } catch (Exception e) {
            log.severe("Redis subscription to 'queue.party.recreate' failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Starts both subscriptions in parallel using the shared executor.
     */
    public void start() {
        executorService.submit(this::subscribeToArenaReady);
        executorService.submit(this::subscribeToSpectateResponse);
        executorService.submit(this::subscribeToRecreateParty);
        executorService.submit(this::subscribeToTournamentMatchComplete);
    }

    public void shutdown() {
        executorService.shutdownNow();
    }
}
