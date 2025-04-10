package me.whitehatd.aquila.queue.redis;

import lombok.extern.java.Log;
import redis.clients.jedis.Jedis;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Log
public class RedisSubscriberManager implements Runnable {

    private final String redisHost;
    private final int redisPort;
    private final ExecutorService executorService;

    public RedisSubscriberManager(String redisHost, int redisPort) {
        this.redisHost = redisHost;
        this.redisPort = redisPort;
        this.executorService = Executors.newCachedThreadPool();
    }

    @Override
    public void run() {
        try (Jedis jedis = new Jedis(redisHost, redisPort)) {
            jedis.auth("AquilaRedisSomething1337%!)");
            RedisArenaReadySubscriber subscriber = new RedisArenaReadySubscriber();
            log.info("Subscribing to Redis channel: arena.ready");
            jedis.subscribe(subscriber, "arena.ready");
        } catch (Exception e) {
            log.severe("Redis subscription failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Starts the subscription in a parallel thread.
     */
    public void start() {
        executorService.submit(this);
        log.info("Started Redis subscriber using executor.");
    }

    public void shutdown() {
        executorService.shutdownNow();
    }
}
