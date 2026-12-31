package com.realmbridge.rpg.common.math;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgStatKey;
import org.junit.jupiter.api.Test;

class RpgDamageFormulaTest {

    @Test
    void fourStageStatAggregationFollowsExactSpec() {
        // FinalStat = (Base + Flat) * (1 + PercentAdd) * SpecialMult
        // (100 + 50) * (1 + 0.25) * 1.20 = 150 * 1.25 * 1.20 = 225.0
        double result = RpgDamageFormula.aggregateStat(RpgStatKey.PHYS_ATK, 100.0, 50.0, 0.25, 1.20);
        assertEquals(225.0, result, 1.0e-6);
    }

    @Test
    void cdrHardCapIsEnforcedAt45Percent() {
        double aggregated = RpgDamageFormula.aggregateStat(RpgStatKey.CDR, 0.0, 0.70, 0.0, 1.0);
        assertEquals(0.45, aggregated, 1.0e-6);

        assertEquals(55, RpgDamageFormula.effectiveCooldownTicks(100, 0.45));
        assertEquals(55, RpgDamageFormula.effectiveCooldownTicks(100, 0.90));
        assertEquals(100, RpgDamageFormula.effectiveCooldownTicks(100, 0.0));
    }

    @Test
    void defenseCurveScalesWithLevelAndNeverReachesFullImmunity() {
        // Lv.1 -> K = 120; Def = 120 -> DefenseFactor = 0.50
        assertEquals(120.0, RpgDamageFormula.defenseConstant(1), 1.0e-6);
        assertEquals(0.50, RpgDamageFormula.defenseFactor(120.0, 0.0, 1), 1.0e-6);

        // Lv.30 -> K = 700; Def = 700, Pen = 200 -> EffectiveDef = 500 -> 700 / 1200
        assertEquals(700.0 / 1200.0, RpgDamageFormula.defenseFactor(700.0, 200.0, 30), 1.0e-6);

        // Over-penetration clamps effectiveDef to 0 (no negative defense amplification)
        assertEquals(1.0, RpgDamageFormula.defenseFactor(50.0, 200.0, 10), 1.0e-6);

        // Massive defense still allows damage (> 0)
        assertTrue(RpgDamageFormula.defenseFactor(100_000.0, 0.0, 30) > 0.0);
    }

    @Test
    void levelSuppressionStartsAtPlus5AndCapsAtMinus60Percent() {
        assertEquals(1.00, RpgDamageFormula.levelSuppressionFactor(10, 14), 1.0e-6); // +4 -> none
        assertEquals(0.90, RpgDamageFormula.levelSuppressionFactor(10, 15), 1.0e-6); // +5 -> -10%
        assertEquals(0.80, RpgDamageFormula.levelSuppressionFactor(10, 16), 1.0e-6); // +6 -> -20%
        assertEquals(0.40, RpgDamageFormula.levelSuppressionFactor(10, 20), 1.0e-6); // +10 -> -60%
        assertEquals(0.40, RpgDamageFormula.levelSuppressionFactor(1, 30), 1.0e-6);  // +29 -> capped -60%
    }

    @Test
    void fullDamagePipelineMatchesMultipliers() {
        // BaseAtk=200, SkillMult=1.5, TargetDef=300 (Lv.10 -> K=300 -> DefFactor=0.5),
        // ElemBonus=+20%, ElemRes=0%, Crit=true (1.5x), Stagger=true (1.35x), SameLv (1.0x)
        // Expected: 200 * 1.5 * 0.5 * 1.2 * 1.5 * 1.35 = 364.5
        RpgDamageFormula.DamageResult result = RpgDamageFormula.calculateDamage(new RpgDamageFormula.DamageInput(
            200.0, 1.5, 300.0, 0.0, 10, 10, 0.20, 0.0, true, 1.50, true, 0.0
        ));
        assertEquals(364.5, result.finalDamage(), 1.0e-6);
        assertEquals(0.50, result.defenseFactor(), 1.0e-6);
        assertEquals(1.20, result.elementFactor(), 1.0e-6);
        assertEquals(1.50, result.critFactor(), 1.0e-6);
        assertEquals(1.35, result.staggerFactor(), 1.0e-6);
        assertEquals(1.00, result.levelFactor(), 1.0e-6);
    }

    @Test
    void enhancementMultiplierScalesLinearlyToPlus60Percent() {
        assertEquals(1.00, RpgDamageFormula.enhancementMultiplier(0), 1.0e-6);
        assertEquals(1.20, RpgDamageFormula.enhancementMultiplier(5), 1.0e-6);
        assertEquals(1.40, RpgDamageFormula.enhancementMultiplier(10), 1.0e-6);
        assertEquals(1.60, RpgDamageFormula.enhancementMultiplier(15), 1.0e-6);
        assertEquals(1.60, RpgDamageFormula.enhancementMultiplier(99), 1.0e-6);
    }
}
