package com.realmbridge.rpg.client.m1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.client.render.telegraph.TelegraphMath;
import org.junit.jupiter.api.Test;

class TelegraphMathTest {

    @Test
    void progressClampsBetweenZeroAndOneAndFreezesOnPause() {
        long startTick = 100L;
        int duration = 40;

        assertEquals(0.0, TelegraphMath.computeProgress(startTick, duration, 95.0), 1e-6);
        assertEquals(0.0, TelegraphMath.computeProgress(startTick, duration, 100.0), 1e-6);
        assertEquals(0.5, TelegraphMath.computeProgress(startTick, duration, 120.0), 1e-6);
        assertEquals(0.625, TelegraphMath.computeProgress(startTick, duration, 125.0), 1e-6);
        assertEquals(1.0, TelegraphMath.computeProgress(startTick, duration, 140.0), 1e-6);
        assertEquals(1.0, TelegraphMath.computeProgress(startTick, duration, 200.0), 1e-6);

        assertFalse(TelegraphMath.isExpired(startTick, duration, 139.9));
        assertTrue(TelegraphMath.isExpired(startTick, duration, 140.0));
    }

    @Test
    void targetedCircleLockWindowTriggersBeforeDetonation() {
        long startTick = 500L;
        int duration = 40;
        int lockBeforeEnd = 10;

        // Remaining = 15 ticks (> 10) -> still tracking
        assertFalse(TelegraphMath.isTrackingLocked(startTick, duration, lockBeforeEnd, 525.0));
        // Remaining = 10.1 ticks -> still tracking
        assertFalse(TelegraphMath.isTrackingLocked(startTick, duration, lockBeforeEnd, 529.9));
        // Remaining = 10.0 ticks -> locked and flashing
        assertTrue(TelegraphMath.isTrackingLocked(startTick, duration, lockBeforeEnd, 530.0));
        // Remaining = 2.0 ticks -> stays locked
        assertTrue(TelegraphMath.isTrackingLocked(startTick, duration, lockBeforeEnd, 538.0));

        // Zero lock window never locks
        assertFalse(TelegraphMath.isTrackingLocked(startTick, duration, 0, 539.5));
    }

    @Test
    void pulseAlphaAmplifiesNearCompletionOrWhenLocked() {
        float base = 0.60F;
        assertEquals(base, TelegraphMath.computePulseAlpha(0.50, false, 120.0, base), 1e-5F);

        float lockedAlpha = TelegraphMath.computePulseAlpha(0.75, true, 121.4, base);
        assertTrue(lockedAlpha >= base * 0.94F && lockedAlpha <= 1.0F);

        float nearEndAlpha = TelegraphMath.computePulseAlpha(0.92, false, 135.0, base);
        assertTrue(nearEndAlpha > 0.0F && nearEndAlpha <= 1.0F);
    }

    @Test
    void shapeStyleAndDangerPalettesAreDistinct() {
        assertEquals(TelegraphMath.Shape.CIRCLE, TelegraphMath.normalizeShape("circle"));
        assertEquals(TelegraphMath.Shape.CONE, TelegraphMath.normalizeShape("cone"));
        assertEquals(TelegraphMath.Shape.LINE, TelegraphMath.normalizeShape("line"));
        assertEquals(TelegraphMath.Shape.RING, TelegraphMath.normalizeShape("ring"));
        assertEquals(TelegraphMath.Shape.TARGETED_CIRCLE, TelegraphMath.normalizeShape("targeted_circle"));

        assertEquals(TelegraphMath.Style.WESTERN, TelegraphMath.normalizeStyle("western_rune"));
        assertEquals(TelegraphMath.Style.EASTERN, TelegraphMath.normalizeStyle("eastern_bagua"));
        assertEquals(TelegraphMath.Style.FUSION, TelegraphMath.normalizeStyle("fusion_rift"));

        int westNormal = TelegraphMath.resolveDangerColorArgb("western", "normal", 0.8F);
        int eastNormal = TelegraphMath.resolveDangerColorArgb("eastern", "normal", 0.8F);
        int westLethal = TelegraphMath.resolveDangerColorArgb("western", "lethal", 0.8F);
        int eastLethal = TelegraphMath.resolveDangerColorArgb("eastern", "lethal", 0.8F);

        assertNotEquals(westNormal, eastNormal);
        assertNotEquals(westNormal, westLethal);
        assertNotEquals(westLethal, eastLethal);
        assertEquals(Math.round(0.8F * 255.0F), (westNormal >>> 24) & 0xFF);
    }
}
