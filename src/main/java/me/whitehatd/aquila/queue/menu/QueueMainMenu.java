package me.whitehatd.aquila.queue.menu;

import gg.supervisor.core.util.Services;
import gg.supervisor.menu.entities.InteractionModifier;
import gg.supervisor.menu.guis.impl.PersonalizedMenu;
import gg.supervisor.menu.builder.ItemBuilder;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.manager.QueueManager;
import me.whitehatd.aquila.queue.manager.QueueManager.QueueKey;
import me.whitehatd.aquila.queue.manager.QueueManager.QueueEntry;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

public class QueueMainMenu extends PersonalizedMenu {

    private final QueueManager queueManager;
    private final QueuePlugin plugin;
    private boolean isRanked = true;
    private BukkitTask updateTask;
    private final int playerElo; // Store once when menu is opened

    public QueueMainMenu(Player player) {
        super(player, 3, Text.translate("&6Queue Menu"), InteractionModifier.VALUES);
        this.queueManager = Services.loadIfPresent(QueueManager.class);
        this.plugin = Services.loadIfPresent(QueuePlugin.class);
        this.playerElo = queueManager.getPlayerElo(player.getUniqueId());

        populateMenu();
    }

    @Override
    public void open() {
        super.open();
        startUpdateTask();
    }

    @Override
    public void onClose() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
        super.onClose();
    }

    private void startUpdateTask() {
        // Update every 2 seconds (40 ticks)
        updateTask = Bukkit.getScheduler().runTaskTimer(plugin, this::populateMenu, 5L, 2L);
    }

    private void populateMenu() {
        clearGui();

        if (queueManager.isInQueue(player.getUniqueId())) {
            QueueKey key = queueManager.getPlayerQueue(player.getUniqueId());
            showInQueueMenu(key);
        } else {
            showQueueSelectionMenu();
        }
    }

    private void showInQueueMenu(QueueKey key) {
        List<Component> headerLore = new ArrayList<>();
        headerLore.add(Text.translate("&7You are currently in a queue"));
        headerLore.add(Text.translate("&7Type: &e" + formatMatchTypeName(key.getMatchType())));
        headerLore.add(Text.translate("&7Mode: &e" + (key.isRanked() ? "Ranked" : "Unranked")));

        int queueSize = queueManager.getQueueSize(key.getMatchType(), key.isRanked());
        int position = getQueuePosition(key);
        int timeInQueue = getTimeInQueue(key);

        headerLore.add(Text.translate("&7Position: &e" + position + "/" + queueSize));
        headerLore.add(Text.translate("&7Time in queue: &e" + timeInQueue + "s"));

        // Add ELO range info if in ranked queue
        if (key.isRanked()) {
            int eloRange = queueManager.getCurrentEloRange(player.getUniqueId());
            headerLore.add(Text.translate("&7Your ELO: &e" + playerElo));
            headerLore.add(Text.translate("&7Searching: &e" + (playerElo - eloRange) + " - " + (playerElo + eloRange)));
        }

        setItem(4, ItemBuilder.from(key.getMatchType().getMaterial())
                .name(Text.translate("&6Queue Status"))
                .lore(headerLore)
                .menuItem());

        List<Component> leaveLore = new ArrayList<>();
        leaveLore.add(Text.translate("&7Click to leave the current queue"));

        setItem(22, ItemBuilder.from(Material.BARRIER)
                .name(Text.translate("&cLeave Queue"))
                .lore(leaveLore)
                .menuItem(event -> {
                    queueManager.removeFromQueue(player.getUniqueId());
                    populateMenu();
                }));
    }

    private void showQueueSelectionMenu() {
        List<Component> toggleLore = new ArrayList<>();
        toggleLore.add(Text.translate("&7Current mode: " + (isRanked ? "&6Ranked" : "&aUnranked")));
        toggleLore.add(Text.translate("&7Click to switch"));

        setItem(4, ItemBuilder.from(isRanked ? Material.GOLDEN_SWORD : Material.WOODEN_SWORD)
                .name(Text.translate("&eToggle Mode"))
                .lore(toggleLore)
                .menuItem(event -> {
                    isRanked = !isRanked;
                    populateMenu();
                }));

        if (isRanked) {
            List<Component> eloLore = new ArrayList<>();
            eloLore.add(Text.translate("&7Your current rating"));

            setItem(22, ItemBuilder.from(Material.EXPERIENCE_BOTTLE)
                    .name(Text.translate("&6Your ELO: &e" + playerElo))
                    .lore(eloLore)
                    .menuItem());
        }

        int slot = 10;
        for (MatchType type : MatchType.values()) {
            if (type != MatchType.PARTY_VS_PARTY) {
                int queueSize = queueManager.getQueueSize(type, isRanked);

                List<Component> queueLore = new ArrayList<>();
                queueLore.add(Text.translate("&7Click to join the queue"));
                queueLore.add(Text.translate("&7Queue: &e" + formatMatchTypeName(type)));
                queueLore.add(Text.translate("&7Mode: " + (isRanked ? "&6Ranked" : "&aUnranked")));
                queueLore.add(Text.translate("&7Players in queue: &e" + queueSize));

                setItem(slot, ItemBuilder.from(type.getMaterial())
                        .name(Text.translate("&a" + formatMatchTypeName(type)))
                        .lore(queueLore)
                        .menuItem(event -> {
                            queueManager.addToQueue(player.getUniqueId(), type, isRanked);
                            populateMenu();
                        }));
                slot += 2;
            }
        }
    }

    private String formatMatchTypeName(MatchType type) {
        return type.toString().replace("_", " ");
    }

    private int getQueuePosition(QueueKey key) {
        Queue<QueueEntry> queue = queueManager.getQueues().get(key);
        int position = 1;

        for (QueueEntry entry : queue) {
            if (entry.getPlayerId().equals(player.getUniqueId())) {
                return position;
            }
            position++;
        }
        return -1;
    }

    private int getTimeInQueue(QueueKey key) {
        Queue<QueueEntry> queue = queueManager.getQueues().get(key);

        for (QueueEntry entry : queue) {
            if (entry.getPlayerId().equals(player.getUniqueId())) {
                return (int)((System.currentTimeMillis() - entry.getJoinTime()) / 1000);
            }
        }
        return 0;
    }
}