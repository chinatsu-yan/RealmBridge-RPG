package com.realmbridge.rpg.common.math;

import com.realmbridge.rpg.common.data.RpgStatKey;

/**
 * Immutable stat modifier participating in the 4-stage RPG aggregation pipeline:
 * FinalStat = (Base + FlatBonus) * (1 + PercentAdd) * prod(SpecialMult)
 */
public record StatModifier(
    String sourceId,
    RpgStatKey statKey,
    Operation operation,
    double value
) {
    public enum Operation {
        BASE,
        FLAT,
        PERCENT_ADD,
        SPECIAL_MULT
    }

    public static StatModifier base(String sourceId, RpgStatKey statKey, double value) {
        return new StatModifier(sourceId, statKey, Operation.BASE, value);
    }

    public static StatModifier flat(String sourceId, RpgStatKey statKey, double value) {
        return new StatModifier(sourceId, statKey, Operation.FLAT, value);
    }

    public static StatModifier percentAdd(String sourceId, RpgStatKey statKey, double ratio) {
        return new StatModifier(sourceId, statKey, Operation.PERCENT_ADD, ratio);
    }

    public static StatModifier specialMult(String sourceId, RpgStatKey statKey, double multiplier) {
        return new StatModifier(sourceId, statKey, Operation.SPECIAL_MULT, multiplier);
    }
}
