package com.realmbridge.rpg.server.dungeon;

import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgWorldModels;

/**
 * Pure S / A / B / C dungeon clear grading evaluator aligned with docs/04 §3.3
 * and datapack {@code dungeons/*.json} {@code grading_thresholds}.
 */
public final class DungeonGrading {
    public record Threshold(String grade, int maxTicks, int maxDeaths, int minStaggers, double bonusGoldMult) {}

    public record GradeResult(
        String grade,
        double bonusGoldMult,
        int clearTicks,
        int totalDeaths,
        int bossStaggers
    ) {}

    private DungeonGrading() {}

    public static GradeResult evaluate(
        RpgWorldModels.DungeonData dungeonData,
        int clearTicks,
        int totalDeaths,
        int bossStaggers
    ) {
        int safeTicks = Math.max(0, clearTicks);
        int safeDeaths = Math.max(0, totalDeaths);
        int safeStaggers = Math.max(0, bossStaggers);

        Threshold s = readThreshold(dungeonData, "S", 12_000, 0, 2, 1.35);
        if (matches(s, safeTicks, safeDeaths, safeStaggers)) {
            return new GradeResult("S", s.bonusGoldMult(), safeTicks, safeDeaths, safeStaggers);
        }

        Threshold a = readThreshold(dungeonData, "A", 16_800, 1, 1, 1.20);
        if (matches(a, safeTicks, safeDeaths, safeStaggers)) {
            return new GradeResult("A", a.bonusGoldMult(), safeTicks, safeDeaths, safeStaggers);
        }

        Threshold b = readThreshold(dungeonData, "B", 24_000, 3, 0, 1.10);
        if (matches(b, safeTicks, safeDeaths, safeStaggers)) {
            return new GradeResult("B", b.bonusGoldMult(), safeTicks, safeDeaths, safeStaggers);
        }

        Threshold c = readThreshold(dungeonData, "C", 36_000, 5, 0, 1.00);
        return new GradeResult("C", c.bonusGoldMult(), safeTicks, safeDeaths, safeStaggers);
    }

    private static boolean matches(Threshold t, int clearTicks, int totalDeaths, int bossStaggers) {
        return clearTicks <= t.maxTicks()
            && totalDeaths <= t.maxDeaths()
            && bossStaggers >= t.minStaggers();
    }

    private static Threshold readThreshold(
        RpgWorldModels.DungeonData data,
        String grade,
        int defaultMaxTicks,
        int defaultMaxDeaths,
        int defaultMinStaggers,
        double defaultGoldMult
    ) {
        if (data != null && data.rawJson() != null
            && data.rawJson().has("grading_thresholds")
            && data.rawJson().get("grading_thresholds").isJsonObject()) {
            JsonObject gt = data.rawJson().getAsJsonObject("grading_thresholds");
            if (gt.has(grade) && gt.get(grade).isJsonObject()) {
                JsonObject obj = gt.getAsJsonObject(grade);
                return new Threshold(
                    grade,
                    obj.has("max_ticks") ? obj.get("max_ticks").getAsInt() : defaultMaxTicks,
                    obj.has("max_deaths") ? obj.get("max_deaths").getAsInt() : defaultMaxDeaths,
                    obj.has("min_staggers") ? obj.get("min_staggers").getAsInt() : defaultMinStaggers,
                    obj.has("bonus_gold_mult") ? obj.get("bonus_gold_mult").getAsDouble() : defaultGoldMult
                );
            }
        }
        return new Threshold(grade, defaultMaxTicks, defaultMaxDeaths, defaultMinStaggers, defaultGoldMult);
    }
}
