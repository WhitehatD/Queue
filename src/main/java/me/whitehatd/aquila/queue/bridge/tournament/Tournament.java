package me.whitehatd.aquila.queue.bridge.tournament;

import lombok.Data;

import java.util.*;

@Data
public class Tournament {
    private String id;
    private String gamemodeId;
    private String creatorUuid;
    private int numberOfTeams;
    private int teamSize;  // from matchType
    private long createdAt;
    private String prize; // Tournament prize description

    private TournamentState state;
    private List<String> playerIds = new ArrayList<>();

    // Guild tournament tracking
    private boolean isGuildTournament = false;
    private Map<String, List<String>> guildToPlayerIds = new HashMap<>(); // Maps guild name to list of player UUIDs
    private String winningGuildId; // Added to track the winning guild in guild tournaments

    // Tournament winner tracking
    private List<String> winningPlayerIds = new ArrayList<>(); // Store the winning players' UUIDs

    private List<TournamentRound> rounds = new ArrayList<>();

    // Timestamps for final
    private long startTime;
    private long endTime;

    public int getGuildPlayerCount(String guildId) {
        List<String> guildPlayers = guildToPlayerIds.getOrDefault(guildId, new ArrayList<>());
        return guildPlayers.size();
    }

    public boolean addGuildPlayer(String guildId, String playerUuid) {
        List<String> guildPlayers = guildToPlayerIds.getOrDefault(guildId, new ArrayList<>());

        // Check if max players per guild limit would be exceeded - use teamSize directly
        if (guildPlayers.size() >= teamSize) {
            return false;
        }

        // Add player to guild list
        if (!guildPlayers.contains(playerUuid)) {
            guildPlayers.add(playerUuid);
            guildToPlayerIds.put(guildId, guildPlayers);
            return true;
        }

        return false;
    }

    public void removeGuildPlayer(String guildId, String playerUuid) {
        List<String> guildPlayers = guildToPlayerIds.getOrDefault(guildId, new ArrayList<>());
        guildPlayers.remove(playerUuid);

        if (guildPlayers.isEmpty()) {
            guildToPlayerIds.remove(guildId);
        } else {
            guildToPlayerIds.put(guildId, guildPlayers);
        }
    }
}
