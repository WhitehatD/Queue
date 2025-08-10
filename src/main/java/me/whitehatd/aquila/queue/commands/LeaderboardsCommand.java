package me.whitehatd.aquila.queue.commands;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.PaperCommandManager;
import co.aikar.commands.annotation.*;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import me.whitehatd.aquila.queue.holograms.HologramService;
import me.whitehatd.aquila.queue.holograms.HologramService.LocationKey;
import org.bukkit.entity.Player;

@CommandAlias("leaderboards|lb")
@Description("Manage leaderboard holograms")
@Component
public class LeaderboardsCommand extends BaseCommand {

    public LeaderboardsCommand(PaperCommandManager manager) {
        manager.registerCommand(this);
    }

    @Subcommand("set personal")
    @CommandPermission("aquila.leaderboards.set")
    public void setPersonal(Player player) { setHere(player, LocationKey.PERSONAL); }

    @Subcommand("set guild")
    @CommandPermission("aquila.leaderboards.set")
    public void setGuild(Player player) { setHere(player, LocationKey.GUILD); }

    @Subcommand("set topwins")
    @CommandPermission("aquila.leaderboards.set")
    public void setTopWins(Player player) { setHere(player, LocationKey.TOP_WINS); }

    @Subcommand("set topelo")
    @CommandPermission("aquila.leaderboards.set")
    public void setTopElo(Player player) { setHere(player, LocationKey.TOP_ELO); }

    private void setHere(Player player, LocationKey key) {
        HologramService svc = Services.loadIfPresent(HologramService.class);
        svc.relocate(key, player.getLocation());
        player.sendMessage(gg.supervisor.util.chat.Text.translate("&aSet &f" + key.name() + " &ahologram position to your current location and refreshed."));
    }
}


