package com.realmbridge.rpg.server.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgElement;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.math.StatModifier;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerCombatStateTest {

    @Test
    void threeHitBasicComboProgressesAndResetsAfter24TickWindow() {
        RpgStatContainer stats = new RpgStatContainer();
        PlayerCombatState combat = new PlayerCombatState(stats);

        // Hit 1 at tick 100
        var hit1 = combat.tryBasicAttack(100L, stats, null, RpgClassData.ResourceDef.DEFAULT);
        assertTrue(hit1.accepted());
        assertEquals(1, hit1.hitNumber());
        assertEquals(1.00, hit1.damageMultiplier(), 1.0e-6);

        // Too early at tick 105 (10t base swing)
        assertFalse(combat.tryBasicAttack(105L, stats, null, RpgClassData.ResourceDef.DEFAULT).accepted());

        // Hit 2 at tick 110 (within 24t combo window)
        var hit2 = combat.tryBasicAttack(110L, stats, null, RpgClassData.ResourceDef.DEFAULT);
        assertTrue(hit2.accepted());
        assertEquals(2, hit2.hitNumber());
        assertEquals(1.15, hit2.damageMultiplier(), 1.0e-6);

        // Hit 3 at tick 122
        var hit3 = combat.tryBasicAttack(122L, stats, null, RpgClassData.ResourceDef.DEFAULT);
        assertTrue(hit3.accepted());
        assertEquals(3, hit3.hitNumber());
        assertEquals(1.50, hit3.damageMultiplier(), 1.0e-6);
        assertEquals(0, combat.getComboStep()); // wraps cleanly back to step 0

        // Start a new combo at tick 140, then wait >24 ticks (tick 170) -> expires back to hit 1
        assertEquals(1, combat.tryBasicAttack(140L, stats, null, RpgClassData.ResourceDef.DEFAULT).hitNumber());
        combat.tick(170L, stats, RpgClassData.ResourceDef.DEFAULT);
        assertEquals(0, combat.getComboStep());
        assertEquals(1, combat.tryBasicAttack(170L, stats, null, RpgClassData.ResourceDef.DEFAULT).hitNumber());
    }

    @Test
    void dodgeGrantsSevenTickIFrameTriggersPerfectDodgeOnceAndBoostsInSoloStance() {
        RpgStatContainer stats = new RpgStatContainer();
        PlayerCombatState combat = new PlayerCombatState(stats);
        combat.setSoloStanceActive(true);

        // Dodge at tick 200: costs 30 stamina (100 -> 70), grants 7 ticks I-Frame [200..206]
        var dodge = combat.tryDodge(200L, null);
        assertTrue(dodge.accepted());
        assertEquals(7, dodge.iframeTicks());
        assertEquals(70.0, combat.getCurrentStamina(), 1.0e-6);
        assertTrue(combat.isInvulnerable(200L));
        assertTrue(combat.isInvulnerable(206L));
        assertFalse(combat.isInvulnerable(207L));

        // Cooldown prevents spam dodge at tick 205 (12 ticks cooldown)
        assertFalse(combat.tryDodge(205L, null).accepted());

        // Incoming hit at tick 203 triggers Perfect Dodge (base 15 + solo 10 = +25 stamina; base 18 + solo 10 = +28 res)
        var evade1 = combat.tryEvadeIncomingAttack(203L, stats, RpgClassData.ResourceDef.DEFAULT, RpgClassData.SoloStanceDef.DEFAULT);
        assertTrue(evade1.evaded());
        assertTrue(evade1.perfectDodge());
        assertEquals(25.0, evade1.staminaRestored(), 1.0e-6);
        assertEquals(28.0, evade1.resourceRestored(), 1.0e-6);
        assertEquals(95.0, combat.getCurrentStamina(), 1.0e-6);

        // Second incoming hit during the same I-Frame window is still evaded, but does NOT double-trigger Perfect Dodge
        var evade2 = combat.tryEvadeIncomingAttack(205L, stats, RpgClassData.ResourceDef.DEFAULT, RpgClassData.SoloStanceDef.DEFAULT);
        assertTrue(evade2.evaded());
        assertFalse(evade2.perfectDodge());
        assertEquals(0.0, evade2.staminaRestored(), 1.0e-6);

        // Attack after I-Frame expires (tick 207) is NOT evaded
        assertFalse(combat.tryEvadeIncomingAttack(207L, stats, RpgClassData.ResourceDef.DEFAULT, RpgClassData.SoloStanceDef.DEFAULT).evaded());
    }

    @Test
    void dodgeCanCancelDodgeCancelableSkillRecoveryButNotWindup() {
        RpgStatContainer stats = new RpgStatContainer();
        PlayerCombatState combat = new PlayerCombatState(stats);
        combat.addResource(50.0);

        RpgSkillData skill = new RpgSkillData(
            "test_slash", "player", "paladin", "active_z", 1,
            "n", "d", "i", "western", RpgElement.LIGHT, "physical", "windup",
            6, 4, 10, true, 0, 100, 0.0, 20.0, 0.0, 2.0, 0.0, 1, 20.0, false, 0, 0.0,
            RpgSkillData.HitboxDef.DEFAULT_MELEE, null, new JsonArray(), "", "", "", new JsonObject()
        );

        var cast = combat.tryCastSkill(500L, 0, skill, stats);
        assertTrue(cast.accepted());
        assertEquals(100, cast.effectiveCooldownTicks());

        // During windup [500..505], dodge cannot cancel
        assertFalse(combat.tryDodge(503L, null).accepted());

        // During recovery [506..515], dodge cancels recovery cleanly
        var cancelDodge = combat.tryDodge(508L, null);
        assertTrue(cancelDodge.accepted());
        assertTrue(cancelDodge.canceledRecovery());
    }

    @Test
    void rechargeableFlaskHealsRespectsCooldownAndRefills() {
        RpgStatContainer stats = new RpgStatContainer();
        stats.setSourceModifiers("test", List.of(
            StatModifier.base("test", RpgStatKey.MAX_HP, 1000.0),
            StatModifier.flat("test", RpgStatKey.HEAL_RECEIVED, 0.20) // 1.20x heal received
        ));
        PlayerCombatState combat = new PlayerCombatState(stats);
        combat.setCurrentHp(300.0, 1000.0);
        PlayerRpgProfile profile = PlayerRpgProfile.DEFAULT; // 3 charges, 35% ratio

        // Expected heal = 1000 * 0.35 * 1.20 = 420 -> HP becomes 720
        var use1 = combat.tryUseFlask(1000L, profile, stats);
        assertTrue(use1.accepted());
        assertEquals(420.0, use1.healAmount(), 1.0e-6);
        assertEquals(720.0, combat.getCurrentHp(), 1.0e-6);
        assertEquals(2, use1.remainingCharges());

        // On cooldown at tick 1015 (30 ticks cooldown)
        assertFalse(combat.tryUseFlask(1015L, use1.updatedProfile(), stats).accepted());

        // Ready again at tick 1030 (zero wall-clock drift even if singleplayer was paused for hours!)
        var use2 = combat.tryUseFlask(1030L, use1.updatedProfile(), stats);
        assertTrue(use2.accepted());
        assertEquals(1000.0, combat.getCurrentHp(), 1.0e-6);
        assertEquals(1, use2.remainingCharges());

        // Refill at city / checkpoint
        PlayerRpgProfile refilled = use2.updatedProfile().withRefilledFlasks();
        assertEquals(3, refilled.flaskProgress().charges());
    }
}
