package me.whitehatd.aquila.queue.commands;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.PaperCommandManager;
import co.aikar.commands.annotation.*;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.bridge.tournament.Tournament;
import me.whitehatd.aquila.queue.manager.TournamentManager;
import me.whitehatd.aquila.queue.bridge.tournament.TournamentState;
import me.whitehatd.aquila.queue.menu.tournament.TournamentListMenu;
import me.whitehatd.aquila.queue.menu.tournament.admin.TournamentGamemodeMenu;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

@Component
@CommandAlias("tournament|tourneys")
public class TournamentCommand extends BaseCommand {

    private final TournamentManager tournamentManager;

    public TournamentCommand(PaperCommandManager manager, TournamentManager tournamentManager) {
        manager.registerCommand(this);
        this.tournamentManager = tournamentManager;
    }

    @Subcommand("help")
    @Description("Shows tournament help.")
    @CommandPermission("aquila.tournament.help")
    public void onHelp(CommandSender sender) {
        sender.sendMessage(Text.translate("&6Tournament Commands:"));
        sender.sendMessage(Text.translate("&e/tournament create <teams> <matchType>"));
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
    @CommandCompletion("[even number] [ONE_VS_ONE, TWO_VS_TWO, THREE_VS_THREE, FOUR_VS_FOUR]")
    @Description("Create a new tournament: /tournament create <numberOfTeams> <matchType>")
    public void onCreate(Player player, int numberOfTeams, String matchTypeStr) {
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

    @Subcommand("join")
    @CommandCompletion("@nothing")
    @Description("Joins a waiting tournament if it has space.")
    public void onJoin(Player player, String tournamentId) {
        Tournament t = tournamentManager.getTournament(tournamentId);
        if (t == null) {
            player.sendMessage(Text.translate("&cNo tournament found with ID: " + tournamentId));
            return;
        }
        if (t.getState() != TournamentState.WAITING) {
            player.sendMessage(Text.translate("&cYou cannot join this tournament at state: " + t.getState().toString().toLowerCase()));
            return;
        }
        int needed = t.getNumberOfTeams() * t.getTeamSize();
        if (t.getPlayerIds().size() >= needed) {
            player.sendMessage(Text.translate("&cThat tournament is already full."));
            return;
        }
        String uuidStr = player.getUniqueId().toString();
        if (t.getPlayerIds().contains(uuidStr)) {
            player.sendMessage(Text.translate("&cYou are already in this tournament."));
            return;
        }
        // Add the player
        t.getPlayerIds().add(uuidStr);
        tournamentManager.saveTournament(t);
        player.sendMessage(Text.translate("&aJoined tournament " + t.getId() + "."));
    }

}
