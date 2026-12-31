package com.realmbridge.rpg.client.input;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * World-tick driven ARPG combat input buffer queue and WASD-to-world-XZ dodge vector math.
 * Pure logic free of {@code net.minecraft.client.*} imports so it is directly unit-testable.
 */
public final class CombatInputBuffer {
    public static final int DEFAULT_BUFFER_WINDOW_TICKS = 6;
    public static final int MAX_BUFFERED_ACTIONS = 4;

    public enum ActionType {
        BASIC_ATTACK,
        CAST_SKILL,
        DODGE,
        USE_FLASK
    }

    public record BufferedAction(
        ActionType type,
        int slotIndex,
        float aimYaw,
        float aimPitch,
        int targetEntityId,
        float moveX,
        float moveZ,
        long queuedWorldTick,
        long expireWorldTick
    ) {
        public boolean isExpired(long currentWorldTick) {
            return currentWorldTick > this.expireWorldTick;
        }
    }

    private final Deque<BufferedAction> queue = new ArrayDeque<>(MAX_BUFFERED_ACTIONS);
    private final int bufferWindowTicks;

    public CombatInputBuffer() {
        this(DEFAULT_BUFFER_WINDOW_TICKS);
    }

    public CombatInputBuffer(int bufferWindowTicks) {
        this.bufferWindowTicks = Math.max(1, bufferWindowTicks);
    }

    public void enqueueSkill(int slotIndex, float aimYaw, float aimPitch, int targetEntityId, long currentWorldTick) {
        enqueue(new BufferedAction(
            ActionType.CAST_SKILL, slotIndex, aimYaw, aimPitch, targetEntityId,
            0.0F, 0.0F, currentWorldTick, currentWorldTick + this.bufferWindowTicks
        ));
    }

    public void enqueueDodge(float moveX, float moveZ, float aimYaw, long currentWorldTick) {
        enqueue(new BufferedAction(
            ActionType.DODGE, -1, aimYaw, 0.0F, -1,
            moveX, moveZ, currentWorldTick, currentWorldTick + this.bufferWindowTicks
        ));
    }

    public void enqueueFlask(long currentWorldTick) {
        enqueue(new BufferedAction(
            ActionType.USE_FLASK, -1, 0.0F, 0.0F, -1,
            0.0F, 0.0F, currentWorldTick, currentWorldTick + this.bufferWindowTicks
        ));
    }

    public void enqueueBasicAttack(float aimYaw, float aimPitch, long currentWorldTick) {
        enqueue(new BufferedAction(
            ActionType.BASIC_ATTACK, -1, aimYaw, aimPitch, -1,
            0.0F, 0.0F, currentWorldTick, currentWorldTick + this.bufferWindowTicks
        ));
    }

    private void enqueue(BufferedAction action) {
        // Avoid duplicating identical queued intents back-to-back
        BufferedAction tail = this.queue.peekLast();
        if (tail != null && tail.type() == action.type() && tail.slotIndex() == action.slotIndex()) {
            this.queue.pollLast();
        }
        while (this.queue.size() >= MAX_BUFFERED_ACTIONS) {
            this.queue.pollFirst();
        }
        this.queue.addLast(action);
    }

    public void pruneExpired(long currentWorldTick) {
        while (!this.queue.isEmpty() && this.queue.peekFirst().isExpired(currentWorldTick)) {
            this.queue.pollFirst();
        }
    }

    public BufferedAction peekValid(long currentWorldTick) {
        pruneExpired(currentWorldTick);
        return this.queue.peekFirst();
    }

    public BufferedAction pollValid(long currentWorldTick) {
        pruneExpired(currentWorldTick);
        return this.queue.pollFirst();
    }

    public int size() {
        return this.queue.size();
    }

    public void clear() {
        this.queue.clear();
    }

    /**
     * Converts Minecraft local WASD impulse (leftImpulse in [-1..1], forwardImpulse in [-1..1])
     * and player yaw degrees into a normalized world-space XZ dodge direction vector.
     * Matches {@code Entity.getInputVector} and {@code TelegraphGeometry.forwardXZ}:
     * yaw=0 faces +Z, left=+X; yaw=90 faces -X, left=+Z.
     * If no WASD keys are held, returns the forward look direction.
     */
    public static float[] computeWorldDodgeXZ(float leftImpulse, float forwardImpulse, float yawDegrees) {
        double rad = Math.toRadians(yawDegrees);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);

        double localLenSq = leftImpulse * leftImpulse + forwardImpulse * forwardImpulse;
        if (localLenSq < 1.0e-5) {
            return new float[]{(float) (-sin), (float) cos};
        }
        double invLen = 1.0 / Math.sqrt(localLenSq);
        double normLeft = leftImpulse * invLen;
        double normFwd = forwardImpulse * invLen;

        double worldX = normLeft * cos - normFwd * sin;
        double worldZ = normFwd * cos + normLeft * sin;
        double worldLen = Math.hypot(worldX, worldZ);
        if (worldLen < 1.0e-5) {
            return new float[]{(float) (-sin), (float) cos};
        }
        return new float[]{(float) (worldX / worldLen), (float) (worldZ / worldLen)};
    }
}
