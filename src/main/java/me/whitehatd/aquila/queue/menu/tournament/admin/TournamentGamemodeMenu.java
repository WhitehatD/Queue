package me.whitehatd.aquila.queue.menu.tournament.admin;

import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import gg.supervisor.menu.builder.ItemBuilder;
import gg.supervisor.menu.entities.InteractionModifier;
import gg.supervisor.menu.guis.Pager;
import gg.supervisor.menu.guis.builder.SchemaBuilder;
import gg.supervisor.menu.guis.impl.PersonalizedMenu;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.bridge.gamemode.Gamemode;
import me.whitehatd.aquila.queue.bridge.match.MatchType;
import me.whitehatd.aquila.queue.manager.GamemodeManager;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class TournamentGamemodeMenu extends PersonalizedMenu {

    private final Player player;
    private final int numberOfTeams;
    private final MatchType matchType;
    private final GamemodeManager gamemodeManager;
    private final boolean isGuildTournament;

    public TournamentGamemodeMenu(Player player, int numberOfTeams, MatchType matchType) {
        this(player, numberOfTeams, matchType, false);
    }

    public TournamentGamemodeMenu(Player player, int numberOfTeams, MatchType matchType, boolean isGuildTournament) {
        super(player, 6, Text.translate(isGuildTournament ? "&5Select Gamemode for Guild Tournament" : "&5Select Gamemode for Tournament"), InteractionModifier.VALUES);
        this.player = player;
        this.numberOfTeams = numberOfTeams;
        this.matchType = matchType;
        this.isGuildTournament = isGuildTournament;
        this.gamemodeManager = Services.loadIfPresent(GamemodeManager.class);

        getDecorator().decorate(new SchemaBuilder()
                .add("         ")
                .add(" RRRRRRR ")
                .add(" RRRRRRR ")
                .add(" RRRRRRR ")
                .add("  < c >  ")
                .add("         ")
                .build());

        populateGamemodes();
    }

    private void populateGamemodes() {
        List<Gamemode> gamemodes = gamemodeManager.getAllGamemodes().stream()
                .filter(Gamemode::isEnabled)
                .sorted(Comparator.comparing(Gamemode::getName))
                .toList();

        Pager pager = new Pager(this, 'R').endless(Pager.EndlessType.SIMPLE);

        for (Gamemode gamemode : gamemodes) {
            // Build icon
            ItemBuilder item;
            try {
                ItemStack iconItem = SupervisorLoader.GSON.fromJson(
                        gamemode.getIconJson(),
                        ItemStack.class
                );
                if (iconItem != null) {
                    item = ItemBuilder.from(iconItem);
                } else {
                    item = ItemBuilder.from(Material.BOOK);
                }
            } catch (Exception e) {
                item = ItemBuilder.from(Material.BOOK);
            }

            // Build lore
            List<String> lore = new ArrayList<>();
            String description = gamemode.getDescription();
            if (description != null && !description.isEmpty()) {
                lore.addAll(splitDescription(description, 30));
            }
            lore.add("");
            lore.add("&7Teams: &e" + numberOfTeams);
            lore.add("&7Match Type: &e" + matchType);

            if(!isGuildTournament)
                lore.add("&7Team Size: &e" + matchType.getSize());

            if (isGuildTournament) {
                lore.add("&7Guild Tournament: &aYes");
                lore.add("&7Players Per Guild: &e" + matchType.getSize());
            }

            lore.add("&eClick to select!");

            item.name(Text.translate("&a" + gamemode.getName()))
                .lore(lore.stream().map(Text::translate).toList());

            pager.add(item.menuItem(event -> {
                // Once they click this gamemode, open a confirmation menu with guild tournament flag
                new TournamentConfirmationMenu(
                        player, gamemode, matchType, numberOfTeams, isGuildTournament
                ).open();
            }));
        }

        // Pager controls
        getDecorator().add('<', ItemBuilder.from(Material.ARROW)
                .name(Text.translate("&aPrevious Page"))
                .menuItem(e -> pager.previous()));
        getDecorator().add('>', ItemBuilder.from(Material.ARROW)
                .name(Text.translate("&aNext Page"))
                .menuItem(e -> pager.next()));
        getDecorator().add('c', ItemBuilder.from(Material.BARRIER)
                .name(Text.translate("&cCancel"))
                .menuItem(e -> {
                    close(player);
                    player.sendMessage(Text.translate("&cTournament creation cancelled."));
                }));

        getDecorator().set(' ', ItemBuilder.from(Material.GRAY_STAINED_GLASS_PANE).menuItem());
    }

    private List<String> splitDescription(String text, int lineLength) {
        List<String> result = new ArrayList<>();
        String[] words = text.split("\\s+");
        StringBuilder currentLine = new StringBuilder("&7");

        for (String word : words) {
            if (currentLine.length() + word.length() > lineLength) {
                result.add(currentLine.toString());
                currentLine = new StringBuilder("&7");
            }
            if (currentLine.length() > 2) { // 2 is the length of "&7"
                currentLine.append(" ");
            }
            currentLine.append(word);
        }

        if (currentLine.length() > 2) {
            result.add(currentLine.toString());
        }

        return result;
    }
}
