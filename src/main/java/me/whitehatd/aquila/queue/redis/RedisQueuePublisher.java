// RedisQueuePublisher.java
package me.whitehatd.aquila.queue.redis;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import lombok.extern.java.Log;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.redis.dto.MatchStartMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Log
public class RedisQueuePublisher {

    private final JedisPool jedisPool;
    private final ExecutorService executorService;

    /**
     * Initializes the Redis publisher with the given Redis connection parameters.
     *
     * @param host     The Redis host (e.g., "172.18.0.1" if using the docker bridge).
     * @param port     The Redis port (e.g., 6379).
     * @param password The Redis password.
     */
    public RedisQueuePublisher(String host, int port, String password) {
        this.executorService = Executors.newCachedThreadPool();

        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(10);
        this.jedisPool = new JedisPool(poolConfig, host, port, 2000, password);
    }

    /**
     * Publishes a MatchStartMessage to the "arena.match.start" channel asynchronously.
     *
     * @param message The MatchStartMessage DTO to publish.
     */
    public void sendMatchStart(MatchStartMessage message) {
        String json = SupervisorLoader.GSON.toJson(message);

        try (Jedis jedis = jedisPool.getResource()) {
            jedis.publish("arena.match.start", json);
            log.info("Published MatchStartMessage: " + json);
        } catch (Exception e) {
            log.severe("Failed to publish match start message: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Shuts down the executor service and closes the Jedis pool.
     */
    public void shutdown() {
        executorService.shutdownNow();
        jedisPool.close();
    }
}
