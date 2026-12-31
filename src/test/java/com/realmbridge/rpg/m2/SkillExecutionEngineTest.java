package com.realmbridge.rpg.m2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.server.clazz.SkillExecutionEngine;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests verifying M2 data-driven SkillExecutionEngine slot resolution
 * across all 6 V1 branches and Lv.20 specialization skill overrides.
 */
class SkillExecutionEngineTest {
    private final RpgDataRegistry registry = M2TestDatapackLoader.loadRealDatapack();

    @Test
    void allSixV1BranchesResolveAllFiveActiveAndUltimateSlots() {
        List<String[]> v1Branches = List.of(
            new String[]{"warrior", "paladin"},
            new String[]{"mage", "elementalist"},
            new String[]{"ranger", "marksman"},
            new String[]{"sword_cultivator", "blade_duelist"},
            new String[]{"body_cultivator", "spear_martial"},
            new String[]{"daoist", "alchemy_spirit"}
        );

        for (String[] pair : v1Branches) {
            PlayerRpgProfile profile = PlayerRpgProfile.DEFAULT
                .withLevel(20)
                .withClassSelection(pair[0], pair[1], "");
            for (int slot = 0; slot < 5; slot++) {
                RpgSkillData skill = SkillExecutionEngine.resolveSkillForSlot(profile, registry, slot);
                assertNotNull(skill, "Missing skill for branch " + pair[1] + " slot " + slot);
            }
        }
    }

    @Test
    void specializationSkillOverridesModifyMultiplierCooldownAndStagger() {
        PlayerRpgProfile basePaladin = PlayerRpgProfile.DEFAULT
            .withLevel(20)
            .withClassSelection("warrior", "paladin", "");
        PlayerRpgProfile bulwarkPaladin = PlayerRpgProfile.DEFAULT
            .withLevel(20)
            .withClassSelection("warrior", "paladin", "paladin_bulwark");

        RpgSkillData aegisBash = registry.findSkill("paladin_x_aegis_bash").orElseThrow();
        var baseSpec = SkillExecutionEngine.resolveEffectiveSkill(aegisBash, basePaladin, registry);
        var overrideSpec = SkillExecutionEngine.resolveEffectiveSkill(aegisBash, bulwarkPaladin, registry);

        assertEquals(aegisBash.damageMultiplier(), baseSpec.effectiveDamageMult(), 0.0001);
        assertEquals(aegisBash.damageMultiplier() + 0.35, overrideSpec.effectiveDamageMult(), 0.0001);
        assertEquals(aegisBash.cooldownTicks() - 20, overrideSpec.effectiveCooldownTicks());
        assertEquals(aegisBash.staggerDamage() + 18.0, overrideSpec.effectiveStaggerDamage(), 0.0001);
        assertTrue(overrideSpec.effectiveStaggerDamage() > baseSpec.effectiveStaggerDamage());
    }
}
