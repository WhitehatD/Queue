package me.whitehatd.aquila.queue.bridge.player;

import lombok.Data;
import me.whitehatd.aquila.queue.bridge.match.ArmorSlot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Data
public class PlayerData {

    // Identification
    private final UUID uuid;

    public PlayerData(UUID uuid) {
        this.uuid = uuid;
    }

    // Current ELO rating (for ranked matches)
    private int elo = 1000;

    // Cumulative Health/Recovery Data
    private double totalHealthRegenerated = 0;

    // Cumulative Combat Statistics
    private double totalDamageDealt = 0;
    private double totalDamageTaken = 0;
    private int totalHitsLanded = 0;
    private int totalHitsReceived = 0;
    private int totalCriticalHits = 0;
    private int highestComboAchieved = 0;
    private double longestDistanceHit = 0;

    // Cumulative Bow Statistics
    private int totalArrowsShot = 0;
    private int totalArrowsHit = 0;

    // Cumulative Movement Statistics
    private int totalBlocksTraversed = 0;
    private int totalJumps = 0;
    private double totalSprintDistance = 0;

    // ELO accumulators
    private int totalEloGained = 0;
    private int totalEloLost = 0;

    // Cumulative Inventory Usage
    private int totalPotionsUsed = 0;
    private int totalFoodConsumed = 0;
    private Map<ArmorSlot, Double> averageArmorDurability = new HashMap<>();

    // Cumulative Block/Item Interaction Statistics
    private int totalBlocksPlaced = 0;
    private int totalBlocksBroken = 0;
    private int totalItemsPickedUp = 0;
    private int totalItemsDropped = 0;

    // Match counts and streaks
    private int matchesPlayed = 0;
    private int matchesWon = 0;
    private int matchesLost = 0;
    private int currentWinStreak = 0;
    private int currentLossStreak = 0;
}
