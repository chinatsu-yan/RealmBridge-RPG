package com.realmbridge.rpg.m2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.item.RpgEquipmentGenerator;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Unit tests verifying RPG equipment random generation: rarity affix bounds, unique-affix invariant,
 * socket counts, T1-T5 tier progression by item level, and Gear Score scaling.
 */
class RpgEquipmentGeneratorTest {
    private final RpgDataRegistry registry = M2TestDatapackLoader.loadRealDatapack();

    @Test
    void generatedGearRespectsRarityAffixBoundsSocketCountsAndUniqueAffixes() {
        RpgEquipmentModels.ItemTemplateData sword = registry.findItemTemplate("weapon_paladin_ashen_greatsword").orElseThrow();
        Random rng = new Random(42L);

        for (RpgRarity rarity : RpgRarity.values()) {
            for (int trial = 0; trial < 25; trial++) {
                RpgEquipmentData eq = RpgEquipmentGenerator.generateEquipmentData(sword, rarity, 20, registry, rng);
                assertEquals(rarity.id(), eq.rarity());
                assertEquals(20, eq.itemLevel());

                int affixCount = eq.affixes().size();
                assertTrue(affixCount >= rarity.minAffixes() && affixCount <= rarity.maxAffixes(),
                    "Affix count out of range for " + rarity + ": " + affixCount);

                // Unique affix IDs on a single item
                Set<String> seenIds = new HashSet<>();
                for (RpgEquipmentData.AffixInstance af : eq.affixes()) {
                    assertTrue(seenIds.add(af.affixId()), "Duplicate affix ID rolled: " + af.affixId());
                    assertTrue(af.tier() >= 1 && af.tier() <= 5);
                }

                // Socket count bounds per docs/02 §3.1
                assertTrue(eq.gemSockets().size() >= rarity.minSockets(),
                    "Socket count below minimum for " + rarity);
                assertTrue(eq.gemSockets().size() <= 3);
            }
        }
    }

    @Test
    void affixTierDistributionScalesFromT1AtLowIlvlToT5AtIlvl30() {
        RpgEquipmentModels.ItemTemplateData sword = registry.findItemTemplate("weapon_paladin_dawnbreaker_greatsword").orElseThrow();
        Random rng = new Random(2026L);

        double sumLowTier = 0.0;
        int countLow = 0;
        double sumHighTier = 0.0;
        int countHigh = 0;
        boolean sawT5 = false;

        for (int i = 0; i < 60; i++) {
            RpgEquipmentData low = RpgEquipmentGenerator.generateEquipmentData(sword, RpgRarity.LEGENDARY, 3, registry, rng);
            for (var af : low.affixes()) {
                assertTrue(af.tier() <= 2, "Low iLvl=3 item should not roll high tier T3+: got T" + af.tier());
                sumLowTier += af.tier();
                countLow++;
            }

            RpgEquipmentData high = RpgEquipmentGenerator.generateEquipmentData(sword, RpgRarity.LEGENDARY, 30, registry, rng);
            for (var af : high.affixes()) {
                assertTrue(af.tier() >= 4, "iLvl=30 item should roll T4-T5 affixes: got T" + af.tier());
                if (af.tier() == 5) {
                    sawT5 = true;
                }
                sumHighTier += af.tier();
                countHigh++;
            }
        }

        assertTrue(sawT5, "Expected T5 affixes to appear at iLvl 30");
        assertTrue((sumHighTier / countHigh) > (sumLowTier / countLow) + 2.5);
    }

    @Test
    void gearScoreIncreasesWithRarityAndEnhancement() {
        RpgEquipmentModels.ItemTemplateData chest = registry.findItemTemplate("armor_radiant_chestplate").orElseThrow();
        RpgEquipmentData common = RpgEquipmentGenerator.generateEquipmentData(chest, RpgRarity.COMMON, 16, registry, new Random(1L));
        RpgEquipmentData legendary = RpgEquipmentGenerator.generateEquipmentData(chest, RpgRarity.LEGENDARY, 16, registry, new Random(1L));

        int gsCommon = RpgEquipmentGenerator.computeGearScore(common, registry);
        int gsLegend = RpgEquipmentGenerator.computeGearScore(legendary, registry);
        int gsLegendPlus15 = RpgEquipmentGenerator.computeGearScore(legendary.withEnhanceLevel(15), registry);

        assertTrue(gsLegend > gsCommon);
        assertTrue(gsLegendPlus15 > gsLegend);
        assertFalse(common.setId().isBlank());
    }
}
