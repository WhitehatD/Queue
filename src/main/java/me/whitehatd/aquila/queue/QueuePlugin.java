package me.whitehatd.aquila.queue;

import co.aikar.commands.PaperCommandManager;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import me.whitehatd.aquila.queue.commands.DemoMatchCommand;
import me.whitehatd.aquila.queue.redis.RedisArenaReadySubscriber;
import me.whitehatd.aquila.queue.redis.RedisQueuePublisher;
import me.whitehatd.aquila.queue.redis.RedisSubscriberManager;
import org.bukkit.plugin.java.JavaPlugin;

@Component
public class QueuePlugin extends JavaPlugin {

    private PaperCommandManager commandManager;
    private RedisQueuePublisher queuePublisher;
    private RedisSubscriberManager redisSubscriberManager;

    @Override
    public void onEnable() {
        commandManager = new PaperCommandManager(this);
        commandManager.enableUnstableAPI("help");


        queuePublisher = new RedisQueuePublisher("172.18.0.1", 6379, "AquilaRedisSomething1337%!)");
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");

        redisSubscriberManager = new RedisSubscriberManager("172.18.0.1", 6379);
        redisSubscriberManager.start();

        SupervisorLoader.register(this, commandManager, queuePublisher);
        getLogger().info("Queue Plugin enabled.");
    }

    @Override
    public void onDisable() {

        queuePublisher.shutdown();
        redisSubscriberManager.shutdown();

        getLogger().info("Queue Plugin disabled.");
    }
}
