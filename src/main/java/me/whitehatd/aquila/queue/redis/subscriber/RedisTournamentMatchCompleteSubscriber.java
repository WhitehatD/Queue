package me.whitehatd.aquila.queue.redis.subscriber;

import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import lombok.extern.java.Log;
import me.whitehatd.aquila.queue.redis.dto.tournament.TournamentMatchCompleteMessage;
import me.whitehatd.aquila.queue.manager.tournament.TournamentService;
import me.whitehatd.aquila.queue.util.ServerConfig;
import redis.clients.jedis.JedisPubSub;

@Log
public class RedisTournamentMatchCompleteSubscriber extends JedisPubSub {

    private static final String CHANNEL_BASE = "tournament.match.complete.";

    @Override
    public void onMessage(String channel, String message) {
        try {
            ServerConfig config = Services.loadIfPresent(ServerConfig.class);
            if (config == null) {
                log.severe("ServerConfig not available, cannot process tournament match complete message");
                return;
            }

            String expectedChannel = CHANNEL_BASE + config.getServerName();

            if (!expectedChannel.equals(channel)) {
                log.info("Ignoring message on unexpected channel: " + channel);
                return;
            }

            log.info("Processing tournament match complete on channel: " + channel);
            TournamentMatchCompleteMessage dto = SupervisorLoader.GSON.fromJson(message, TournamentMatchCompleteMessage.class);

            TournamentService tournamentService = Services.loadIfPresent(TournamentService.class);
            if (tournamentService == null) {
                log.severe("TournamentService not available, cannot process match completion");
                return;
            }

            log.info("Tournament match completed - tournament: " + dto.getTournamentId() +
                    ", round: " + dto.getRoundIndex() +
                    ", match: " + dto.getMatchIndex() +
                    ", winner: Team " + dto.getWinnerTeamIndex());

            tournamentService.onMatchComplete(dto);
            log.info("Tournament match completion processed successfully");
        } catch (Exception e) {
            log.severe("Error handling tournament match complete: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
