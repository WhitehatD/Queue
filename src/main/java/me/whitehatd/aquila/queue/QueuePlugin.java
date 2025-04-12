package me.whitehatd.aquila.queue;

import co.aikar.commands.PaperCommandManager;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.repository.sql.DatabaseConfig;
import gg.supervisor.core.util.Services;
import me.whitehatd.aquila.queue.bridge.gamemode.GamemodeRepository;
import me.whitehatd.aquila.queue.bridge.player.PlayerRepository;
import me.whitehatd.aquila.queue.manager.GamemodeManager;
import me.whitehatd.aquila.queue.manager.QueueManager;
import me.whitehatd.aquila.queue.redis.RedisArenaReadySubscriber;
import me.whitehatd.aquila.queue.redis.RedisQueuePublisher;
import me.whitehatd.aquila.queue.redis.RedisSubscriberManager;
import org.bukkit.plugin.java.JavaPlugin;

@Component
public class QueuePlugin extends JavaPlugin {

    private PaperCommandManager commandManager;
    private RedisQueuePublisher queuePublisher;
    private RedisSubscriberManager redisSubscriberManager;
    private QueueManager queueManager;

    @Override
    public void onEnable() {
        commandManager = new PaperCommandManager(this);
        commandManager.enableUnstableAPI("help");

        DatabaseConfig config = new DatabaseConfig();
        config.setHost("172.18.0.1");
        config.setPort(3306);
        config.setDatabase("data");
        config.setUsername("plugin_user");
        config.setPassword("AVeryPowerfulPassword12345!@$0938");
        //config.setHost("localhost");
        //config.setUsername("root");
        //config.setPassword("Password123456");

        Services.register(DatabaseConfig.class, config);


        queuePublisher = new RedisQueuePublisher("172.18.0.1", 6379, "AquilaRedisSomething1337%!)");
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");

        redisSubscriberManager = new RedisSubscriberManager("172.18.0.1", 6379);
        redisSubscriberManager.start();

        SupervisorLoader.register(this, commandManager, queuePublisher);

        queueManager = new QueueManager(
                Services.loadIfPresent(PlayerRepository.class), queuePublisher);
        Services.register(QueueManager.class, queueManager);

        Services.loadIfPresent(GamemodeManager.class).loadGamemodes(queueManager);
        Services.loadIfPresent(QueueManager.class).initialize(Services.loadIfPresent(GamemodeManager.class));


        getLogger().info("Queue Plugin enabled.");
    }

    @Override
    public void onDisable() {

        if (queueManager != null) {
            queueManager.shutdown();
        }
        queuePublisher.shutdown();
        redisSubscriberManager.shutdown();

        getLogger().info("Queue Plugin disabled.");
    }
}
