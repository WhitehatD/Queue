package me.whitehatd.aquila.queue.bridge.guild;

import gg.supervisor.util.chat.Text;
import lombok.Data;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;

@Data
public class Guild {
    private String id; // Unique identifier for the guild
    private String name;
    private UUID leader;
    private List<UUID> members = new ArrayList<>();
    private List<UUID> invites = new ArrayList<>();
    private List<UUID> muted = new ArrayList<>();
    private String description = "";
    private int tournamentWins = 0; // Track guild tournament victories
    // List of all defined ranks for this guild.
    private List<GuildRank> ranks = new ArrayList<>();
    // Mapping of member UUIDs to their assigned rank.
    private Map<UUID, GuildRank> memberRanks = new HashMap<>();

    public Guild(String name, UUID leader) {
        this.id = UUID.randomUUID().toString(); // Generate unique ID
        this.name = name;
        this.leader = leader;
    }

    public List<UUID> getOnlyMembers() {
        ArrayList<UUID> onlyMembers = new ArrayList<>(members);
        onlyMembers.remove(leader);

        return onlyMembers;
    }

    public void broadcast(String message, Player... exclude) {
        for (UUID member : members) {
            Player player = Bukkit.getPlayer(member);
            if (player != null) {
                boolean shouldExclude = Arrays.stream(exclude).anyMatch(p -> p.getUniqueId().equals(player.getUniqueId()));
                if(!shouldExclude)
                    player.sendMessage(Text.translate(message));
            }
        }
    }
}

