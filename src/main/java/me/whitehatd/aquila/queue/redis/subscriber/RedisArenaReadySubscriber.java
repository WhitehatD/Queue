package me.whitehatd.aquila.queue.redis.subscriber;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import lombok.extern.java.Log;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.redis.dto.ArenaReadyMessage;
import me.whitehatd.aquila.queue.util.ServerConfig;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import redis.clients.jedis.JedisPubSub;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Log
public class RedisArenaReadySubscriber extends JedisPubSub {

    private static final String CHANNEL_BASE = "queue.arena.ready.";

    @Override
    public void onMessage(String channel, String message) {
        try {
            ServerConfig config = Services.loadIfPresent(ServerConfig.class);
            if (config == null) {
                log.severe("ServerConfig not available, cannot process arena ready message");
                return;
            }

            String expectedChannel = CHANNEL_BASE + config.getServerName();
            log.info("Received message on channel: " + channel + ", expected: " + expectedChannel);

            if (!expectedChannel.equals(channel)) {
                log.info("Ignoring message on unexpected channel");
                return;
            }

            ArenaReadyMessage readyMsg = SupervisorLoader.GSON.fromJson(message, ArenaReadyMessage.class);
            log.info("Arena ready notification received for " +
                    readyMsg.getTeamA().size() + " vs " + readyMsg.getTeamB().size() + " players");

            // Combine both teams
            List<String> allPlayers = new ArrayList<>(readyMsg.getTeamA());
            allPlayers.addAll(readyMsg.getTeamB());

            // Check if all players are still connected
            boolean allConnected = true;
            for (String uuid : allPlayers) {
                Player player = Bukkit.getPlayer(UUID.fromString(uuid));
                if (player == null) {
                    log.severe("Player " + uuid + " disconnected while waiting for arena to be ready");
                    allConnected = false;
                    break;
                }
            }

            if (!allConnected) {
                log.severe("Not all players are connected - aborting teleportation");
                return;
            }

            // Create plugin message data for BungeeCord
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("Connect");
            out.writeUTF("arena");

            // Capture final reference for the lambda
            final List<String> playersToSend = allPlayers;

            // Schedule synchronous task to send plugin messages
            Bukkit.getScheduler().runTask(Services.loadIfPresent(QueuePlugin.class), () -> {
                int teleported = 0;
                for (String uuid : playersToSend) {
                    Player player = Bukkit.getPlayer(UUID.fromString(uuid));
                    if (player != null) {
                        player.sendPluginMessage(
                                Services.loadIfPresent(QueuePlugin.class), "BungeeCord", out.toByteArray());
                        teleported++;
                    }
                }
                log.info("Teleported " + teleported + "/" + playersToSend.size() + " players to arena server");
            });

        } catch (Exception e) {
            log.severe("Error processing arena ready message: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
