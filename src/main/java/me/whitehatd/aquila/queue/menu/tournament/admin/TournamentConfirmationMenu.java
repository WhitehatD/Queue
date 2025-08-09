package me.whitehatd.aquila.queue.menu.tournament.admin;

import gg.supervisor.core.util.Services;
import gg.supervisor.menu.builder.ItemBuilder;
import gg.supervisor.menu.entities.InteractionModifier;
import gg.supervisor.menu.guis.builder.SchemaBuilder;
import gg.supervisor.menu.guis.impl.PersonalizedMenu;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.bridge.gamemode.Gamemode;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.bridge.tournament.Tournament;
import me.whitehatd.aquila.queue.manager.tournament.TournamentCooldownService;
import me.whitehatd.aquila.queue.manager.tournament.TournamentManager;
import me.whitehatd.aquila.queue.bridge.tournament.TournamentState;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class TournamentConfirmationMenu extends PersonalizedMenu {

    private final Player player;
    private final Gamemode gamemode;
    private final MatchType matchType;
    private final int numberOfTeams;
    private final boolean isGuildTournament;
    private final String prize;

    public TournamentConfirmationMenu(Player player, Gamemode gamemode, MatchType matchType, int numberOfTeams) {
        this(player, gamemode, matchType, numberOfTeams, false, null);
    }

    public TournamentConfirmationMenu(Player player, Gamemode gamemode, MatchType matchType, int numberOfTeams, boolean isGuildTournament) {
        this(player, gamemode, matchType, numberOfTeams, isGuildTournament, null);
    }

    public TournamentConfirmationMenu(Player player, Gamemode gamemode, MatchType matchType, int numberOfTeams, boolean isGuildTournament, String prize) {
        super(player, 4, Text.translate(isGuildTournament ? "&6Confirm Guild Tournament" : "&6Confirm Tournament"), InteractionModifier.VALUES);
        this.player = player;
        this.gamemode = gamemode;
        this.matchType = matchType;
        this.numberOfTeams = numberOfTeams;
        this.isGuildTournament = isGuildTournament;
        this.prize = prize;

        setupMenu();
    }

    private void setupMenu() {
        getDecorator().decorate(new SchemaBuilder()
                .add("    I    ")
                .add("         ")
                .add("  C   <  ")
                .add("         ")
                .build());

        // Build lore with tournament info
        List<String> lore = new ArrayList<>();
        lore.add("&7Gamemode: &a" + gamemode.getName());
        lore.add("&7MatchType: &a" + matchType.name());

        lore.add("&7Number of Teams: &a" + numberOfTeams);
        lore.add("&7Total Players Needed: &a" + (numberOfTeams * matchType.getSize()));

        if(!isGuildTournament)
            lore.add("&7Team Size: &a" + matchType.getSize());

        if (isGuildTournament) {
            lore.add("&7Guild Tournament: &aYes");
            lore.add("&7Players Per Guild: &a" + matchType.getSize());
        }

        // Prize info - use splitDescription for multi-line support
        if (prize != null && !prize.isEmpty()) {
            lore.add("&7Prize:");
            List<String> descLines = splitDescription(prize, 30);
            for (String line : descLines) {
                lore.add("&f" + line);
            }
        } else {
            lore.add("&7Prize: &cNo prize set");
        }

        // Info item
        getDecorator().add('I', ItemBuilder.from(Material.PAPER)
                .name(Text.translate("&eTournament Info"))
                .lore(lore.stream().map(Text::translate).toList())
                .menuItem()
        );

        // Confirm
        getDecorator().add('C', ItemBuilder.from(Material.EMERALD_BLOCK)
                .name(Text.translate("&aConfirm"))
                .lore(List.of(Text.translate("&7Click to create this tournament")))
                .menuItem(e -> {
                    createTournament();
                    close(player);
                })
        );

        // Cancel
        getDecorator().add('<', ItemBuilder.from(Material.BARRIER)
                .name(Text.translate("&cCancel"))
                .lore(List.of(Text.translate("&7Click to cancel")))
                .menuItem(e -> {
                    close(player);
                    player.sendMessage(Text.translate("&cTournament creation cancelled."));
                })
        );
    }

    private void createTournament() {
        TournamentManager tm = Services.loadIfPresent(TournamentManager.class);
        Tournament t;

        if (isGuildTournament) {
            // Use the guild tournament creation method
            t = tm.createGuildTournament(
                    UUID.randomUUID().toString(),
                    gamemode.getId(),
                    player.getUniqueId().toString(),
                    numberOfTeams,
                    matchType.getSize());

            player.sendMessage(Text.translate("&aGuild tournament created with ID &e" + t.getId()));
        } else {
            // Standard tournament creation
            t = tm.createTournament(
                    UUID.randomUUID().toString(),
                    gamemode.getId(),
                    player.getUniqueId().toString(),
                    numberOfTeams,
                    matchType.getSize());

            player.sendMessage(Text.translate("&aTournament created with ID &e" + t.getId()));
        }

        if (prize != null && !prize.isEmpty()) {
            t.setPrize(prize);
            tm.saveTournament(t);
        }
    }

    private List<String> splitDescription(String description, int maxCharsPerLine) {
        List<String> lines = new ArrayList<>();

        if (description == null || description.isEmpty()) {
            lines.add("No description provided");
            return lines;
        }

        String[] words = description.split(" ");
        StringBuilder currentLine = new StringBuilder();

        for (String word : words) {
            if (currentLine.length() + word.length() + 1 <= maxCharsPerLine) {
                if (currentLine.length() > 0) {
                    currentLine.append(" ");
                }
                currentLine.append(word);
            } else {
                lines.add(currentLine.toString());
                currentLine = new StringBuilder(word);
            }
        }

        if (currentLine.length() > 0) {
            lines.add(currentLine.toString());
        }

        return lines;
    }
}
