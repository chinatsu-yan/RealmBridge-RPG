package com.realmbridge.rpg.client.m1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.client.render.vfx.FloatingCombatTextPool;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket.FeedbackType;
import org.junit.jupiter.api.Test;

class FloatingCombatTextPoolTest {

    @Test
    void ringBufferOverwritesOldestOnOverflowBeyond128Slots() {
        FloatingCombatTextPool pool = new FloatingCombatTextPool();
        for (int i = 0; i < 150; i++) {
            pool.spawn(FeedbackType.DAMAGE_PHYSICAL, 0.0, 64.0, 0.0, 100.0F + i, "physical", 1000L, null);
        }

        assertEquals(150L, pool.getTotalSpawned());
        assertEquals(FloatingCombatTextPool.CAPACITY, pool.countActive(1005.0));

        // Slot 0 was overwritten by spawn index 128 (amount = 228)
        assertEquals("228", pool.rawSlots()[0].text);
        // Slot 21 was overwritten by spawn index 149 (amount = 249)
        assertEquals("249", pool.rawSlots()[21].text);
        // Slot 22 still holds spawn index 22 (amount = 122)
        assertEquals("122", pool.rawSlots()[22].text);
    }

    @Test
    void parabolicRiseCritPopScaleAndFadeOutWorkOnWorldTicks() {
        FloatingCombatTextPool pool = new FloatingCombatTextPool();
        FloatingCombatTextPool.Entry crit = pool.spawn(
            FeedbackType.DAMAGE_CRIT, 10.0, 70.0, 10.0, 425.4F, "fire", 200L, null
        );

        assertEquals("425!", crit.text);
        assertTrue(crit.isAliveAt(200.0));

        // Pop-in scale is larger at t=0 than after settle at t=6
        assertTrue(crit.computeScale(200.0) > crit.computeScale(206.0));
        assertEquals(crit.baseScale, crit.computeScale(206.0), 1e-5F);

        // Rises above origin on parabolic arc
        double yStart = crit.computeY(200.0);
        double yMid = crit.computeY(210.0);
        assertTrue(yMid > yStart);

        // Alpha holds 1.0 during early phase, fades near end, reaches 0 at expiry
        assertEquals(1.0F, crit.computeAlpha(205.0), 1e-5F);
        float lateAlpha = crit.computeAlpha(225.0);
        assertTrue(lateAlpha > 0.0F && lateAlpha < 1.0F);
        assertEquals(0.0F, crit.computeAlpha(230.0), 1e-5F);
        assertFalse(crit.isAliveAt(230.0));

        pool.pruneExpired(230L);
        assertFalse(crit.active);
        assertEquals(0, pool.countActive(230.0));
    }

    @Test
    void feedbackTypesFormatAndColorDistinctly() {
        assertEquals("+280", FloatingCombatTextPool.formatDefaultText(FeedbackType.HEAL, 280.2F));
        assertEquals("999!", FloatingCombatTextPool.formatDefaultText(FeedbackType.DAMAGE_CRIT, 999.0F));
        assertEquals("STAGGER!", FloatingCombatTextPool.formatDefaultText(FeedbackType.STAGGER_BREAK, 0.0F));
        assertEquals("PERFECT DODGE!", FloatingCombatTextPool.formatDefaultText(FeedbackType.PERFECT_DODGE, 0.0F));

        assertEquals(0x4ADE80, FloatingCombatTextPool.resolveRgbColor(FeedbackType.HEAL, "light"));
        assertEquals(0xFFB020, FloatingCombatTextPool.resolveRgbColor(FeedbackType.DAMAGE_CRIT, "physical"));
        assertEquals(0xFF8A3D, FloatingCombatTextPool.resolveRgbColor(FeedbackType.DAMAGE_MAGICAL, "fire"));
        assertEquals(0x67E8F9, FloatingCombatTextPool.resolveRgbColor(FeedbackType.DAMAGE_MAGICAL, "ice"));
    }
}
