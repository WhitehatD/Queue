package me.whitehatd.aquila.queue.party;

import gg.supervisor.core.annotation.Component;
import lombok.Data;
import lombok.Getter;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

@Data
@Component
public class PartyManager {
    // Map of party leader UUID to Party
    private final Map<String, Party> parties = new HashMap<>();
    // Map of challenged party leader UUID to DuelInvite
    private final Map<String, DuelInvite> duelInvites = new HashMap<>();

    /**
     * Returns the party a player is in (searching by membership).
     */
    public Party getParty(String playerUUID) {
        for (Party party : parties.values()) {
            if (party.getMembers().contains(playerUUID)) {
                return party;
            }
        }
        return null;
    }

    /**
     * Creates a party with the given leader.
     */
    public Party createParty(String leaderUUID) {
        Party party = new Party(leaderUUID);
        parties.put(leaderUUID, party);
        return party;
    }

    /**
     * Invites a target player to the leader's party. (Only the leader may invite.)
     */
    public boolean invite(String leaderUUID, String targetUUID) {
        // Ensure the invoker is the leader.
        Party party = parties.get(leaderUUID);
        if (party == null) {
            // If the leader is not in a party, create one.
            party = createParty(leaderUUID);
        } else if (!party.getLeader().equals(leaderUUID)) {
            return false;
        }
        // Do not invite if the target is already in a party.
        if (getParty(targetUUID) != null) {
            return false;
        }
        party.addInvite(targetUUID);
        parties.put(leaderUUID, party);
        return true;
    }

    /**
     * Accepts an invite from a party leader.
     */
    public boolean acceptInvite(String playerUUID, String leaderUUID) {
        Party party = parties.get(leaderUUID);
        if (party == null || !party.hasInvite(playerUUID)) {
            return false;
        }
        party.removeInvite(playerUUID);
        party.getMembers().add(playerUUID);
        return true;
    }

    /**
     * Removes a player from their party. If the leader leaves, disband the party.
     */
    public boolean leaveParty(String playerUUID) {
        Party party = getParty(playerUUID);
        if (party == null) return false;
        if (party.getLeader().equals(playerUUID)) {
            disbandParty(playerUUID);
        } else {
            party.getMembers().remove(playerUUID);
            parties.put(party.getLeader(), party);
        }

        return true;
    }

    /**
     * Disbands the party led by leaderUUID.
     */
    public boolean disbandParty(String leaderUUID) {
        return parties.remove(leaderUUID) != null;
    }

    /**
     * Stores a duel invitation from the challenger (leader) for the challenged (leader).
     */
    public void setDuelInvite(String challengedLeaderUUID, DuelInvite invite) {
        duelInvites.put(challengedLeaderUUID, invite);
    }

    /**
     * Retrieves a duel invitation for the challenged leader.
     */
    public DuelInvite getDuelInvite(String challengedLeaderUUID) {
        return duelInvites.get(challengedLeaderUUID);
    }

    /**
     * Clears a duel invitation.
     */
    public void removeDuelInvite(String challengedLeaderUUID) {
        duelInvites.remove(challengedLeaderUUID);
    }

    /**
     * Returns all current parties.
     */
    public Collection<Party> getAllParties() {
        return parties.values();
    }

    @Data
    public static class DuelInvite {
        private final String challengerLeaderUUID;
        private final String gamemodeId;
    }
}
