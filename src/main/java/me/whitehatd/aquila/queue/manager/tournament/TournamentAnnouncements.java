package me.whitehatd.aquila.queue.manager.tournament;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.QueuePlugin;
import me.whitehatd.aquila.queue.bridge.gamemode.GamemodeRepository;
import me.whitehatd.aquila.queue.bridge.guild.GuildRepository;
import me.whitehatd.aquila.queue.bridge.tournament.Tournament;
import me.whitehatd.aquila.queue.bridge.tournament.TournamentState;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Utility class for sending attractive tournament announcements to players.
 */
@Component
public class TournamentAnnouncements {

    private static final String LINE_SEPARATOR = "&6&m----------------------------------------";
    private static final String TOURNAMENT_PREFIX = "&6⚔ &eTournament &6⚔";

    private final QueuePlugin plugin;
    private final GamemodeRepository gamemodeRepo;
    private final GuildRepository guildRepo;

    public TournamentAnnouncements(QueuePlugin plugin, GamemodeRepository gamemodeRepo, GuildRepository guildRepo) {
        this.plugin = plugin;
        this.gamemodeRepo = gamemodeRepo;
        this.guildRepo = guildRepo;
    }

    /**
     * Announces a joinable tournament to all players in the lobby
     */
    public void announceJoinableTournament(Tournament tournament) {
        if (tournament.getState() != TournamentState.WAITING) {
            return;
        }

        // Get gamemode display name
        String gamemodeDisplayName = "Unknown";
        if (gamemodeRepo.find(tournament.getGamemodeId()) != null) {
            gamemodeDisplayName = gamemodeRepo.find(tournament.getGamemodeId()).getName();
        }

        int currentPlayers = tournament.getPlayerIds().size();
        int maxPlayers = tournament.getNumberOfTeams() * tournament.getTeamSize();
        int freeSlots = maxPlayers - currentPlayers;

        String tournamentType = tournament.isGuildTournament() ? "Guild Tournament" : "Tournament";
        String format = tournament.getTeamSize() + "v" + tournament.getTeamSize();

        // Prize info display if available
        List<String> prizeLines = new ArrayList<>();
        if (tournament.getPrize() != null && !tournament.getPrize().isEmpty()) {
            prizeLines = splitDescription(tournament.getPrize(), 40);
        }

        // Send announcement to all players
        for (Player player : Bukkit.getOnlinePlayers()) {
            // Header
            player.sendMessage(Text.translate(LINE_SEPARATOR));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate(TOURNAMENT_PREFIX));
            player.sendMessage(Text.translate("&eA new &6" + tournamentType + " &eis waiting for players!"));
            player.sendMessage(Text.translate(""));

            // Tournament details
            player.sendMessage(Text.translate("&e▶ &fGamemode: &b" + gamemodeDisplayName));
            player.sendMessage(Text.translate("&e▶ &fFormat: &b" + format));
            player.sendMessage(Text.translate("&e▶ &fPlayers: &b" + currentPlayers + "/" + maxPlayers + " &7(" + freeSlots + " slots remaining)"));

            // Prize display if available
            if (!prizeLines.isEmpty()) {
                player.sendMessage(Text.translate("&e▶ &fPrize:"));
                for (String line : prizeLines) {
                    player.sendMessage(Text.translate("&d  " + line));
                }
            }

            player.sendMessage(Text.translate(""));

            // Clickable join button using Adventure API
            TextComponent joinButton = net.kyori.adventure.text.Component.text("[Click here to join]")
                    .color(NamedTextColor.GREEN)
                    .decorate(TextDecoration.BOLD)
                    .clickEvent(ClickEvent.runCommand("/tournament join " + tournament.getId()));

            player.sendMessage(joinButton);
            player.sendMessage(Text.translate(LINE_SEPARATOR));
        }
    }

    /**
     * Announces when a tournament starts to all players
     */
    public void announceTournamentStart(Tournament tournament) {
        // Get gamemode display name
        String gamemodeDisplayName = "Unknown";
        if (gamemodeRepo.find(tournament.getGamemodeId()) != null) {
            gamemodeDisplayName = gamemodeRepo.find(tournament.getGamemodeId()).getName();
        }

        String tournamentType = tournament.isGuildTournament() ? "Guild Tournament" : "Tournament";
        String format = tournament.getTeamSize() + "v" + tournament.getTeamSize();

        // Prize info display if available
        List<String> prizeLines = new ArrayList<>();
        if (tournament.getPrize() != null && !tournament.getPrize().isEmpty()) {
            prizeLines = splitDescription(tournament.getPrize(), 40);
        }

        // Send announcement to all players
        for (Player player : Bukkit.getOnlinePlayers()) {
            // Header
            player.sendMessage(Text.translate(LINE_SEPARATOR));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate(TOURNAMENT_PREFIX));
            player.sendMessage(Text.translate("&6" + tournamentType + " &ehas started!"));
            player.sendMessage(Text.translate(""));

            // Tournament details
            player.sendMessage(Text.translate("&e▶ &fGamemode: &b" + gamemodeDisplayName));
            player.sendMessage(Text.translate("&e▶ &fFormat: &b" + format));
            player.sendMessage(Text.translate("&e▶ &fTeams: &b" + tournament.getNumberOfTeams()));

            // Prize display if available
            if (!prizeLines.isEmpty()) {
                player.sendMessage(Text.translate("&e▶ &fPrize:"));
                for (String line : prizeLines) {
                    player.sendMessage(Text.translate("&d  " + line));
                }
            }

            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate("&eGood luck to all participants!"));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate(LINE_SEPARATOR));
        }
    }

    /**
     * Announces when a tournament is completed to all players
     */
    public void announceTournamentCompletion(Tournament tournament) {
        if (tournament.getState() != TournamentState.COMPLETED) {
            return;
        }

        // Get gamemode display name
        String gamemodeDisplayName = "Unknown";
        if (gamemodeRepo.find(tournament.getGamemodeId()) != null) {
            gamemodeDisplayName = gamemodeRepo.find(tournament.getGamemodeId()).getName();
        }

        String tournamentType = tournament.isGuildTournament() ? "Guild Tournament" : "Tournament";
        String format = tournament.getTeamSize() + "v" + tournament.getTeamSize();

        // Determine winners based on tournament type
        String winnerDisplay = "&cNo winners determined";

        if (tournament.isGuildTournament() && tournament.getWinningGuildId() != null) {
            winnerDisplay = "&6Winner Guild: &e" + guildRepo.find(tournament.getWinningGuildId()).getName();
        } else if (!tournament.isGuildTournament() && tournament.getWinningPlayerIds() != null && !tournament.getWinningPlayerIds().isEmpty()) {
            // For regular tournament, display player names
            List<String> winnerNames = new ArrayList<>();
            for (String winnerId : tournament.getWinningPlayerIds()) {
                Player winner = Bukkit.getPlayer(UUID.fromString(winnerId));
                if (winner != null) {
                    winnerNames.add(winner.getName());
                }
            }
            winnerDisplay = "&6Winners: &e" + String.join(", ", winnerNames);
        }

        // Prize info display if available
        List<String> prizeLines = new ArrayList<>();
        if (tournament.getPrize() != null && !tournament.getPrize().isEmpty()) {
            prizeLines = splitDescription(tournament.getPrize(), 40);
        }

        // Send announcement to all players
        for (Player player : Bukkit.getOnlinePlayers()) {
            // Header
            player.sendMessage(Text.translate(LINE_SEPARATOR));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate(TOURNAMENT_PREFIX));
            player.sendMessage(Text.translate("&6" + tournamentType + " &ehas ended!"));
            player.sendMessage(Text.translate(""));

            // Tournament details
            player.sendMessage(Text.translate("&e▶ &fGamemode: &b" + gamemodeDisplayName));
            player.sendMessage(Text.translate("&e▶ &fFormat: &b" + format));
            player.sendMessage(Text.translate("&e▶ " + winnerDisplay));

            // Prize display if available
            if (!prizeLines.isEmpty()) {
                player.sendMessage(Text.translate("&e▶ &fPrize:"));
                for (String line : prizeLines) {
                    player.sendMessage(Text.translate("&d  " + line));
                }
            }

            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate("&eCongratulations to the winners!"));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate(LINE_SEPARATOR));
        }
    }


    public void announceTournamentCancelled(Tournament tournament) {
        // Gamemode
        String gamemodeDisplayName = "Unknown";
        if (gamemodeRepo.find(tournament.getGamemodeId()) != null) {
            gamemodeDisplayName = gamemodeRepo.find(tournament.getGamemodeId()).getName();
        }

        String tournamentType = tournament.isGuildTournament() ? "Guild Tournament" : "Tournament";
        String format = tournament.getTeamSize() + "v" + tournament.getTeamSize();

        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(Text.translate(LINE_SEPARATOR));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate(TOURNAMENT_PREFIX));
            player.sendMessage(Text.translate("&c" + tournamentType + " has been cancelled."));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate("&e▶ &fGamemode: &b" + gamemodeDisplayName));
            player.sendMessage(Text.translate("&e▶ &fFormat: &b" + format));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate("&7We’ll announce the next one soon."));
            player.sendMessage(Text.translate(""));
            player.sendMessage(Text.translate(LINE_SEPARATOR));
        }
    }


    /**
     * Periodically announces joinable tournaments (every 2 minutes)
     */
    public void scheduleRecurringAnnouncement(Tournament tournament, long delaySeconds) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // Only announce if still in WAITING state
            if (tournament.getState() == TournamentState.WAITING) {
                announceJoinableTournament(tournament);
                // Schedule next announcement
                scheduleRecurringAnnouncement(tournament, 30);
            }
        }, delaySeconds * 20L); // Convert to ticks
    }

    /**
     * Splits a longer text into multiple lines for better readability
     */
    private List<String> splitDescription(String text, int lineLength) {
        List<String> result = new ArrayList<>();
        String[] words = text.split("\\s+");
        StringBuilder currentLine = new StringBuilder();

        for (String word : words) {
            if (currentLine.length() + word.length() > lineLength) {
                result.add(currentLine.toString());
                currentLine = new StringBuilder();
            }
            if (currentLine.length() > 0) {
                currentLine.append(" ");
            }
            currentLine.append(word);
        }

        if (currentLine.length() > 0) {
            result.add(currentLine.toString());
        }

        return result;
    }
}
