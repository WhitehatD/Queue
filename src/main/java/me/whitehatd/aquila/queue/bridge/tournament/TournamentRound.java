package me.whitehatd.aquila.queue.bridge.tournament;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a single round in the tournament bracket.
 */
@Data
public class TournamentRound {
    private int roundIndex;                      // e.g. 0 for first round, 1 for second, etc.
    private List<TournamentMatch> matches = new ArrayList<>();
}

/**
 * Represents a single match within a TournamentRound:
 * - Two teams (each a list of player UUID strings),
 * - Which team eventually won, etc.
 */
@Data
class TournamentMatch {
    private List<String> teamA;
    private List<String> teamB;  // if it's a bye, can be null or empty
    private int winnerTeamIndex; // 0 = A, 1 = B, -1 = not decided

    public TournamentMatch(List<String> teamA, List<String> teamB) {
        this.teamA = teamA;
        this.teamB = teamB;
        this.winnerTeamIndex = -1; // means not decided yet
    }
}
