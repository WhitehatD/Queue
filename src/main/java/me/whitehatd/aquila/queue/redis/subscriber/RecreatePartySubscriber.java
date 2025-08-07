package me.whitehatd.aquila.queue.redis.subscriber;

import gg.supervisor.core.loader.SupervisorLoader;
import gg.supervisor.core.util.Services;
import gg.supervisor.util.chat.Text;
import lombok.extern.java.Log;
import me.whitehatd.aquila.queue.bridge.party.Party;
import me.whitehatd.aquila.queue.bridge.party.PartyManager;
import me.whitehatd.aquila.queue.redis.dto.RecreatePartyMessage;
import me.whitehatd.aquila.queue.util.ServerConfig;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import redis.clients.jedis.JedisPubSub;

import java.util.UUID;

@Log
public class RecreatePartySubscriber extends JedisPubSub {

    private static final String CHANNEL_BASE = "queue.party.recreate.";

    @Override
    public void onMessage(String channel, String message) {
        try {
            ServerConfig config = Services.loadIfPresent(ServerConfig.class);
            if (config == null) {
                log.severe("ServerConfig not available, cannot process party recreation message");
                return;
            }

            String expectedChannel = CHANNEL_BASE + config.getServerName();

            if (!expectedChannel.equals(channel)) {
                log.info("Ignoring message on unexpected channel: " + channel);
                return;
            }

            log.info("Processing party recreation message on channel: " + channel);
            RecreatePartyMessage dto = SupervisorLoader.GSON.fromJson(message, RecreatePartyMessage.class);

            if (dto.getLeaderId() == null || dto.getPartyMembers() == null) {
                log.warning("Received invalid party recreation message with null leader or members");
                return;
            }

            log.info("Recreating party with leader: " + dto.getLeaderId() +
                    " and " + dto.getPartyMembers().size() + " members");

            Player leader = Bukkit.getPlayer(UUID.fromString(dto.getLeaderId()));
            if (leader == null) {
                log.warning("Party leader is offline, cannot recreate party");
                return;
            }

            PartyManager partyManager = Services.getService(PartyManager.class);
            if (partyManager == null) {
                log.severe("PartyManager not available, cannot recreate party");
                return;
            }

            // Create the new party with the leader
            Party newParty = partyManager.createParty(leader.getUniqueId().toString());
            log.info("Created new party with leader: " + leader.getName());

            // Add all online members to the party
            int addedMembers = 0;
            for (String playerId : dto.getPartyMembers()) {
                if (playerId.equals(dto.getLeaderId())) continue; // Skip leader, already added

                Player player = Bukkit.getPlayer(UUID.fromString(playerId));
                if (player != null) {
                    partyManager.forceAddMember(newParty, player.getUniqueId().toString());
                    addedMembers++;
                }
            }

            log.info("Added " + addedMembers + " members to the recreated party");

            // Notify all party members
            int notifiedMembers = 0;
            for (String playerId : newParty.getMembers()) {
                Player player = Bukkit.getPlayer(UUID.fromString(playerId));
                if (player != null) {
                    player.sendMessage(Text.translate("&aYour party has been recreated!"));
                    notifiedMembers++;
                }
            }

            log.info("Notified " + notifiedMembers + " players about party recreation");
        } catch (Exception e) {
            log.severe("Error processing party recreation message: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
