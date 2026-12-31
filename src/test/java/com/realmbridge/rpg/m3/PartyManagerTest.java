package com.realmbridge.rpg.m3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.server.party.PartyManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for 1-4 player PartyManager state machine, World-Tick invite expiry,
 * leader transfer, kick, recruitment board lifecycle, friendly-fire check, and XP curve.
 */
class PartyManagerTest {

    @Test
    void partyLifecycleEnforcesMax4PlayersAndTransfersLeaderOnLeave() {
        PartyManager pm = new PartyManager();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID p4 = UUID.randomUUID();
        UUID p5 = UUID.randomUUID();

        assertTrue(pm.createParty(p1, "Alice").success());
        assertFalse(pm.createParty(p1, "Alice").success(), "Cannot create duplicate party");

        UUID partyId = pm.getPartyOf(p1).orElseThrow().partyId;

        // Invite and join p2, p3, p4
        assertTrue(pm.invitePlayer(p1, "Alice", p2, 100L).success());
        assertTrue(pm.acceptInvite(p2, "Bob", partyId, 150L).success());
        assertTrue(pm.areSameParty(p1, p2));

        assertTrue(pm.invitePlayer(p1, "Alice", p3, 200L).success());
        assertTrue(pm.acceptInvite(p3, "Carol", partyId, 220L).success());

        assertTrue(pm.invitePlayer(p1, "Alice", p4, 240L).success());
        assertTrue(pm.acceptInvite(p4, "Dave", partyId, 260L).success());

        assertEquals(4, pm.getPartyOf(p1).orElseThrow().size());
        // 5th player rejected (max 4)
        assertFalse(pm.invitePlayer(p1, "Alice", p5, 300L).success());

        // Non-leader cannot kick or transfer
        assertFalse(pm.kickMember(p2, p3).success());
        assertFalse(pm.transferLeader(p2, p3).success());

        // Leader leaves -> leadership auto-transfers to Bob
        assertTrue(pm.leaveParty(p1).success());
        assertFalse(pm.areSameParty(p1, p2));
        assertEquals(p2, pm.getPartyOf(p2).orElseThrow().leaderUuid);
        assertEquals(3, pm.getPartyOf(p2).orElseThrow().size());

        // Bob transfers leadership to Carol and kicks Dave
        assertTrue(pm.kickMember(p2, p4).success());
        assertEquals(2, pm.getPartyOf(p2).orElseThrow().size());
        assertTrue(pm.transferLeader(p2, p3).success());
        assertEquals(p3, pm.getPartyOf(p3).orElseThrow().leaderUuid);

        // Everyone leaves -> party cleanly disbanded
        assertTrue(pm.leaveParty(p2).success());
        assertTrue(pm.leaveParty(p3).success());
        assertTrue(pm.getPartyById(partyId).isEmpty());
    }

    @Test
    void invitesExpireStrictlyByWorldTickAndRecruitmentAutoDelistsWhenFull() {
        PartyManager pm = new PartyManager();
        UUID leader = UUID.randomUUID();
        UUID invited = UUID.randomUUID();

        assertTrue(pm.invitePlayer(leader, "Leader", invited, 1000L).success());
        UUID partyId = pm.getPartyOf(leader).orElseThrow().partyId;

        // Expired after 1200 ticks (at tick 2201)
        assertFalse(pm.acceptInvite(invited, "LatePlayer", partyId, 1000L + PartyManager.INVITE_EXPIRY_TICKS + 1).success());

        // Recruitment board publish & join
        assertTrue(pm.publishRecruitment(leader, "Leader", "taixu_sword_tomb", "hard", "Need healer").success());
        assertEquals(1, pm.getRecruitmentBoard(null).size());

        UUID m2 = UUID.randomUUID();
        UUID m3 = UUID.randomUUID();
        UUID m4 = UUID.randomUUID();
        assertTrue(pm.joinRecruitingParty(m2, "P2", partyId).success());
        assertTrue(pm.joinRecruitingParty(m3, "P3", partyId).success());
        assertTrue(pm.joinRecruitingParty(m4, "P4", partyId).success());

        // Full party automatically delists from recruitment board
        assertEquals(0, pm.getRecruitmentBoard(null).size());
    }

    @Test
    void partyXpBonusMultiplierMatchesSpec() {
        assertEquals(1.00, PartyManager.partyXpBonusMultiplier(1), 1e-6);
        assertEquals(1.05, PartyManager.partyXpBonusMultiplier(2), 1e-6);
        assertEquals(1.10, PartyManager.partyXpBonusMultiplier(3), 1e-6);
        assertEquals(1.15, PartyManager.partyXpBonusMultiplier(4), 1e-6);
    }
}
