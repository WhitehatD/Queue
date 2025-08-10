package me.whitehatd.aquila.queue.manager.tournament;

import gg.supervisor.core.annotation.Component;
import lombok.Getter;
import me.whitehatd.aquila.queue.bridge.player.PlayerData;
import me.whitehatd.aquila.queue.bridge.player.PlayerRepository;

import java.util.UUID;

@Component
public class TournamentCooldownService {

    @Getter
    private volatile long cooldownSeconds = 60; // default

    private final PlayerRepository repo;

    public TournamentCooldownService(PlayerRepository repo) {
        this.repo = repo;
    }

    public boolean canCreate(UUID playerId) {
        PlayerData pd = repo.find(playerId.toString());
        long last = pd != null ? pd.getLastTournamentCreateAtMs() : 0L;
        long now = System.currentTimeMillis();
        return (now - last) >= cooldownSeconds * 1000L;
    }

    public long getRemainingSeconds(UUID playerId) {
        PlayerData pd = repo.find(playerId.toString());
        long last = pd != null ? pd.getLastTournamentCreateAtMs() : 0L;
        long now = System.currentTimeMillis();
        long remaining = cooldownSeconds * 1000L - (now - last);
        return Math.max(0L, (remaining + 999) / 1000); // ceil to seconds
    }

    public void recordCreate(UUID playerId) {
        PlayerData pd = repo.find(playerId.toString());
        if (pd != null) {
            pd.setLastTournamentCreateAtMs(System.currentTimeMillis());
            repo.save(playerId.toString(), pd);
        }
    }

    public void setCooldownSeconds(long seconds) {
        if (seconds < 0) seconds = 0;
        this.cooldownSeconds = seconds;
    }

}


