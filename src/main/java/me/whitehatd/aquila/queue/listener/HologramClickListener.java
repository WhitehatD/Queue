package me.whitehatd.aquila.queue.listener;

import eu.decentsoftware.holograms.event.HologramClickEvent;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import lombok.extern.slf4j.Slf4j;
import me.whitehatd.aquila.queue.holograms.HologramService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

@Slf4j
@Component
public class HologramClickListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHologramClick(HologramClickEvent event) {
        String name = event.getHologram().getName();

        // Per-player toggles
        if (name.startsWith("guild_lb_")) {
            Services.loadIfPresent(HologramService.class).onGuildHologramClick(event.getPlayer());
            return;
        }
    }
}


