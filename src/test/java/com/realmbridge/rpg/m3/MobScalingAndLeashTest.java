package com.realmbridge.rpg.m3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.common.entity.mob.BossWeakpointPart;
import com.realmbridge.rpg.server.mob.MobScalingRules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for party/difficulty scaling curves, dynamic World Boss HP rescaling,
 * mob level scaling, leash return bounds, and Boss 2 multipart weakpoint specs.
 */
class MobScalingAndLeashTest {
    private static final Gson GSON = new Gson();

    @Test
    void partyScalingCurveMatchesSpecExactly() {
        MobScalingRules.PartyScale p1 = MobScalingRules.partyScaleForCount(1);
        MobScalingRules.PartyScale p2 = MobScalingRules.partyScaleForCount(2);
        MobScalingRules.PartyScale p3 = MobScalingRules.partyScaleForCount(3);
        MobScalingRules.PartyScale p4 = MobScalingRules.partyScaleForCount(4);
        MobScalingRules.PartyScale p6 = MobScalingRules.partyScaleForCount(6);

        assertEquals(1.00, p1.hpMult(), 1e-6);
        assertEquals(1.00, p1.atkMult(), 1e-6);
        assertEquals(1.00, p1.toughnessMult(), 1e-6);

        assertEquals(1.65, p2.hpMult(), 1e-6);
        assertEquals(1.05, p2.atkMult(), 1e-6);
        assertEquals(1.35, p2.toughnessMult(), 1e-6);

        assertEquals(2.30, p3.hpMult(), 1e-6);
        assertEquals(1.10, p3.atkMult(), 1e-6);
        assertEquals(1.70, p3.toughnessMult(), 1e-6);

        assertEquals(2.90, p4.hpMult(), 1e-6);
        assertEquals(1.15, p4.atkMult(), 1e-6);
        assertEquals(2.00, p4.toughnessMult(), 1e-6);

        // Open-world Boss 5+ extension scales smoothly and caps ATK at 1.30x
        assertEquals(4.10, p6.hpMult(), 1e-6);
        assertTrue(p6.atkMult() <= 1.30 + 1e-6);
    }

    @Test
    void hardDifficultyPreservesSoloBaselineAndStacksCorrectly() {
        MobScalingRules.PartyScale soloNormal = MobScalingRules.combinedDungeonScale(1, "normal");
        MobScalingRules.PartyScale soloHard = MobScalingRules.combinedDungeonScale(1, "hard");
        MobScalingRules.PartyScale fullHard = MobScalingRules.combinedDungeonScale(4, "hard");

        assertEquals(1.00, soloNormal.hpMult(), 1e-6);
        assertEquals(1.50, soloHard.hpMult(), 1e-6);
        assertEquals(1.35, soloHard.atkMult(), 1e-6);

        assertEquals(2.90 * 1.50, fullHard.hpMult(), 1e-6);
        assertEquals(1.15 * 1.35, fullHard.atkMult(), 1e-6);
    }

    @Test
    void dynamicWorldBossRescalePreservesExactHpPercentage() {
        double baseMaxHp = 19_500.0;
        MobScalingRules.PartyScale s1 = MobScalingRules.partyScaleForCount(1);
        MobScalingRules.PartyScale s3 = MobScalingRules.partyScaleForCount(3);

        // Boss is at 60% HP when 2 more players join
        double currentHp = baseMaxHp * 0.60;
        double[] rescaled = MobScalingRules.rescaleRemainingHp(currentHp, baseMaxHp, s1, s3);

        double newCur = rescaled[0];
        double newMax = rescaled[1];
        assertEquals(baseMaxHp * 2.30, newMax, 1e-4);
        assertEquals(0.60, newCur / newMax, 1e-6);
    }

    @Test
    void leashTriggersOutsideRadiusAndResetsNearHome() {
        assertFalse(MobScalingRules.shouldLeash(0.0, 0.0, 10.0, 10.0, 28.0));
        assertFalse(MobScalingRules.shouldLeash(0.0, 0.0, 28.0, 0.0, 28.0));
        assertTrue(MobScalingRules.shouldLeash(0.0, 0.0, 29.0, 0.0, 28.0));
        assertTrue(MobScalingRules.shouldLeash(100.0, -50.0, 120.0, -25.0, 28.0));

        assertTrue(MobScalingRules.isWithinHomeReturn(100.0, -50.0, 101.5, -48.5));
        assertFalse(MobScalingRules.isWithinHomeReturn(100.0, -50.0, 104.0, -50.0));
    }

    @Test
    void bossMingyanDatapackMultipartSpecsParseWithHeadWeakpointBonus() throws IOException {
        Path mingyanPath = Path.of("src", "main", "resources", "data", "realmbridge", "rpg", "mobs", "bosses", "boss_mingyan.json");
        if (!Files.exists(mingyanPath)) {
            return;
        }
        JsonObject obj = GSON.fromJson(Files.readString(mingyanPath, StandardCharsets.UTF_8), JsonObject.class);
        RpgWorldModels.BossData data = RpgWorldModels.BossData.fromJson("boss_mingyan", obj);

        List<BossWeakpointPart.SocketSpec> specs = BossWeakpointPart.Rig.specsFromBossData(data);
        assertEquals(4, specs.size());
        BossWeakpointPart.SocketSpec head = specs.stream()
            .filter(s -> "socket_head".equals(s.socketName()))
            .findFirst()
            .orElseThrow();
        assertTrue(head.damageMultiplier() >= 1.2, "Head socket must grant >= 1.2x weakpoint bonus");
        assertTrue(head.staggerMultiplier() > 1.0, "Head socket must grant bonus stagger damage");
    }
}
