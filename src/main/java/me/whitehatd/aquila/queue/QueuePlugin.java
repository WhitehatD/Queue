package me.whitehatd.aquila.queue;

import co.aikar.commands.PaperCommandManager;
import com.google.common.collect.ImmutableList;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.repository.sql.DatabaseConfig;
import gg.supervisor.core.util.Services;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.manager.tournament.TournamentManager;
import me.whitehatd.aquila.queue.manager.GamemodeManager;
import me.whitehatd.aquila.queue.manager.QueueManager;
import me.whitehatd.aquila.queue.manager.TrackingManager;
import me.whitehatd.aquila.queue.menu.report.ReportMenu;
import me.whitehatd.aquila.queue.redis.RedisPublisher;
import me.whitehatd.aquila.queue.redis.RedisSubscriberManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

@Slf4j
@Component
public class QueuePlugin extends JavaPlugin {

    private PaperCommandManager commandManager;
    private RedisPublisher redisPublisher;

    @Override
    public void onEnable() {
        commandManager = new PaperCommandManager(this);
        commandManager.enableUnstableAPI("help");

        commandManager.getCommandCompletions().registerCompletion("modes",
                c -> ImmutableList.of("ONE_VS_ONE", "TWO_VS_TWO", "THREE_VS_THREE", "FOUR_VS_FOUR"));
        commandManager.getCommandCompletions().registerCompletion("numbers",
                c -> {
                    ImmutableList.Builder<String> builder = ImmutableList.builder();
                    for (int i = 2; i <= 100; i += 2) {
                        builder.add(String.valueOf(i));
                    }
                    return builder.build();
                });
        commandManager.getCommandCompletions().registerCompletion("@luckperms-groups", c -> {
            var registration = Bukkit.getServicesManager()
                    .getRegistration(net.luckperms.api.LuckPerms.class);
            if (registration == null) {
                return ImmutableList.of();
            }

            return registration.getProvider().getGroupManager().getLoadedGroups().stream()
                    .map(net.luckperms.api.model.group.Group::getName)
                    .sorted()
                    .collect(ImmutableList.toImmutableList());
        });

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

        SupervisorLoader.register(this, commandManager, redisPublisher);

        Services.loadIfPresent(GamemodeManager.class).loadGamemodes(Services.loadIfPresent(QueueManager.class));
        Services.loadIfPresent(QueueManager.class).initialize(Services.loadIfPresent(GamemodeManager.class));

        getLogger().info("Queue Plugin enabled.");
    }

    @Override
    public void onDisable() {
        Services.loadIfPresent(QueueManager.class).shutdown();

        Services.loadIfPresent(GamemodeManager.class).shutdown();
        Services.loadIfPresent(RedisSubscriberManager.class).shutdown();

        Services.loadIfPresent(ReportMenu.class).cancelTask();
        Services.loadIfPresent(TrackingManager.class).stop();

        Services.loadIfPresent(TournamentManager.class).shutdown();

        Services.loadIfPresent(me.whitehatd.aquila.queue.holograms.HologramService.class).shutdown();

        redisPublisher.shutdown();

        getLogger().info("Queue Plugin disabled.");
    }
}
