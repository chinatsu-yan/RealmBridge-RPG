package com.realmbridge.rpg.server.mob;

import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgWorldModels;

/**
 * Pure deterministic scaling and leash math for wild mobs, dungeon mobs, and bosses.
 * Strictly aligned with docs/03 §1.1 & §1.2 and datapack {@code party_scaling} / {@code difficulties}.
 */
public final class MobScalingRules {
    public static final double HARD_HP_MULT = 1.50;
    public static final double HARD_ATK_MULT = 1.35;
    public static final double DEFAULT_LEASH_RADIUS = 28.0;

    public record PartyScale(double hpMult, double atkMult, double toughnessMult) {
        public static final PartyScale SOLO = new PartyScale(1.00, 1.00, 1.00);
    }

    private MobScalingRules() {}

    /**
     * Canonical 1-4 player scaling curve (docs/03 §1.2):
     * 1p -> 1.00x HP / 1.00x ATK / 1.00x Toughness
     * 2p -> 1.65x HP / 1.05x ATK / 1.35x Toughness
     * 3p -> 2.30x HP / 1.10x ATK / 1.70x Toughness
     * 4p -> 2.90x HP / 1.15x ATK / 2.00x Toughness
     * 5+ -> smooth linear extension for open-world bosses.
     */
    public static PartyScale partyScaleForCount(int participantCount) {
        int n = Math.max(1, participantCount);
        return switch (n) {
            case 1 -> new PartyScale(1.00, 1.00, 1.00);
            case 2 -> new PartyScale(1.65, 1.05, 1.35);
            case 3 -> new PartyScale(2.30, 1.10, 1.70);
            case 4 -> new PartyScale(2.90, 1.15, 2.00);
            default -> new PartyScale(
                2.90 + (n - 4) * 0.60,
                Math.min(1.30, 1.15 + (n - 4) * 0.03),
                2.00 + (n - 4) * 0.30
            );
        };
    }

    /**
     * Reads {@code party_scaling} from BossData / DungeonData raw JSON if present,
     * falling back to {@link #partyScaleForCount(int)}.
     */
    public static PartyScale resolvePartyScale(JsonObject rawJson, int participantCount) {
        int n = Math.max(1, participantCount);
        if (rawJson != null && rawJson.has("party_scaling") && rawJson.get("party_scaling").isJsonObject()) {
            JsonObject ps = rawJson.getAsJsonObject("party_scaling");
            String key = String.valueOf(Math.min(n, 4));
            if (n <= 4 && ps.has(key) && ps.get(key).isJsonObject()) {
                JsonObject entry = ps.getAsJsonObject(key);
                double hp = entry.has("hp_mult") ? entry.get("hp_mult").getAsDouble() : 1.0;
                double atk = entry.has("atk_mult") ? entry.get("atk_mult").getAsDouble() : 1.0;
                double tough = entry.has("toughness_mult") ? entry.get("toughness_mult").getAsDouble() : 1.0;
                return new PartyScale(hp, atk, tough);
            }
        }
        return partyScaleForCount(n);
    }

    /**
     * Combines party scaling with dungeon difficulty ("normal" vs "hard").
     * Guarantees 1-player Hard retains the 1.0x solo party baseline on top of Hard's 1.5x/1.35x.
     */
    public static PartyScale combinedDungeonScale(int partySize, String difficulty) {
        PartyScale party = partyScaleForCount(partySize);
        if ("hard".equalsIgnoreCase(difficulty)) {
            return new PartyScale(
                party.hpMult() * HARD_HP_MULT,
                party.atkMult() * HARD_ATK_MULT,
                party.toughnessMult() * 1.25
            );
        }
        return party;
    }

    /**
     * Smoothly rescales remaining HP when additional players join a dynamic World Boss mid-fight
     * (e.g. Boss 2 Mingyan), preserving exact HP percentage without full-healing or penalizing players.
     */
    public static double[] rescaleRemainingHp(
        double currentHp,
        double baseMaxHp,
        PartyScale oldScale,
        PartyScale newScale
    ) {
        double oldMax = Math.max(1.0, baseMaxHp * oldScale.hpMult());
        double newMax = Math.max(1.0, baseMaxHp * newScale.hpMult());
        double ratio = Math.max(0.0, Math.min(1.0, currentHp / oldMax));
        double newCurrent = Math.max(currentHp > 0.0 ? 1.0 : 0.0, ratio * newMax);
        return new double[]{newCurrent, newMax};
    }

    /**
     * Scales a base mob stat from {@link RpgWorldModels.MobData} to a target level using {@code level_scaling}.
     */
    public static double scaleMobStat(double baseValue, double perLevel, int baseLevel, int targetLevel) {
        int delta = targetLevel - baseLevel;
        return Math.max(1.0, baseValue + delta * perLevel);
    }

    public static double readLevelScaling(RpgWorldModels.MobData data, String field, double fallback) {
        if (data != null && data.rawJson() != null
            && data.rawJson().has("level_scaling")
            && data.rawJson().get("level_scaling").isJsonObject()) {
            JsonObject ls = data.rawJson().getAsJsonObject("level_scaling");
            if (ls.has(field) && ls.get(field).isJsonPrimitive()) {
                return ls.get(field).getAsDouble();
            }
        }
        return fallback;
    }

    /**
     * Checks horizontal XZ distance from home spawn against leash radius.
     */
    public static boolean shouldLeash(double homeX, double homeZ, double curX, double curZ, double leashRadius) {
        if (leashRadius <= 0.0) {
            return false;
        }
        double dx = curX - homeX;
        double dz = curZ - homeZ;
        return (dx * dx + dz * dz) > (leashRadius * leashRadius);
    }

    public static boolean isWithinHomeReturn(double homeX, double homeZ, double curX, double curZ) {
        double dx = curX - homeX;
        double dz = curZ - homeZ;
        return (dx * dx + dz * dz) <= 6.25; // within 2.5 blocks
    }
}
