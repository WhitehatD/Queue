package me.whitehatd.aquila.queue.commands;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.PaperCommandManager;
import co.aikar.commands.annotation.*;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.manager.tournament.TournamentService;
import me.whitehatd.aquila.queue.manager.tournament.TournamentCooldownService;
import me.whitehatd.aquila.queue.menu.tournament.TournamentListMenu;
import me.whitehatd.aquila.queue.menu.tournament.admin.TournamentGamemodeMenu;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

@Component
@CommandAlias("tournament|tourneys")
public class TournamentCommand extends BaseCommand {

    public TournamentCommand(PaperCommandManager manager) {
        manager.registerCommand(this);
    }

    @Subcommand("help")
    @Description("Shows tournament help.")
    @CommandPermission("aquila.tournament.help")
    public void onHelp(CommandSender sender) {
        sender.sendMessage(Text.translate("&6Tournament Commands:"));
        sender.sendMessage(Text.translate("&e/tournament create <teams> <matchType>"));
        sender.sendMessage(Text.translate("&e/tournament createGuild <teams> <matchType>"));
        sender.sendMessage(Text.translate("&e/tournament list"));
        sender.sendMessage(Text.translate("&e/tournament join <id>"));
        sender.sendMessage(Text.translate("&e/tournament cancel <id>"));
    }

    @Default
    public void onDefault(Player player) {
        new TournamentListMenu(player).open();
    }

    @Subcommand("create")
    @CommandPermission("aquila.tournament.create")
    @CommandCompletion("@numbers @modes")
    @Description("Create a new tournament.")
    public void onCreate(Player player, int numberOfTeams, String matchTypeStr) {
        // Cooldown if no bypass
        if (!player.hasPermission("aquila.tournament.nocooldown")) {
            TournamentCooldownService cds = Services.loadIfPresent(TournamentCooldownService.class);
            if (!cds.canCreate(player.getUniqueId())) {
                long remain = cds.getRemainingSeconds(player.getUniqueId());
                player.sendMessage(Text.translate("&cYou must wait &f" + remain + "s &cbefore creating another tournament."));
                return;
            }
        }
        MatchType matchType;
        try {
            matchType = MatchType.valueOf(matchTypeStr);
        } catch (Exception e) {
            player.sendMessage(Text.translate("&cUnknown match type: " + matchTypeStr));
            return;
        }

        if (numberOfTeams <= 0 || numberOfTeams % 2 != 0) {
            player.sendMessage(Text.translate("&cNumber of teams must be a positive even number."));
            return;
        }

        new TournamentGamemodeMenu(player, numberOfTeams, matchType).open();
    }

    @Subcommand("createGuild")
    @CommandPermission("aquila.tournament.create")
    @CommandCompletion("@numbers @modes")
    @Description("Create a new guild tournament.")
    public void onCreateGuild(Player player, int numberOfTeams, String matchTypeStr) {
        if (!player.hasPermission("aquila.tournament.nocooldown")) {
            TournamentCooldownService cds = Services.loadIfPresent(TournamentCooldownService.class);
            if (!cds.canCreate(player.getUniqueId())) {
                long remain = cds.getRemainingSeconds(player.getUniqueId());
                player.sendMessage(Text.translate("&cYou must wait &f" + remain + "s &cbefore creating another tournament."));
                return;
            }
        }
        MatchType matchType;
        try {
            matchType = MatchType.valueOf(matchTypeStr);
        } catch (Exception e) {
            player.sendMessage(Text.translate("&cUnknown match type: " + matchTypeStr));
            return;
        }

        if (numberOfTeams <= 0 || numberOfTeams % 2 != 0) {
            player.sendMessage(Text.translate("&cNumber of teams must be a positive even number."));
            return;
        }

        // Use existing TournamentGamemodeMenu but pass an additional parameter to indicate it's a guild tournament
        new TournamentGamemodeMenu(player, numberOfTeams, matchType, true).open();

    }

    @Subcommand("setcreatecooldown")
    @CommandPermission("aquila.tournament.setcooldown")
    @Description("Set tournament create cooldown in seconds")
    public void onSetCooldown(CommandSender sender, long seconds) {
        Services.loadIfPresent(TournamentCooldownService.class).setCooldownSeconds(seconds);
        sender.sendMessage(Text.translate("&aTournament create cooldown set to &f" + seconds + "s&a."));
    }

    @Subcommand("getcreatecooldown")
    @CommandPermission("aquila.tournament.setcooldown")
    @Description("Get current tournament create cooldown in seconds")
    public void onGetCooldown(CommandSender sender) {
        TournamentCooldownService cds = Services.loadIfPresent(TournamentCooldownService.class);
        long cooldown = cds.getCooldownSeconds();
        sender.sendMessage(Text.translate("&aCurrent tournament create cooldown is &f" + cooldown + "s&a."));
    }

    @Subcommand("leave")
    public void onLeave(Player p) {
        TournamentService service = Services.loadIfPresent(TournamentService.class);
        service.leaveTournament(p);
    }

    @Subcommand("join")
    public void onJoin(Player p, String id) {
        TournamentService service = Services.loadIfPresent(TournamentService.class);
        service.joinTournament(p, id);
    }

    @Subcommand("cancel")
    public void onCancel(Player p, String id) {
        TournamentService service = Services.loadIfPresent(TournamentService.class);
        service.cancelTournament(p, id);
    }

}
