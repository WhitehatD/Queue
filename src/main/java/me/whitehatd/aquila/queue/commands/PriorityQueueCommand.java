package me.whitehatd.aquila.queue.commands;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.PaperCommandManager;
import co.aikar.commands.annotation.*;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import gg.supervisor.util.chat.Text;
import me.whitehatd.aquila.queue.objects.priority.PriorityQueueRepository;
import me.whitehatd.aquila.queue.objects.priority.RankPriority;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.group.Group;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Component
@CommandAlias("priorityqueue|pq")
@CommandPermission("aquila.admin")
public class PriorityQueueCommand extends BaseCommand {

    public PriorityQueueCommand(PaperCommandManager commandManager) {
        commandManager.registerCommand(this);
    }

    private PriorityQueueRepository getPriorityRepository() {
        return Services.loadIfPresent(PriorityQueueRepository.class);
    }

    @Default
    @Description("Shows priority queue help")
    public void onDefault(Player player) {
        player.sendMessage(Text.translate("&6Priority Queue Commands:"));
        player.sendMessage(Text.translate("&e/pq list &7- Shows current rank priorities"));
        player.sendMessage(Text.translate("&e/pq set <rank> <priority> &7- Set priority for a rank"));
        player.sendMessage(Text.translate("&e/pq update &7- Remove priorities for deleted LuckPerms ranks"));
    }

    @Subcommand("list")
    @Description("Shows current rank priorities")
    public void onList(Player player) {
        PriorityQueueRepository priorityRepository = getPriorityRepository();
        if (priorityRepository == null) {
            player.sendMessage(Text.translate("&cPriority repository is not available."));
            return;
        }

        Collection<RankPriority> priorities = priorityRepository.values();

        if (priorities.isEmpty()) {
            player.sendMessage(Text.translate("&cNo rank priorities are currently set."));
            return;
        }

        player.sendMessage(Text.translate("&6Current Rank Priorities:"));
        priorities.stream()
                .sorted((a, b) -> Integer.compare(b.getPriority(), a.getPriority()))
                .forEach(priority ->
                    player.sendMessage(Text.translate("&e" + priority.getRankName() + " &7- &a" + priority.getPriority()))
                );
    }

    @Subcommand("set")
    @CommandCompletion("@luckperms-groups")
    @Description("Set priority for a rank")
    public void onSet(Player player, String rankName, int priority) {
        if (priority < 0) {
            player.sendMessage(Text.translate("&cPriority cannot be negative."));
            return;
        }

        PriorityQueueRepository priorityRepository = getPriorityRepository();
        if (priorityRepository == null) {
            player.sendMessage(Text.translate("&cPriority repository is not available."));
            return;
        }

        // Verify rank exists in LuckPerms
        try {
            var registration = Bukkit.getServicesManager().getRegistration(LuckPerms.class);
            if (registration == null) {
                player.sendMessage(Text.translate("&cLuckPerms is not available."));
                return;
            }

            Group group = registration.getProvider().getGroupManager().getGroup(rankName);
            if (group == null) {
                player.sendMessage(Text.translate("&cRank '" + rankName + "' does not exist in LuckPerms."));
                return;
            }
        } catch (Exception e) {
            player.sendMessage(Text.translate("&cFailed to verify rank with LuckPerms."));
            return;
        }

        // Check if rank already has a priority set
        RankPriority existing = priorityRepository.find(rankName);

        if (existing != null) {
            existing.setPriority(priority);
            priorityRepository.save(rankName, existing);
            player.sendMessage(Text.translate("&aUpdated priority for rank &e" + rankName + " &ato &e" + priority));
        } else {
            RankPriority newPriority = new RankPriority();
            newPriority.setRankName(rankName);
            newPriority.setPriority(priority);
            priorityRepository.save(rankName, newPriority);
            player.sendMessage(Text.translate("&aSet priority for rank &e" + rankName + " &ato &e" + priority));
        }
    }

    @Subcommand("update")
    @Description("Remove priorities for deleted LuckPerms ranks")
    public void onUpdate(Player player) {
        PriorityQueueRepository priorityRepository = getPriorityRepository();
        if (priorityRepository == null) {
            player.sendMessage(Text.translate("&cPriority repository is not available."));
            return;
        }

        try {
            var registration = Bukkit.getServicesManager().getRegistration(LuckPerms.class);
            if (registration == null) {
                player.sendMessage(Text.translate("&cLuckPerms is not available."));
                return;
            }

            List<String> existingGroups = registration.getProvider().getGroupManager().getLoadedGroups()
                    .stream()
                    .map(Group::getName)
                    .toList();

            Collection<RankPriority> allPriorities = priorityRepository.values();
            List<RankPriority> toRemove = new ArrayList<>();

            for (RankPriority priority : allPriorities) {
                if (!existingGroups.contains(priority.getRankName())) {
                    toRemove.add(priority);
                }
            }

            if (toRemove.isEmpty()) {
                player.sendMessage(Text.translate("&aAll rank priorities are up to date."));
                return;
            }

            for (RankPriority priority : toRemove) {
                priorityRepository.delete(priority.getRankName());
            }

            player.sendMessage(Text.translate("&aRemoved priorities for &e" + toRemove.size() + " &adeleted ranks:"));
            toRemove.forEach(priority ->
                player.sendMessage(Text.translate("&7- &c" + priority.getRankName()))
            );

        } catch (Exception e) {
            player.sendMessage(Text.translate("&cFailed to update priorities: " + e.getMessage()));
        }
    }
}
