// RedisQueuePublisher.java
package me.whitehatd.aquila.queue.redis;

import gg.supervisor.core.loader.SupervisorLoader;
import lombok.Getter;
import lombok.extern.java.Log;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.redis.dto.MatchStartMessage;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Getter
public class RedisPublisher {

    private final JedisPool jedisPool;
    private final ExecutorService executorService;

    /**
     * Initializes the Redis publisher with the given Redis connection parameters.
     *
     * @param host     The Redis host (e.g., "172.18.0.1" if using the docker bridge).
     * @param port     The Redis port (e.g., 6379).
     * @param password The Redis password.
     */
    public RedisPublisher(String host, int port, String password) {
        this.executorService = Executors.newCachedThreadPool();

        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(25);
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
        } catch (Exception e) {
            log.warn("Failed to publish match start message: {}", e.getMessage());
            e.printStackTrace();
        }
    }

    public void publishSpectateRequest(SpectateDTO dto) {
        String json = SupervisorLoader.GSON.toJson(dto);
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.publish("arena.match.spectate", json);
        } catch (Exception e) {
            log.warn("Failed to publish spectate request: {}", e.getMessage());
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
