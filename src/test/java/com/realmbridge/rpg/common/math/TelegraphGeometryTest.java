package com.realmbridge.rpg.common.math;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TelegraphGeometryTest {

    @Test
    void circleAndRingHitTestsAreAccurate() {
        assertTrue(TelegraphGeometry.isInCircle(0.0, 0.0, 3.0, 4.0, 5.0));
        assertFalse(TelegraphGeometry.isInCircle(0.0, 0.0, 3.1, 4.0, 5.0));

        assertFalse(TelegraphGeometry.isInRing(0.0, 0.0, 1.0, 0.0, 2.0, 5.0)); // safe inside hole
        assertTrue(TelegraphGeometry.isInRing(0.0, 0.0, 3.5, 0.0, 2.0, 5.0));
        assertFalse(TelegraphGeometry.isInRing(0.0, 0.0, 5.5, 0.0, 2.0, 5.0)); // outside outer radius
    }

    @Test
    void coneAndLineRespectMinecraftYawConvention() {
        // yaw = 0 faces +Z
        assertTrue(TelegraphGeometry.isInCone(0.0, 0.0, 0.0F, 0.0, 4.0, 5.0, 90.0));
        assertTrue(TelegraphGeometry.isInCone(0.0, 0.0, 0.0F, 2.0, 3.0, 5.0, 90.0));
        assertFalse(TelegraphGeometry.isInCone(0.0, 0.0, 0.0F, 0.0, -3.0, 5.0, 90.0)); // behind

        // Line extending 10 blocks along +Z with width 3 blocks (lateral +/- 1.5)
        assertTrue(TelegraphGeometry.isInLine(0.0, 0.0, 0.0F, 1.4, 8.0, 10.0, 3.0));
        assertFalse(TelegraphGeometry.isInLine(0.0, 0.0, 0.0F, 1.6, 8.0, 10.0, 3.0));
        assertFalse(TelegraphGeometry.isInLine(0.0, 0.0, 0.0F, 0.0, -1.0, 10.0, 3.0));

        // yaw = 90 faces -X
        assertTrue(TelegraphGeometry.isInLine(0.0, 0.0, 90.0F, -6.0, 1.0, 10.0, 3.0));
        assertFalse(TelegraphGeometry.isInLine(0.0, 0.0, 90.0F, 6.0, 0.0, 10.0, 3.0));
    }
}
