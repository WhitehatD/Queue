package me.whitehatd.aquila.queue.redis.dto;

import lombok.Data;

/**
 * Published by the arena system when a tournament match completes.
 */
@Data
public class TournamentMatchCompleteMessage {
    private String tournamentId;
    private String matchId;
    private int roundIndex;
    private int matchIndex;
    private int winnerTeamIndex; // 0 = Team A, 1 = Team B, -1 = unknown
}
