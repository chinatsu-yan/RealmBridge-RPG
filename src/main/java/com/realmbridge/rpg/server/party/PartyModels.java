package com.realmbridge.rpg.server.party;

import java.util.List;
import java.util.UUID;

/**
 * Immutable data transfer models for the 4-player Party & Recruitment Board system (docs/04 §1).
 */
public final class PartyModels {
    private PartyModels() {}

    public record PartyMemberSnapshot(
        UUID playerUuid,
        String playerName,
        int level,
        String branchId,
        String role,
        double hp,
        double maxHp,
        double shield,
        boolean downed,
        int downedRemainingTicks,
        boolean online,
        boolean leader
    ) {}

    public record PartySnapshot(
        UUID partyId,
        UUID leaderUuid,
        List<PartyMemberSnapshot> members,
        boolean recruiting,
        String targetDungeonId,
        String targetDifficulty,
        String note
    ) {
        public static final PartySnapshot EMPTY = new PartySnapshot(
            new UUID(0L, 0L),
            new UUID(0L, 0L),
            List.of(),
            false,
            "",
            "normal",
            ""
        );

        public boolean isPresent() {
            return !this.members.isEmpty();
        }
    }

    public record PendingInviteSnapshot(
        UUID partyId,
        String inviterName,
        String targetDungeonId,
        int remainingTicks
    ) {}

    public record RecruitmentEntry(
        UUID partyId,
        String leaderName,
        String targetDungeonId,
        String targetDifficulty,
        int memberCount,
        int maxMembers,
        List<String> rolesPresent,
        String note
    ) {}
}
