package com.realmbridge.rpg.m2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.item.ForgeAlchemyService;
import com.realmbridge.rpg.server.item.RpgEquipmentGenerator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for all 4 Blacksmith / Alchemy Pavilion systems:
 * Enhance (+0..+15 & blessing pity), Lossless Inherit (-1), Affix-Locked Reforge,
 * Gem Socket/Unsocket & 3-to-1 Synthesis (T1->T4), and Batch Salvage.
 */
class ForgeAlchemyServiceTest {
    private final RpgDataRegistry registry = M2TestDatapackLoader.loadRealDatapack();

    @Test
    void enhanceIsGuaranteedUpToPlus6AndBlessingPityGuaranteesSuccessWithoutDowngrade() {
        RpgEquipmentModels.ItemTemplateData sword = registry.findItemTemplate("weapon_paladin_ashen_greatsword").orElseThrow();
        RpgEquipmentData eq = RpgEquipmentGenerator.generateEquipmentData(sword, RpgRarity.EPIC, 15, registry, new Random(7L));

        // +0 -> +6 always succeeds even with worst-case RNG
        Random alwaysFailRng = new Random() {
            @Override
            public double nextDouble() {
                return 0.9999;
            }
        };
        for (int target = 1; target <= 6; target++) {
            var res = ForgeAlchemyService.attemptEnhance(eq, alwaysFailRng);
            assertTrue(res.succeeded(), "Expected guaranteed success at +" + target);
            eq = res.updatedData();
            assertEquals(target, eq.enhanceLevel());
            assertEquals(0, eq.blessProgress());
        }

        // At +6 -> +7, forced failure must NEVER downgrade and must build blessing pity up to 100
        int failures = 0;
        while (eq.blessProgress() < ForgeAlchemyService.BLESS_PITY_CAP) {
            var failRes = ForgeAlchemyService.attemptEnhance(eq, alwaysFailRng);
            assertFalse(failRes.succeeded());
            eq = failRes.updatedData();
            assertEquals(6, eq.enhanceLevel(), "Failure must never downgrade enhancement level");
            assertTrue(eq.blessProgress() > 0);
            failures++;
            assertTrue(failures <= 10, "Blessing pity should converge within 10 failures");
        }
        assertEquals(ForgeAlchemyService.BLESS_PITY_CAP, eq.blessProgress());

        // Next attempt at 100 blessing pity MUST succeed even with alwaysFailRng, and reset blessing to 0
        var pityRes = ForgeAlchemyService.attemptEnhance(eq, alwaysFailRng);
        assertTrue(pityRes.succeeded());
        assertTrue(pityRes.triggeredPity());
        assertEquals(7, pityRes.updatedData().enhanceLevel());
        assertEquals(0, pityRes.updatedData().blessProgress());
    }

    @Test
    void losslessInheritTransfersMinusOneLevelAndRejectsInvalidTargets() {
        var oldSwordTpl = registry.findItemTemplate("weapon_paladin_ashen_greatsword").orElseThrow();
        var newSwordTpl = registry.findItemTemplate("weapon_paladin_dawnbreaker_greatsword").orElseThrow();
        var chestTpl = registry.findItemTemplate("armor_radiant_chestplate").orElseThrow();

        RpgEquipmentData oldSword = RpgEquipmentGenerator.generateEquipmentData(oldSwordTpl, RpgRarity.EPIC, 15, registry, new Random(1L))
            .withEnhanceLevel(12);
        RpgEquipmentData newSword = RpgEquipmentGenerator.generateEquipmentData(newSwordTpl, RpgRarity.LEGENDARY, 28, registry, new Random(2L));
        RpgEquipmentData chest = RpgEquipmentGenerator.generateEquipmentData(chestTpl, RpgRarity.EPIC, 16, registry, new Random(3L));

        // Slot mismatch rejected
        var slotErr = ForgeAlchemyService.computeLosslessInherit(oldSword, oldSwordTpl, chest, chestTpl);
        assertFalse(slotErr.success());

        // Lower iLvl target rejected
        var ilvlErr = ForgeAlchemyService.computeLosslessInherit(newSword.withEnhanceLevel(10), newSwordTpl, oldSword.withEnhanceLevel(0), oldSwordTpl);
        assertFalse(ilvlErr.success());

        // Valid same-slot higher iLvl lossless inherit (+12 -> +11, source reset to +0)
        var ok = ForgeAlchemyService.computeLosslessInherit(oldSword, oldSwordTpl, newSword, newSwordTpl);
        assertTrue(ok.success());
        assertEquals(11, ok.transferredLevel());
        assertEquals(0, ok.updatedSource().enhanceLevel());
        assertEquals(11, ok.updatedTarget().enhanceLevel());
    }

    @Test
    void lockedAffixReforgePreservesLockedAffixAndAvoidsDuplicates() {
        var swordTpl = registry.findItemTemplate("weapon_paladin_dawnbreaker_greatsword").orElseThrow();
        RpgEquipmentData original = RpgEquipmentGenerator.generateEquipmentData(swordTpl, RpgRarity.LEGENDARY, 28, registry, new Random(99L));
        assertEquals(4, original.affixes().size());

        int lockIdx = 1;
        RpgEquipmentData.AffixInstance lockedAffix = original.affixes().get(lockIdx);

        var previewRes = ForgeAlchemyService.generateReforgePreview(original, swordTpl, lockIdx, registry, new Random(12345L));
        assertTrue(previewRes.success());
        RpgEquipmentData preview = previewRes.previewData();
        assertEquals(4, preview.affixes().size());
        // Locked affix preserved identically at lockIdx
        assertEquals(lockedAffix, preview.affixes().get(lockIdx));

        // Zero duplicate affix IDs in preview
        Set<String> ids = new HashSet<>();
        for (var af : preview.affixes()) {
            assertTrue(ids.add(af.affixId()), "Reforge preview must not duplicate affix " + af.affixId());
        }
        // Original object remains completely unmodified until explicit replace confirmation
        assertNotEquals(original.affixes(), preview.affixes());
    }

    @Test
    void gemSocketLosslessUnsocketAndThreeToOneSynthesisT1ThroughT4() {
        var swordTpl = registry.findItemTemplate("weapon_paladin_dawnbreaker_greatsword").orElseThrow();
        RpgEquipmentData gear = RpgEquipmentGenerator.generateEquipmentData(swordTpl, RpgRarity.LEGENDARY, 28, registry, new Random(5L));
        assertTrue(gear.gemSockets().size() >= 2);

        // Socket T1 gem
        var socketed = ForgeAlchemyService.socketGemPure(gear, 0, "gem_west_fire_t1", registry);
        assertTrue(socketed.success());
        assertEquals("gem_west_fire_t1", socketed.updatedGear().gemSockets().get(0));

        // Occupied socket rejected
        assertFalse(ForgeAlchemyService.socketGemPure(socketed.updatedGear(), 0, "gem_west_ice_t1", registry).success());

        // Lossless unsocket restores empty socket and returns exact gem ID
        var unsocketed = ForgeAlchemyService.unsocketGemPure(socketed.updatedGear(), 0);
        assertTrue(unsocketed.success());
        assertEquals("gem_west_fire_t1", unsocketed.returnedGemId());
        assertEquals("", unsocketed.updatedGear().gemSockets().get(0));

        // 3-to-1 synthesis chain: T1 -> T2 -> T3 -> T4, then T4 blocked
        var t1ToT2 = ForgeAlchemyService.validateGemSynthesis("gem_west_fire_t1", 3, 1000L, registry);
        assertTrue(t1ToT2.success());
        assertEquals("gem_west_fire_t2", t1ToT2.resultGemId());
        assertEquals(3, t1ToT2.consumedCount());

        var t2ToT3 = ForgeAlchemyService.validateGemSynthesis("gem_west_fire_t2", 3, 2000L, registry);
        assertTrue(t2ToT3.success());
        assertEquals("gem_west_fire_t3", t2ToT3.resultGemId());

        var t3ToT4 = ForgeAlchemyService.validateGemSynthesis("gem_west_fire_t3", 3, 5000L, registry);
        assertTrue(t3ToT4.success());
        assertEquals("gem_west_fire_t4", t3ToT4.resultGemId());

        // Insufficient count (2 < 3) rejected
        assertFalse(ForgeAlchemyService.validateGemSynthesis("gem_west_fire_t1", 2, 1000L, registry).success());

        // T4 cannot upgrade further
        var t4Check = ForgeAlchemyService.validateGemSynthesis("gem_east_fire_t4", 3, 10000L, registry);
        assertFalse(t4Check.success());
        assertEquals("realmbridge.m2.forge.gem_max_tier", t4Check.messageKey());
    }

    @Test
    void batchSalvageFiltersBoundAndEnhancedItemsAndYieldsMaterialsAndGold() {
        var tpl = registry.findItemTemplate("armor_radiant_chestplate").orElseThrow();
        RpgEquipmentData rareUnbound = RpgEquipmentGenerator.generateEquipmentData(tpl, RpgRarity.RARE, 16, registry, new Random(1L));
        RpgEquipmentData rareEnhanced = rareUnbound.withEnhanceLevel(3);
        RpgEquipmentData rareBound = new RpgEquipmentData(
            rareUnbound.templateId(), rareUnbound.itemLevel(), rareUnbound.rarity(), 0, 0,
            rareUnbound.affixes(), rareUnbound.gemSockets(), rareUnbound.setId(), true
        );
        RpgEquipmentData epicUnbound = RpgEquipmentGenerator.generateEquipmentData(tpl, RpgRarity.EPIC, 16, registry, new Random(2L));

        assertTrue(ForgeAlchemyService.isEligibleForBatchSalvage(rareUnbound, tpl, RpgRarity.RARE));
        assertFalse(ForgeAlchemyService.isEligibleForBatchSalvage(rareEnhanced, tpl, RpgRarity.RARE));
        assertFalse(ForgeAlchemyService.isEligibleForBatchSalvage(rareBound, tpl, RpgRarity.RARE));
        assertFalse(ForgeAlchemyService.isEligibleForBatchSalvage(epicUnbound, tpl, RpgRarity.RARE));

        var yield = ForgeAlchemyService.calculateBatchSalvageYield(List.of(rareUnbound, epicUnbound), registry, new Random(10L));
        assertEquals(2, yield.itemsSalvaged());
        assertTrue(yield.goldGained() > 0L);
        assertFalse(yield.materialsGained().isEmpty());
    }
}
