package me.whitehatd.aquila.queue.listener;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.manager.QueueManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;

@Slf4j
@Component
public class PlayerQueueListener implements Listener {

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerJoin(PlayerJoinEvent event) {
        QueueManager queueManager = Services.loadIfPresent(QueueManager.class);

        UUID playerId = event.getPlayer().getUniqueId();
        
        // Preload player's ELO into cache
        queueManager.getPlayerElo(playerId);
        log.debug("Cached ELO for player {}", event.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerQuit(PlayerQuitEvent event) {
        handlePlayerDisconnect(event.getPlayer().getUniqueId(), event.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerKick(PlayerKickEvent event) {
        handlePlayerDisconnect(event.getPlayer().getUniqueId(), event.getPlayer().getName());
    }

    private void handlePlayerDisconnect(UUID playerId, String playerName) {
        QueueManager queueManager = Services.loadIfPresent(QueueManager.class);
        // Check if player is in queue and remove them
        if (queueManager.isInQueue(playerId)) {
            boolean removed = queueManager.removeFromQueue(playerId);
            if (removed) {
                log.debug("Player {} left the server while in queue - removed from queue", playerName);
            } else {
                log.warn("Failed to remove player {} from queue on disconnect", playerName);
            }
        }

        // Clear any cached ELO data
        queueManager.clearPlayerEloCache(playerId);
    }
}