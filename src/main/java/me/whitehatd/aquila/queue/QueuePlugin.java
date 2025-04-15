package me.whitehatd.aquila.queue;

import co.aikar.commands.PaperCommandManager;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.repository.sql.DatabaseConfig;
import gg.supervisor.core.util.Services;
import me.whitehatd.aquila.queue.bridge.player.PlayerRepository;
import me.whitehatd.aquila.queue.manager.TournamentManager;
import me.whitehatd.aquila.queue.manager.GamemodeManager;
import me.whitehatd.aquila.queue.manager.QueueManager;
import me.whitehatd.aquila.queue.manager.TrackingManager;
import me.whitehatd.aquila.queue.menu.report.ReportMenu;
import me.whitehatd.aquila.queue.redis.RedisPublisher;
import me.whitehatd.aquila.queue.redis.RedisSubscriberManager;
import org.bukkit.plugin.java.JavaPlugin;

@Component
public class QueuePlugin extends JavaPlugin {

    private PaperCommandManager commandManager;
    private RedisPublisher redisPublisher;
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


        redisPublisher = new RedisPublisher("172.18.0.1", 6379, "AquilaRedisSomething1337%!)");
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");

        redisSubscriberManager = new RedisSubscriberManager(redisPublisher);
        redisSubscriberManager.start();

        SupervisorLoader.register(this, commandManager, redisPublisher);

        queueManager = new QueueManager(
                Services.loadIfPresent(PlayerRepository.class), redisPublisher);
        Services.register(QueueManager.class, queueManager);

        Services.loadIfPresent(GamemodeManager.class).loadGamemodes(queueManager);
        Services.loadIfPresent(QueueManager.class).initialize(Services.loadIfPresent(GamemodeManager.class));

        TrackingManager trackingManager = new TrackingManager(redisPublisher);
        Services.register(TrackingManager.class, trackingManager);

        TournamentManager tournamentManager = new TournamentManager(redisPublisher);
        Services.register(TournamentManager.class, tournamentManager);


        getLogger().info("Queue Plugin enabled.");
    }

    @Override
    public void onDisable() {

        if (queueManager != null) {
            queueManager.shutdown();
        }
        redisPublisher.shutdown();
        Services.loadIfPresent(GamemodeManager.class).shutdown();
        redisSubscriberManager.shutdown();

        Services.loadIfPresent(ReportMenu.class).cancelTask();
        Services.loadIfPresent(TrackingManager.class).stop();

        getLogger().info("Queue Plugin disabled.");
    }
}
