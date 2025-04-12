package me.whitehatd.aquila.queue.menu;

import gg.supervisor.core.util.Services;
import gg.supervisor.menu.entities.InteractionModifier;
import gg.supervisor.menu.guis.Pager;
import gg.supervisor.menu.guis.builder.SchemaBuilder;
import gg.supervisor.menu.guis.impl.PersonalizedMenu;
import gg.supervisor.menu.builder.ItemBuilder;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.bridge.gamemode.Gamemode;
import me.whitehatd.aquila.queue.manager.GamemodeManager;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public class GamemodeMenu extends PersonalizedMenu {

    private final GamemodeManager gamemodeManager;
    private final Player player;

    public GamemodeMenu(Player player) {
        super(player, 4, Text.translate("&6Gamemodes"), InteractionModifier.VALUES);
        this.player = player;
        this.gamemodeManager = Services.loadIfPresent(GamemodeManager.class);
        getDecorator().decorate(new SchemaBuilder()
                .add("RRRRRRRRR")
                .add("RRRRRRRRR")
                .add("RRRRRRRRR")
                .add("bbbabdbbc")
                .build());

        populateGamemodes();
    }

    private void populateGamemodes() {
        List<Gamemode> gamemodes = gamemodeManager.getAllGamemodes().stream()
                .filter(Gamemode::isEnabled)
                .sorted(Comparator.comparing(Gamemode::getName))
                .collect(Collectors.toList());

        Pager pager = new Pager(this, 'R').endless(Pager.EndlessType.SIMPLE);
        
        for (Gamemode gamemode : gamemodes) {
            ItemBuilder item = ItemBuilder.from(Material.BOOK)
                    .name(Text.translate("&a" + gamemode.getName()))
                    .lore(List.of(
                        Text.translate("&7Created by: &e" + (gamemode.getCreatorId() != null ? gamemode.getCreatorId() : "Unknown")),
                        Text.translate("&7Available match types: &e" + gamemode.getAvailableMatchTypes().size()),
                        Text.translate(""),
                        Text.translate("&eClick to select this gamemode")
                    ));
            
            pager.add(item.menuItem(event -> {
                // Open match type selection menu for this gamemode
                new MatchTypeQueueMenu(player, Services.loadIfPresent(QueuePlugin.class), gamemode).open();
            }));
        }

        // Previous page button
        getDecorator().add('a', ItemBuilder.from(Material.ARROW)
                .name(Text.translate("&aPrevious Page"))
                .menuItem(event -> pager.previous()));

        // Next page button
        getDecorator().add('d', ItemBuilder.from(Material.ARROW)
                .name(Text.translate("&aNext Page"))
                .menuItem(event -> pager.next()));

        // Close button
        getDecorator().add('c', ItemBuilder.from(Material.BARRIER)
                .name(Text.translate("&cClose"))
                .menuItem(event -> close(player)));
    }
}