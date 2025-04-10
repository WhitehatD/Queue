// DemoMatchCommand.java
package me.whitehatd.aquila.queue.commands;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.PaperCommandManager;
import co.aikar.commands.annotation.CommandAlias;
import co.aikar.commands.annotation.Subcommand;
import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.util.Services;
import lombok.extern.java.Log;
import me.whitehatd.aquila.queue.redis.RedisQueuePublisher;
import me.whitehatd.aquila.queue.redis.dto.MatchStartMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Log
@Component
@CommandAlias("queue")
public class DemoMatchCommand extends BaseCommand {

    private final RedisQueuePublisher publisher;

    public DemoMatchCommand(RedisQueuePublisher publisher, PaperCommandManager commandManager) {
        commandManager.registerCommand(this);
        this.publisher = publisher;
    }

    @Subcommand("demo1v1")
    public void demo1v1(Player sender) {
        List<Player> onlinePlayers = new ArrayList<>(Bukkit.getOnlinePlayers());
        if (onlinePlayers.size() < 2) {
            sender.sendMessage("You need at least 2 online players to start a demo 1v1 match.");
            return;
        }

        Player opponent = null;
        for (Player p : onlinePlayers) {
            if (!p.getUniqueId().equals(sender.getUniqueId())) {
                opponent = p;
                break;
            }
        }
        
        if (opponent == null) {
            sender.sendMessage("No opponent could be found.");
            return;
        }

        MatchStartMessage dto = new MatchStartMessage();
        dto.setTeamA(Collections.singletonList(sender.getUniqueId().toString()));
        dto.setTeamB(Collections.singletonList(opponent.getUniqueId().toString()));
        dto.setRanked(false);
        dto.setMatchType("ONE_VS_ONE");
        dto.setTournamentId(null);
        dto.setArenaId(null);
        dto.setMatchScheduledTime(null);
        dto.setExtraSettings(Collections.singletonMap("kit", "default"));

        publisher.sendMatchStart(dto);
        sender.sendMessage("Demo 1v1 match initiation message sent!");
    }
}
