package me.whitehatd.aquila.queue.holograms;

import lombok.Data;

@Data
public class HologramLocation {
    private String id; // e.g., personal, guild, topWins, topElo, modes
    private String world;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private long updatedAt;
}


