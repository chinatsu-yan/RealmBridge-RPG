package com.realmbridge.rpg.m2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.math.StatModifier;
import com.realmbridge.rpg.server.clazz.ClassProgressionService;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests verifying Lv.1-30 XP curve, 3-tier class advancement rules, V1.1 branch lock,
 * Western/Eastern flask style sync, specialization talents, and respec costs.
 */
class ClassProgressionServiceTest {
    private final RpgDataRegistry registry = M2TestDatapackLoader.loadRealDatapack();
    private final ClassProgressionService service = ClassProgressionService.getInstance();

    @Test
    void archetypeSelectionSyncsWesternAndEasternFlaskStyleAndLocksArchetype() {
        var easternRes = service.selectArchetype(PlayerRpgProfile.DEFAULT, registry, "daoist");
        assertTrue(easternRes.success());
        assertEquals("daoist", easternRes.updatedProfile().classProgress().archetypeId());
        assertEquals("eastern", easternRes.updatedProfile().flaskProgress().style());

        // Switching archetype once locked must fail
        var switchAttempt = service.selectArchetype(easternRes.updatedProfile(), registry, "warrior");
        assertFalse(switchAttempt.success());

        var westernRes = service.selectArchetype(PlayerRpgProfile.DEFAULT, registry, "warrior");
        assertTrue(westernRes.success());
        assertEquals("western", westernRes.updatedProfile().flaskProgress().style());
    }

    @Test
    void branchAndSpecializationEnforceLevelParentAndV1Flags() {
        PlayerRpgProfile p = service.selectArchetype(PlayerRpgProfile.DEFAULT, registry, "warrior").updatedProfile();

        // Lv.9 cannot advance to Lv.10 branch
        assertFalse(service.selectBranch(p.withLevel(9), registry, "paladin").success());

        // Lv.10 cannot pick V1.1 locked branch (berserker)
        var v11Res = service.selectBranch(p.withLevel(10), registry, "berserker");
        assertFalse(v11Res.success());
        assertEquals("realmbridge.gui.v1_1_locked", v11Res.messageKey());

        // Lv.10 cannot pick branch belonging to another archetype
        assertFalse(service.selectBranch(p.withLevel(10), registry, "elementalist").success());

        // Lv.10 valid V1 branch paladin succeeds
        var branchRes = service.selectBranch(p.withLevel(10), registry, "paladin");
        assertTrue(branchRes.success());
        assertEquals("paladin", branchRes.updatedProfile().classProgress().branchId());

        // Lv.19 cannot unlock Lv.20 specialization
        assertFalse(service.selectSpecialization(branchRes.updatedProfile().withLevel(19), registry, "paladin_bulwark").success());

        // Lv.20 valid specialization succeeds
        var specRes = service.selectSpecialization(branchRes.updatedProfile().withLevel(20), registry, "paladin_bulwark");
        assertTrue(specRes.success());
        assertEquals("paladin_bulwark", specRes.updatedProfile().classProgress().specializationId());
    }

    @Test
    void xpCurveLevelsFrom1To30RefillsFlasksAndAwardsTalentPoints() {
        PlayerRpgProfile start = PlayerRpgProfile.DEFAULT.withFlaskCharges(0);
        long totalXpTo30 = 0L;
        for (int lv = 1; lv < 30; lv++) {
            long req = ClassProgressionService.xpRequiredForNextLevel(lv);
            assertTrue(req > 0L);
            totalXpTo30 += req;
        }
        assertEquals(0L, ClassProgressionService.xpRequiredForNextLevel(30));

        var grant = service.grantXp(start, totalXpTo30 + 9999L);
        assertEquals(30, grant.updatedProfile().level());
        assertEquals(29, grant.levelsGained());
        assertEquals(0L, grant.updatedProfile().basics().xp());
        assertEquals(3, grant.talentPointsGained());
        assertEquals(3, grant.updatedProfile().classProgress().availableTalentPoints());
        // Flask auto-refilled on level-up
        assertEquals(grant.updatedProfile().flaskProgress().maxCharges(), grant.updatedProfile().flaskProgress().charges());
    }

    @Test
    void talentUnlockProducesModifiersAndRespecRefundsPoints() {
        PlayerRpgProfile p = service.grantXp(PlayerRpgProfile.DEFAULT, 500_000L).updatedProfile();
        // Give gold for respec tests
        PlayerRpgProfile.Basics rich = new PlayerRpgProfile.Basics(p.level(), 0L, 2000L, 0, 0, 0, 0L);
        p = new PlayerRpgProfile(rich, p.classProgress(), p.flaskProgress(), p.equipmentExtras(), p.questState());

        p = service.selectArchetype(p, registry, "warrior").updatedProfile();
        p = service.selectBranch(p, registry, "paladin").updatedProfile();
        p = service.selectSpecialization(p, registry, "paladin_bulwark").updatedProfile();

        assertEquals(3, p.classProgress().availableTalentPoints());

        var t1 = service.unlockTalent(p, registry, "paladin_bulwark_t1");
        assertTrue(t1.success());
        assertEquals(2, t1.updatedProfile().classProgress().availableTalentPoints());

        // Duplicate unlock rejected
        assertFalse(service.unlockTalent(t1.updatedProfile(), registry, "paladin_bulwark_t1").success());

        List<StatModifier> mods = ClassProgressionService.computeTalentStatModifiers(t1.updatedProfile(), registry);
        assertFalse(mods.isEmpty(), "Unlocked talent should produce non-empty StatModifiers");

        // Zero-cost talents respec restores all 3 talent points without spending gold
        var respecTalents = service.respec(t1.updatedProfile(), registry, ClassProgressionService.RespecMode.TALENTS_ONLY);
        assertTrue(respecTalents.success());
        assertEquals(2000L, respecTalents.updatedProfile().basics().gold());
        assertEquals(3, respecTalents.updatedProfile().classProgress().availableTalentPoints());
        assertTrue(respecTalents.updatedProfile().classProgress().unlockedTalents().isEmpty());

        // Low-gold specialization respec clears specialization and deducts 100G
        var respecSpec = service.respec(respecTalents.updatedProfile(), registry, ClassProgressionService.RespecMode.SPECIALIZATION);
        assertTrue(respecSpec.success());
        assertEquals(1900L, respecSpec.updatedProfile().basics().gold());
        assertEquals("", respecSpec.updatedProfile().classProgress().specializationId());
        assertEquals("paladin", respecSpec.updatedProfile().classProgress().branchId());
    }
}
