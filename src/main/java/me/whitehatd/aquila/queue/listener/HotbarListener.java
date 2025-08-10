package me.whitehatd.aquila.queue.listener;

import de.tr7zw.nbtapi.NBTItem;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.util.HotbarUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

@Component
public class HotbarListener implements Listener {

    private final HotbarUtil hotbarUtil;

    public HotbarListener(HotbarUtil hotbarUtil) {
        this.hotbarUtil = hotbarUtil;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoinGiveHotbar(PlayerJoinEvent event) {
        hotbarUtil.applyDefaultHotbar(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawnGiveHotbar(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(Services.loadIfPresent(QueuePlugin.class), () -> hotbarUtil.applyDefaultHotbar(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return; // Avoid off-hand double firing
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        ItemStack item = event.getItem();
        if (item == null || item.getType() == Material.AIR) {
            return;
        }

        NBTItem nbt = new NBTItem(item);
        if (nbt.getBoolean(hotbarUtil.KEY_QUEUE_TAG)) {
            event.setCancelled(true);
            event.getPlayer().performCommand("queue");
            return;
        }

        if (nbt.getBoolean(hotbarUtil.KEY_PANEL_TAG)) {
            event.setCancelled(true);
            event.getPlayer().performCommand("panel");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        if ((isProtectedHotbarItem(current)) || (isProtectedHotbarItem(cursor))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        ItemStack cursor = event.getOldCursor();
        if (isProtectedHotbarItem(cursor)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack stack = event.getItemDrop().getItemStack();
        if (isProtectedHotbarItem(stack)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (isProtectedHotbarItem(event.getMainHandItem()) || isProtectedHotbarItem(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    private boolean isProtectedHotbarItem(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR) return false;
        NBTItem nbt = new NBTItem(stack);
        return nbt.getBoolean(hotbarUtil.KEY_QUEUE_TAG) || nbt.getBoolean(hotbarUtil.KEY_PANEL_TAG);
    }
}

