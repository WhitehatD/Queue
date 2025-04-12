package me.whitehatd.aquila.queue.menu;

import gg.supervisor.core.util.Services;
import gg.supervisor.menu.entities.InteractionModifier;
import gg.supervisor.menu.guis.builder.SchemaBuilder;
import gg.supervisor.menu.guis.impl.PersonalizedMenu;
import gg.supervisor.menu.builder.ItemBuilder;
import gg.supervisor.menu.item.MenuItem;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.bridge.gamemode.Gamemode;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.manager.GamemodeManager;
import me.whitehatd.aquila.queue.manager.QueueManager;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class MatchTypeQueueMenu extends PersonalizedMenu {

    private final QueuePlugin plugin;
    private final GamemodeManager gamemodeManager;
    private final QueueManager queueManager;
    private boolean ranked = false; // Default to unranked
    private BukkitTask refreshTask;
    private final Gamemode selectedGamemode;

    public MatchTypeQueueMenu(Player player, QueuePlugin plugin, Gamemode selectedGamemode) {
        super(player, 5, Text.translate("&6Select Match Type"), InteractionModifier.VALUES);
        this.plugin = plugin;
        this.gamemodeManager = Services.loadIfPresent(GamemodeManager.class);
        this.queueManager = Services.loadIfPresent(QueueManager.class);
        this.selectedGamemode = selectedGamemode;

        // Set up menu layout
        getDecorator().decorate(new SchemaBuilder()
                .add("         ")
                .add(" 1 2 3 4 ")
                .add("   r b   ")
                .add("         ")
                .add("    c    ")
                .build());

        redraw();
        startRefreshTask();
    }

    private void startRefreshTask() {
        // Refresh the menu every 2 seconds to update queue counts
        refreshTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin,
                this::redraw,
                5L, 5L
        );
    }

    @Override
    public void redraw() {
        // Add match type options
        getDecorator().add('1', createMatchTypeItem(MatchType.ONE_VS_ONE, MatchType.ONE_VS_ONE.getMaterial()));
        getDecorator().add('2', createMatchTypeItem(MatchType.TWO_VS_TWO, MatchType.TWO_VS_TWO.getMaterial()));
        getDecorator().add('3', createMatchTypeItem(MatchType.THREE_VS_THREE, MatchType.THREE_VS_THREE.getMaterial()));
        getDecorator().add('4', createMatchTypeItem(MatchType.FOUR_VS_FOUR, MatchType.FOUR_VS_FOUR.getMaterial()));

        // Add ranked toggle button
        getDecorator().add('r', ItemBuilder.from(ranked ? Material.GOLDEN_HELMET : Material.LEATHER_HELMET)
                .name(ranked ? "&6Ranked Queue" : "&7Unranked Queue")
                .lore(List.of(
                        Text.translate("&eCurrently: " + (ranked ? "&6Ranked" : "&7Unranked")),
                        Text.translate(""),
                        Text.translate("&7Click to toggle ranked status")
                ))
                .menuItem(event -> {
                    ranked = !ranked;
                    redraw();
                }));

        // Add back button
        getDecorator().add('b', ItemBuilder.from(Material.ARROW)
                .name("&cBack")
                .lore(List.of(Text.translate("&7Return to gamemode selection")))
                .menuItem(event -> {
                    cancelRefreshTask();
                    close(getPlayer());
                    new GamemodeMenu(getPlayer()).open();
                }));

        // Add close button
        getDecorator().add('c', ItemBuilder.from(Material.BARRIER)
                .name("&cClose Menu")
                .menuItem(event -> {
                    cancelRefreshTask();
                    close(getPlayer());
                }));
    }

    private MenuItem createMatchTypeItem(MatchType matchType, Material material) {
        List<String> lore = new ArrayList<>();
        lore.add("&7Queue Type: " + (ranked ? "&6Ranked" : "&7Unranked"));
        lore.add("");

        // Add queue size info
            int queueSize = queueManager.getQueueSize(
                    matchType,
                    ranked,
                    selectedGamemode.getId());
            lore.add("&7Players in queue: &e" + queueSize);


        lore.add("");
        lore.add("&eClick to join queue");

        return ItemBuilder.from(material)
                .name("&a" + formatMatchTypeName(matchType))
                .lore(lore.stream().map(Text::translate).toList())
                .menuItem(event -> {

                    // Check if matchType is supported by the gamemode
                    if (!selectedGamemode.getAvailableMatchTypes().contains(matchType)) {
                        getPlayer().sendMessage(Text.translate("&cThis gamemode does not support " +
                                formatMatchTypeName(matchType)));
                        return;
                    }

                    // Join the queue
                    boolean joined = queueManager.addToQueue(
                            getPlayer().getUniqueId(),
                            matchType,
                            ranked,
                            selectedGamemode.getId());

                    if (joined) {
                        getPlayer().sendMessage(Text.translate("&aJoined queue for " +
                                formatMatchTypeName(matchType) +
                                (ranked ? " (Ranked)" : " (Unranked)")));

                        cancelRefreshTask();
                        // Open queue info menu
                        new QueueInfoMenu(getPlayer(), queueManager, gamemodeManager, plugin).open();
                    } else {
                        getPlayer().sendMessage(Text.translate("&cFailed to join queue"));
                    }
                });
    }

    private String formatMatchTypeName(MatchType matchType) {
        return matchType.name().replace("_", " ");
    }

    private void cancelRefreshTask() {
        if (refreshTask != null && !refreshTask.isCancelled()) {
            refreshTask.cancel();
            refreshTask = null;
        }
    }

    @Override
    public void close(@NotNull HumanEntity player) {
        if (refreshTask != null) {
            refreshTask.cancel();
        }
        super.close(player);
    }
}