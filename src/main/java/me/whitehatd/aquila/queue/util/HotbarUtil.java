package me.whitehatd.aquila.queue.util;

import de.tr7zw.nbtapi.NBTItem;
import gg.supervisor.core.annotation.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;

@Component
public class HotbarUtil {

    public final String KEY_QUEUE_TAG = "aq_queue_item";
    public final String KEY_PANEL_TAG = "aq_panel_item";


    public void applyDefaultHotbar(Player player) {
        player.getInventory().clear();
        player.getInventory().setItemInOffHand(null);

        // 1-based: 3/9 -> index 2, 7/9 -> index 6
        player.getInventory().setItem(2, createQueueCompass());
        player.getInventory().setItem(6, createPanelHead(player));

        player.updateInventory();
    }

    public ItemStack createQueueCompass() {
        ItemStack base = new ItemStack(Material.COMPASS, 1);
        ItemMeta meta = base.getItemMeta();

        meta.displayName(net.kyori.adventure.text.Component.text("Find a Match")
                .color(NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD));

        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        lore.add(net.kyori.adventure.text.Component.text("Right-click to open the queue browser")
                .color(NamedTextColor.GRAY));
        lore.add(net.kyori.adventure.text.Component.text("Solo, duos, and more – jump in!")
                .color(NamedTextColor.DARK_GRAY));
        lore.add(net.kyori.adventure.text.Component.empty());
        lore.add(net.kyori.adventure.text.Component.text("Shortcut: /queue").color(NamedTextColor.YELLOW));
        meta.lore(lore);

        base.setItemMeta(meta);

        NBTItem nbtItem = new NBTItem(base, true);
        nbtItem.setBoolean(KEY_QUEUE_TAG, true);
        return nbtItem.getItem();
    }

    public ItemStack createPanelHead(Player owner) {
        ItemStack base = new ItemStack(Material.PLAYER_HEAD, 1);
        ItemMeta genericMeta = base.getItemMeta();

        if (genericMeta instanceof SkullMeta skullMeta) {
            skullMeta.displayName(net.kyori.adventure.text.Component.text("Profile & Panel")
                    .color(NamedTextColor.AQUA)
                    .decorate(TextDecoration.BOLD));

            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            lore.add(net.kyori.adventure.text.Component.text("Manage your settings, stats, and more")
                    .color(NamedTextColor.GRAY));
            lore.add(net.kyori.adventure.text.Component.empty());
            lore.add(net.kyori.adventure.text.Component.text("Shortcut: /panel").color(NamedTextColor.YELLOW));
            skullMeta.lore(lore);

            skullMeta.setOwningPlayer(owner);

            base.setItemMeta(skullMeta);
        } else {
            base.setItemMeta(genericMeta);
        }

        NBTItem nbtItem = new NBTItem(base, true);
        nbtItem.setBoolean(KEY_PANEL_TAG, true);
        return nbtItem.getItem();
    }
}

