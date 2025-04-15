package me.whitehatd.aquila.queue.listener;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.bridge.player.PlayerData;
import me.whitehatd.aquila.queue.bridge.player.PlayerRepository;
import me.whitehatd.aquila.queue.manager.QueueManager;
import me.whitehatd.aquila.queue.bridge.party.PartyManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

@Slf4j
@Component
public class PlayerHandlingListener implements Listener {

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerJoin(AsyncPlayerPreLoginEvent event) {
        QueueManager queueManager = Services.loadIfPresent(QueueManager.class);

        UUID playerId = event.getUniqueId();
        
        // Preload player's ELO into cache
        queueManager.getPlayerElo(playerId);
        log.debug("Cached player {}", event.getName());
    }

    @EventHandler
    public void onPlayerActualJoin(PlayerJoinEvent event) {
        event.joinMessage(net.kyori.adventure.text.Component.text(""));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerQuit(PlayerQuitEvent event) {
        event.quitMessage(net.kyori.adventure.text.Component.text(""));
        handlePlayerDisconnect(event.getPlayer().getUniqueId(), event.getPlayer().getName());

    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerKick(PlayerKickEvent event) {
        event.leaveMessage(net.kyori.adventure.text.Component.text(""));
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

        PartyManager partyManager = Services.loadIfPresent(PartyManager.class);
        partyManager.leaveParty(playerId.toString());

        PlayerRepository playerRepository = Services.loadIfPresent(PlayerRepository.class);
        PlayerData playerData = playerRepository.find(playerId.toString());
        playerData.setOnArena(false);
        playerData.setLastSeen(System.currentTimeMillis());
        playerRepository.save(playerId.toString(), playerData);
    }
}