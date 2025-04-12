package me.whitehatd.aquila.queue.menu;

import gg.supervisor.core.util.Services;
import gg.supervisor.menu.entities.InteractionModifier;
import gg.supervisor.menu.guis.impl.PersonalizedMenu;
import gg.supervisor.menu.builder.ItemBuilder;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.bridge.gamemode.Gamemode;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.manager.GamemodeManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class GamemodeEditMenu extends PersonalizedMenu {

    private final GamemodeManager gamemodeManager;
    private final Gamemode gamemode;
    private final Player player;

    public GamemodeEditMenu(Player player, Gamemode gamemode) {
        super(player, 3, Text.translate("&6Edit: " + gamemode.getName()), InteractionModifier.VALUES);

        this.player = player;
        this.gamemode = gamemode;
        this.gamemodeManager = Services.loadIfPresent(GamemodeManager.class);

        setupMenu();
    }

    private void setupMenu() {
        // Toggle enabled/disabled
        setItem(1, 3, ItemBuilder.from(gamemode.isEnabled() ? Material.LIME_DYE : Material.GRAY_DYE)
                .name(gamemode.isEnabled() ? "&aEnabled" : "&cDisabled")
                .lore(Arrays.asList(
                        Text.translate("&7This gamemode is currently"),
                        Text.translate(gamemode.isEnabled() ? "&aEnabled" : "&cDisabled"),
                        Text.translate("&7Click to toggle")))
                .menuItem(event -> {
                    gamemode.setEnabled(!gamemode.isEnabled());
                    gamemodeManager.updateGamemode(gamemode);
                    setupMenu(); // Refresh the menu
                }));

        // Edit loadout
        setItem(1, 5, ItemBuilder.from(Material.CHEST)
                .name("&6Edit Loadout")
                .lore(Arrays.asList(
                        Text.translate("&7Configure the items that"),
                        Text.translate("&7players will receive")))
                .menuItem(event -> {
                    close(player);
                    new GamemodeLoadoutMenu(player, gamemode).open();
                }));

        // Match types
        setItem(1, 7, ItemBuilder.from(Material.DIAMOND_SWORD)
                .name("&6Available Match Types")
                .lore(getMatchTypeLore())
                .menuItem(event -> {
                    toggleNextMatchType();
                    gamemodeManager.updateGamemode(gamemode);
                    setupMenu(); // Refresh the menu
                }));

        // Delete gamemode
        setItem(3, 5, ItemBuilder.from(Material.BARRIER)
                .name("&cDelete Gamemode")
                .lore(Arrays.asList(
                        Text.translate("&7Permanently remove this gamemode"),
                        Text.translate("&cThis action cannot be undone!")))
                .menuItem(event -> {
                    gamemodeManager.deleteGamemode(gamemode.getId());
                    close(player);
                    player.sendMessage(Text.translate("&cGamemode deleted successfully."));
                }));
    }

    private List<Component> getMatchTypeLore() {
        List<String> lore = new ArrayList<>();
        lore.add("&7Available match types:");

        for (MatchType type : MatchType.values()) {
            boolean enabled = gamemode.getAvailableMatchTypes().contains(type);
            lore.add((enabled ? "&a✓ " : "&c✗ ") + formatMatchTypeName(type));
        }

        lore.add("");
        lore.add("&eClick to toggle match types");

        return lore.stream().map(Text::translate).toList();
    }

    private String formatMatchTypeName(MatchType matchType) {
        return matchType.name().replace("_", " ");
    }

    private void toggleNextMatchType() {
        // Simple toggle - if all are enabled, disable all except 1v1
        // If only some are enabled, enable all
        boolean allEnabled = true;

        for (MatchType type : MatchType.values()) {
            if (!gamemode.getAvailableMatchTypes().contains(type)) {
                allEnabled = false;
                break;
            }
        }

        if (allEnabled) {
            // Disable all except 1v1
            gamemode.getAvailableMatchTypes().clear();
            gamemode.getAvailableMatchTypes().add(MatchType.ONE_VS_ONE);
        } else {
            // Enable all match types
            gamemode.getAvailableMatchTypes().clear();
            gamemode.getAvailableMatchTypes().addAll(Arrays.asList(MatchType.values()));
        }
    }
}