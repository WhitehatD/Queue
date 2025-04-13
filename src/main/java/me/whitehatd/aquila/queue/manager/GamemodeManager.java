package me.whitehatd.aquila.queue.manager;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import lombok.extern.java.Log;
import me.whitehatd.aquila.queue.bridge.gamemode.Gamemode;
import me.whitehatd.aquila.queue.bridge.gamemode.GamemodeRepository;
import me.whitehatd.aquila.queue.bridge.player.PlayerData;
import me.whitehatd.aquila.queue.bridge.player.PlayerRepository;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Log
@Component
public class GamemodeManager {

    private final GamemodeRepository gamemodeRepository;
    private final Map<String, Gamemode> gamemodeCache;
    private QueueManager queueManager;

    public GamemodeManager(GamemodeRepository gamemodeRepository) {
        this.gamemodeRepository = gamemodeRepository;

        this.gamemodeCache = new ConcurrentHashMap<>();
    }

    /**
     * Loads all gamemodes from the repository into the cache.
     */
    public void loadGamemodes(QueueManager queueManager) {
        this.queueManager = queueManager;
        if (gamemodeRepository == null) {
            log.warning("GamemodeRepository is null, cannot load gamemodes!");
            return;
        }

        try {
            Collection<Gamemode> gamemodes = gamemodeRepository.values();
            for (Gamemode gamemode : gamemodes) {
                gamemodeCache.put(gamemode.getId(), gamemode);

                if(gamemode.isEnabled()) {
                    // Add gamemode to the queue manager if it's enabled
                    queueManager.addGamemodeQueues(gamemode);
                }
            }
            log.info("Loaded " + gamemodes.size() + " gamemodes from repository");

        } catch (Exception e) {
            log.severe("Failed to load gamemodes: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Creates a new gamemode with the specified name and creator.
     *
     * @param creator The player creating the gamemode
     * @param name    The name of the gamemode
     * @return true if creation was successful, false otherwise
     */
    public boolean createGamemode(Player creator, String name) {
        Gamemode gamemode = new Gamemode(name, creator.getUniqueId());

        try {
            if (gamemodeRepository != null) {
                gamemodeRepository.save(gamemode.getId(), gamemode);
            } else {
                log.warning("GamemodeRepository is null, gamemode will not be persisted!");
            }

            gamemodeCache.put(gamemode.getId(), gamemode);
            log.info("Created new gamemode: " + name + " (ID: " + gamemode.getId() + ")");
            return true;
        } catch (Exception e) {
            log.severe("Failed to create gamemode: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Updates an existing gamemode.
     *
     * @param gamemode The gamemode to update
     * @return true if update was successful, false otherwise
     */
    public boolean updateGamemode(Gamemode gamemode) {
        gamemode.setLastUpdated(System.currentTimeMillis());

        try {
            if (gamemodeRepository != null) {
                gamemodeRepository.save(gamemode.getId(), gamemode);
            } else {
                log.warning("GamemodeRepository is null, gamemode will not be persisted!");
            }

            gamemodeCache.put(gamemode.getId(), gamemode);

            // Update any active queues if the gamemode was disabled

            queueManager.removeGamemodeQueues(gamemode.getId());
            if(gamemode.isEnabled())
                queueManager.addGamemodeQueues(gamemode);

            log.info("Updated gamemode: " + gamemode.getName() + " (ID: " + gamemode.getId() + ")");
            return true;
        } catch (Exception e) {
            log.severe("Failed to update gamemode: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Deletes a gamemode by ID.
     *
     * @param gamemodeId The ID of the gamemode to delete
     * @return true if deletion was successful, false otherwise
     */
    public boolean deleteGamemode(String gamemodeId) {
        try {
            if (gamemodeRepository != null) {
                gamemodeRepository.delete(gamemodeId);
            } else {
                log.warning("GamemodeRepository is null, gamemode will not be deleted from persistence!");
            }

            Gamemode removed = gamemodeCache.remove(gamemodeId);

            // Remove any active queues for this gamemode
            queueManager.removeGamemodeQueues(gamemodeId);

            CompletableFuture.runAsync(() -> {
                        PlayerRepository playerRepository = Services.loadIfPresent(PlayerRepository.class);
                        Collection<String> keys = playerRepository.keys();
                        for (String key : keys) {
                            PlayerData playerData = playerRepository.find(key);
                            playerData.removeLoadout(gamemodeId);
                            playerRepository.save(key, playerData);

                        }

                        log.info("Removed associated kits from all players.");
                    });


            log.info("Deleted gamemode: " + (removed != null ? removed.getName() : "unknown") +
                    " (ID: " + gamemodeId + ")");
            return true;
        } catch (Exception e) {
            log.severe("Failed to delete gamemode: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Gets a gamemode by ID.
     *
     * @param gamemodeId The ID of the gamemode to retrieve
     * @return The gamemode, or null if not found
     */
    public Gamemode getGamemode(String gamemodeId) {
        if (gamemodeId == null) return null;
        return gamemodeCache.get(gamemodeId);
    }

    /**
     * Gets all gamemodes from the cache.
     *
     * @return A collection of all gamemodes
     */
    public Collection<Gamemode> getAllGamemodes() {
        return new ArrayList<>(gamemodeCache.values());
    }
}