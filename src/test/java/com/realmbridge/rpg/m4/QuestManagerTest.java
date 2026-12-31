package com.realmbridge.rpg.m4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgWorldModels.QuestData;
import com.realmbridge.rpg.common.network.m4.NpcQuestMarker;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import com.realmbridge.rpg.server.world.QuestManager;
import com.realmbridge.rpg.server.world.QuestManager.QuestCompletionResult;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the full M4 6-objective Quest Engine:
 * kill_mob / KILL_ENTITY, collect_item / COLLECT_ITEM, talk_npc / TALK_NPC,
 * reach_region / REACH_ZONE, clear_dungeon / COMPLETE_DUNGEON, enhance_item / ACTION_TUTORIAL,
 * plus 16-chapter prerequisite progression, pinning cap, rewards, and NPC overhead marker priority.
 */
class QuestManagerTest {
    private static RpgDataRegistry registry;
    private static QuestManager questManager;

    @BeforeAll
    static void setup() throws IOException {
        registry = M4TestFixtures.loadRealM4Registry();
        questManager = new QuestManager();
    }

    @Test
    void verifiesAll37QuestsLoadedAndMainPrerequisiteProgression() {
        assertEquals(37, registry.npcQuests().size(), "Expected 16 main + 9 side + 12 daily = 37 quests");

        QuestData q1 = registry.npcQuests().get("quest_main_01");
        QuestData q2 = registry.npcQuests().get("quest_main_02");
        PlayerRpgProfile fresh = PlayerRpgProfile.DEFAULT;

        assertTrue(questManager.isQuestAvailable(fresh, q1, registry));
        assertFalse(questManager.isQuestAvailable(fresh, q2, registry), "Chapter 2 must require Chapter 1");

        // Overhead marker on Western Mentor should be AVAILABLE_MAIN (!)
        Map<String, NpcQuestMarker> initialMarkers = questManager.computeAllNpcMarkers(fresh, registry);
        assertEquals(NpcQuestMarker.AVAILABLE_MAIN, initialMarkers.get("npc_western_mentor"));

        // Accept Chapter 1, complete ACTION_TUTORIAL 'select_archetype', and turn in
        PlayerRpgProfile accepted = questManager.acceptQuestInProfile(fresh, q1, registry, "city_xinglan");
        assertTrue(questManager.isQuestActive(accepted, "quest_main_01"));
        assertEquals(NpcQuestMarker.IN_PROGRESS, questManager.computeAllNpcMarkers(accepted, registry).get("npc_western_mentor"));

        PlayerRpgProfile progressed = questManager.advanceObjectivesInProfile(
            accepted, registry, "ACTION_TUTORIAL", "select_archetype", 1, "any"
        );
        assertTrue(questManager.isQuestReadyToTurnIn(progressed, q1));
        assertEquals(NpcQuestMarker.TURN_IN_READY, questManager.computeAllNpcMarkers(progressed, registry).get("npc_western_mentor"));

        QuestCompletionResult completed = questManager.completeQuestInProfile(progressed, q1, registry);
        assertTrue(completed.completed());
        assertEquals("quest_main_02", completed.nextMainQuestId().orElse(""));
        assertTrue(completed.updatedProfile().basics().gold() > fresh.basics().gold());
        assertTrue(questManager.isQuestAvailable(completed.updatedProfile(), q2, registry),
            "Chapter 2 should now be unlocked after Chapter 1 completion");
    }

    @Test
    void coversAllSixObjectiveTypesIncludingSnakeCaseAliases() {
        // 1 & 2: REACH_ZONE (reach_region) + TALK_NPC (talk_npc) on quest_main_03
        QuestData q3 = registry.npcQuests().get("quest_main_03");
        PlayerRpgProfile p3 = withCompleted(PlayerRpgProfile.DEFAULT.withLevel(10), "quest_main_01", "quest_main_02");
        p3 = questManager.acceptQuestInProfile(p3, q3, registry, "city_xinglan");
        p3 = questManager.advanceObjectivesInProfile(p3, registry, "reach_region", "region_twilight_wilds", 1, "any");
        assertFalse(questManager.isQuestReadyToTurnIn(p3, q3));
        p3 = questManager.advanceObjectivesInProfile(p3, registry, "talk_npc", "npc_twilight_captain", 1, "any");
        assertTrue(questManager.isQuestReadyToTurnIn(p3, q3));

        // 3 & 4: KILL_ENTITY (kill_mob) + COLLECT_ITEM (collect_item) on quest_main_04
        QuestData q4 = registry.npcQuests().get("quest_main_04");
        PlayerRpgProfile p4 = withCompleted(p3, "quest_main_03");
        p4 = questManager.acceptQuestInProfile(p4, q4, registry, "region_twilight_wilds");
        p4 = questManager.advanceObjectivesInProfile(p4, registry, "kill_mob", "mob_goblin_scout", 10, "any");
        p4 = questManager.advanceObjectivesInProfile(p4, registry, "KILL_ENTITY", "mob_corrupted_wolf", 5, "any");
        assertFalse(questManager.isQuestReadyToTurnIn(p4, q4), "Still missing wolf fang collection");
        p4 = questManager.advanceObjectivesInProfile(p4, registry, "collect_item", "quest_corrupted_wolf_fang", 4, "any");
        assertTrue(questManager.isQuestReadyToTurnIn(p4, q4));

        // 5: ACTION_TUTORIAL / enhance_item on quest_main_05
        QuestData q5 = registry.npcQuests().get("quest_main_05");
        PlayerRpgProfile p5 = withCompleted(p4, "quest_main_04");
        p5 = questManager.acceptQuestInProfile(p5, q5, registry, "city_xinglan");
        p5 = questManager.advanceObjectivesInProfile(p5, registry, "enhance_item", "enhance_item", 1, "any");
        assertTrue(questManager.isQuestReadyToTurnIn(p5, q5));

        // 6: COMPLETE_DUNGEON (clear_dungeon) difficulty check on quest_main_16 (hard Taixu Sword Tomb)
        QuestData q16 = registry.npcQuests().get("quest_main_16");
        PlayerRpgProfile p16 = withCompleted(PlayerRpgProfile.DEFAULT.withLevel(30), "quest_main_15");
        p16 = questManager.acceptQuestInProfile(p16, q16, registry, "region_rift_wasteland");
        // Clearing on 'normal' must NOT satisfy 'hard' requirement
        PlayerRpgProfile afterNormal = questManager.advanceObjectivesInProfile(
            p16, registry, "clear_dungeon", "taixu_sword_tomb", 1, "normal"
        );
        assertFalse(questManager.isQuestReadyToTurnIn(afterNormal, q16));
        // Clearing on 'hard' completes it and awards Taixu Tokens
        PlayerRpgProfile afterHard = questManager.advanceObjectivesInProfile(
            afterNormal, registry, "COMPLETE_DUNGEON", "taixu_sword_tomb", 1, "hard"
        );
        assertTrue(questManager.isQuestReadyToTurnIn(afterHard, q16));
        QuestCompletionResult finalRes = questManager.completeQuestInProfile(afterHard, q16, registry);
        assertTrue(finalRes.completed());
        assertTrue(finalRes.updatedProfile().basics().taixuTokens() > 0, "Final quest should deposit Taixu Tokens");
    }

    @Test
    void enforcesMaxThreePinnedQuestsAndProtectsMainQuestFromAbandon() {
        PlayerRpgProfile p = PlayerRpgProfile.DEFAULT.withLevel(25);
        p = questManager.acceptQuestInProfile(p, registry.npcQuests().get("quest_main_01"), registry, "city_xinglan");
        p = questManager.acceptQuestInProfile(p, registry.npcQuests().get("quest_side_r1_01"), registry, "city_xinglan");
        p = questManager.acceptQuestInProfile(p, registry.npcQuests().get("quest_side_r1_02"), registry, "city_xinglan");
        p = questManager.acceptQuestInProfile(p, registry.npcQuests().get("quest_side_r2_01"), registry, "city_xinglan");

        // Auto-pin caps at 3
        assertEquals(3, p.questState().pinnedQuests().size());

        // Pinning a 4th quest rotates the oldest pinned entry out so size stays 3
        p = questManager.togglePinInProfile(p, "quest_side_r2_01");
        assertEquals(3, p.questState().pinnedQuests().size());
        assertTrue(p.questState().pinnedQuests().contains("quest_side_r2_01"));

        // Abandoning main quest is rejected; abandoning side quest succeeds
        PlayerRpgProfile afterMainAbandon = questManager.abandonQuestInProfile(p, "quest_main_01", registry);
        assertTrue(questManager.isQuestActive(afterMainAbandon, "quest_main_01"));

        PlayerRpgProfile afterSideAbandon = questManager.abandonQuestInProfile(p, "quest_side_r2_01", registry);
        assertFalse(questManager.isQuestActive(afterSideAbandon, "quest_side_r2_01"));
        assertFalse(afterSideAbandon.questState().pinnedQuests().contains("quest_side_r2_01"));
    }

    private static PlayerRpgProfile withCompleted(PlayerRpgProfile base, String... questIds) {
        var list = new java.util.ArrayList<>(base.questState().completedQuests());
        for (String id : questIds) {
            if (!list.contains(id)) {
                list.add(id);
            }
        }
        PlayerRpgProfile.QuestState qs = new PlayerRpgProfile.QuestState(
            base.questState().activeObjectives(),
            java.util.List.copyOf(list),
            base.questState().pinnedQuests(),
            base.questState().dailyBounties(),
            base.questState().unlockedWaystones()
        );
        return new PlayerRpgProfile(
            base.basics(), base.classProgress(), base.flaskProgress(), base.equipmentExtras(), qs
        );
    }
}
