package me.whitehatd.aquila.queue.bridge.guild;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class GuildRank {
    private String name;
    // A positive weight means the rank is active; weight = 0 implies it’s disabled.
    private double weight = 0;
    // Whether this rank is enabled for use.
    private boolean enabled = false;
    // Use a strongly typed list of permission nodes.
    private List<GuildPermission> permissionNodes = new ArrayList<>();

    public GuildRank(String name) {
        this.name = name;
    }
}
