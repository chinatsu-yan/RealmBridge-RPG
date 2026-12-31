package com.realmbridge.rpg.common.math;

import com.realmbridge.rpg.common.data.RpgStatKey;

/**
 * Pure deterministic RPG stat aggregation and combat damage formulas.
 * Strictly implements docs/02 §1.3 and docs/03 §1.1.
 */
public final class RpgDamageFormula {
    public static final double STAGGER_VULNERABILITY_MULT = 1.35;
    public static final double MAX_CDR = 0.45;
    public static final double ENHANCE_STEP_PCT = 0.04;
    public static final int MAX_ENHANCE_LEVEL = 15;
    public static final int LEVEL_SUPPRESSION_START_DIFF = 5;
    public static final double LEVEL_SUPPRESSION_PER_LEVEL = 0.10;
    public static final double LEVEL_SUPPRESSION_MIN_FACTOR = 0.40;

    private RpgDamageFormula() {}

    /**
     * 4-stage stat formula:
     * FinalStat = (Base + FlatBonus) * (1 + PercentAdd) * specialMultiplierProduct
     */
    public static double aggregateStat(
        RpgStatKey key,
        double base,
        double flatBonus,
        double percentAdd,
        double specialMultiplierProduct
    ) {
        double raw = (base + flatBonus) * (1.0 + percentAdd) * specialMultiplierProduct;
        return key.clamp(raw);
    }

    /**
     * Defense constant K(Lv) = 100 + 20 * Lv.
     */
    public static double defenseConstant(int defenderLevel) {
        int clampedLevel = Math.max(1, defenderLevel);
        return 100.0 + 20.0 * clampedLevel;
    }

    /**
     * Non-linear armor/magic defense mitigation curve:
     * DefenseFactor = K(Lv) / (K(Lv) + max(0, targetDef - penetration))
     */
    public static double defenseFactor(double targetDefense, double penetration, int defenderLevel) {
        double k = defenseConstant(defenderLevel);
        double effectiveDef = Math.max(0.0, targetDefense - Math.max(0.0, penetration));
        return k / (k + effectiveDef);
    }

    /**
     * Element factor combining attacker elemental bonus and defender elemental resistance.
     * Resistance is clamped to [-0.50, 0.75] to prevent full immunity.
     */
    public static double elementFactor(double attackerElementBonus, double defenderElementResistance) {
        double atkMult = Math.max(0.10, 1.0 + attackerElementBonus);
        double clampedRes = Math.max(-0.50, Math.min(0.75, defenderElementResistance));
        double resMult = 1.0 - clampedRes;
        return Math.max(0.10, atkMult * resMult);
    }

    /**
     * Level suppression factor (docs/03 §1.1):
     * When defender is >= 5 levels above attacker, damage is reduced by 10% per level
     * starting at +5 (-10% at +5, -20% at +6, ..., capped at -60% -> 0.40x at +10+).
     */
    public static double levelSuppressionFactor(int attackerLevel, int defenderLevel) {
        int diff = defenderLevel - attackerLevel;
        if (diff < LEVEL_SUPPRESSION_START_DIFF) {
            return 1.0;
        }
        int steps = diff - LEVEL_SUPPRESSION_START_DIFF + 1;
        return Math.max(LEVEL_SUPPRESSION_MIN_FACTOR, 1.0 - steps * LEVEL_SUPPRESSION_PER_LEVEL);
    }

    /**
     * Enhancement multiplier for primary item stats: +4% per level (+60% at +15).
     */
    public static double enhancementMultiplier(int enhanceLevel) {
        int clamped = Math.max(0, Math.min(MAX_ENHANCE_LEVEL, enhanceLevel));
        return 1.0 + clamped * ENHANCE_STEP_PCT;
    }

    /**
     * Applies CDR (hard-capped at 45%) to a base cooldown in World Ticks.
     */
    public static int effectiveCooldownTicks(int baseCooldownTicks, double cdr) {
        if (baseCooldownTicks <= 0) {
            return 0;
        }
        double clampedCdr = Math.max(0.0, Math.min(MAX_CDR, cdr));
        return Math.max(1, (int) Math.round(baseCooldownTicks * (1.0 - clampedCdr)));
    }

    /**
     * Scales an action interval in World Ticks by Haste (attack/cast speed).
     */
    public static int effectiveActionTicks(int baseTicks, double haste) {
        if (baseTicks <= 0) {
            return 0;
        }
        double speedFactor = Math.max(0.50, 1.0 + haste);
        return Math.max(1, (int) Math.round(baseTicks / speedFactor));
    }

    public record DamageInput(
        double baseAttack,
        double skillMultiplier,
        double targetDefense,
        double penetration,
        int attackerLevel,
        int defenderLevel,
        double attackerElementBonus,
        double defenderElementResistance,
        boolean criticalHit,
        double critDamageMultiplier,
        boolean targetStaggered,
        double targetDamageReduction
    ) {}

    public record DamageResult(
        double finalDamage,
        double defenseFactor,
        double elementFactor,
        double critFactor,
        double staggerFactor,
        double levelFactor,
        boolean criticalHit
    ) {}

    /**
     * Standard RPG Damage Pipeline (docs/02 §1.3):
     * Damage = BaseAtk * SkillMult * DefenseFactor * ElementFactor * CritFactor * StaggerBonus * LevelFactor * (1 - DmgReduction)
     */
    public static DamageResult calculateDamage(DamageInput input) {
        double atk = Math.max(0.0, input.baseAttack());
        double mult = Math.max(0.0, input.skillMultiplier());
        double defFactor = defenseFactor(input.targetDefense(), input.penetration(), input.defenderLevel());
        double elemFactor = elementFactor(input.attackerElementBonus(), input.defenderElementResistance());
        double critFactor = input.criticalHit() ? Math.max(1.0, input.critDamageMultiplier()) : 1.0;
        double staggerFactor = input.targetStaggered() ? STAGGER_VULNERABILITY_MULT : 1.0;
        double levelFactor = levelSuppressionFactor(input.attackerLevel(), input.defenderLevel());
        double dmgRed = Math.max(0.0, Math.min(0.75, input.targetDamageReduction()));

        double raw = atk * mult * defFactor * elemFactor * critFactor * staggerFactor * levelFactor * (1.0 - dmgRed);
        double finalDmg = Math.max(raw > 0.0 ? 1.0 : 0.0, raw);

        return new DamageResult(finalDmg, defFactor, elemFactor, critFactor, staggerFactor, levelFactor, input.criticalHit());
    }
}
