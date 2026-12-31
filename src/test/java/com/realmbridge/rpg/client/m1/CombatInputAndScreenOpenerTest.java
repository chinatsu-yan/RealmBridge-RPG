package com.realmbridge.rpg.client.m1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.client.input.CombatInputBuffer;
import com.realmbridge.rpg.client.input.RpgScreenOpener;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class CombatInputAndScreenOpenerTest {

    @Test
    void dodgeVectorAlignsWithMinecraftYawAndWasdConvention() {
        // yaw=0 faces +Z, left=+X
        float[] fwd = CombatInputBuffer.computeWorldDodgeXZ(0.0F, 1.0F, 0.0F);
        assertEquals(0.0F, fwd[0], 1e-4F);
        assertEquals(1.0F, fwd[1], 1e-4F);

        float[] left = CombatInputBuffer.computeWorldDodgeXZ(1.0F, 0.0F, 0.0F);
        assertEquals(1.0F, left[0], 1e-4F);
        assertEquals(0.0F, left[1], 1e-4F);

        // No WASD input -> defaults to facing forward
        float[] idleYaw90 = CombatInputBuffer.computeWorldDodgeXZ(0.0F, 0.0F, 90.0F);
        assertEquals(-1.0F, idleYaw90[0], 1e-4F);
        assertEquals(0.0F, idleYaw90[1], 1e-4F);

        // Diagonal input is unit-normalized
        float[] diag = CombatInputBuffer.computeWorldDodgeXZ(1.0F, 1.0F, 0.0F);
        assertEquals(1.0, Math.hypot(diag[0], diag[1]), 1e-4);
    }

    @Test
    void combatInputBufferRespectsWorldTickExpiryAndFifoOrder() {
        CombatInputBuffer buffer = new CombatInputBuffer(5);
        buffer.enqueueSkill(0, 45.0F, 0.0F, 7, 100L);
        buffer.enqueueDodge(1.0F, 0.0F, 45.0F, 102L);
        buffer.enqueueFlask(103L);

        assertEquals(3, buffer.size());

        // At tick 105 skill (queued at 100, expire 105) is still valid
        CombatInputBuffer.BufferedAction first = buffer.pollValid(105L);
        assertNotNull(first);
        assertEquals(CombatInputBuffer.ActionType.CAST_SKILL, first.type());
        assertEquals(0, first.slotIndex());

        // Advance to tick 108 -> dodge (expire 107) is pruned, flask (expire 108) remains valid
        CombatInputBuffer.BufferedAction next = buffer.pollValid(108L);
        assertNotNull(next);
        assertEquals(CombatInputBuffer.ActionType.USE_FLASK, next.type());

        assertNull(buffer.pollValid(109L));
    }

    @Test
    void screenOpenerRegistrySupportsDecoupledCallbacks() {
        RpgScreenOpener.clearAll();
        assertFalse(RpgScreenOpener.open(RpgScreenOpener.KEY_CHARACTER));

        AtomicInteger counter = new AtomicInteger();
        AtomicReference<Object> capturedCtx = new AtomicReference<>();

        RpgScreenOpener.register(RpgScreenOpener.KEY_CHARACTER, counter::incrementAndGet);
        RpgScreenOpener.register(RpgScreenOpener.KEY_NPC_DIALOGUE, capturedCtx::set);

        assertTrue(RpgScreenOpener.isRegistered(RpgScreenOpener.KEY_CHARACTER));
        assertTrue(RpgScreenOpener.open(RpgScreenOpener.KEY_CHARACTER));
        assertEquals(1, counter.get());

        assertTrue(RpgScreenOpener.open(RpgScreenOpener.KEY_NPC_DIALOGUE, "npc_elder_lin"));
        assertEquals("npc_elder_lin", capturedCtx.get());

        RpgScreenOpener.clearAll();
    }
}
