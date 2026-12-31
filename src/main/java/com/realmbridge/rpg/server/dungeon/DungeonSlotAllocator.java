package com.realmbridge.rpg.server.dungeon;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Deterministic 1024x1024 grid slot allocator for the dedicated {@code realmbridge:dungeon_pool} dimension
 * (docs/04 §2.1). Guarantees concurrent dungeon instances are separated by 1024 blocks (far beyond server
 * view distance) for zero visual/audio/entity cross-talk, and recycles slots cleanly after arena cleanup.
 */
public final class DungeonSlotAllocator {
    public static final int SLOT_STRIDE = 1024;
    public static final int SLOT_SIZE = 256;
    public static final int GRID_COLUMNS = 16;
    public static final int MAX_SLOTS = 256;

    public enum SlotState {
        FREE,
        ACTIVE,
        RESETTING
    }

    public record AllocatedSlot(
        int slotId,
        int gridX,
        int gridZ,
        int originX,
        int originZ
    ) {}

    private final Map<Integer, SlotState> slotStates = new HashMap<>();
    private final TreeSet<Integer> freeQueue = new TreeSet<>();
    private int nextNewSlotId = 0;

    public synchronized Optional<AllocatedSlot> allocate() {
        Integer chosen = null;
        if (!this.freeQueue.isEmpty()) {
            chosen = this.freeQueue.pollFirst();
        } else if (this.nextNewSlotId < MAX_SLOTS) {
            chosen = this.nextNewSlotId++;
        }
        if (chosen == null) {
            return Optional.empty();
        }
        this.slotStates.put(chosen, SlotState.ACTIVE);
        return Optional.of(toAllocatedSlot(chosen));
    }

    public synchronized void markResetting(int slotId) {
        if (this.slotStates.containsKey(slotId)) {
            this.slotStates.put(slotId, SlotState.RESETTING);
        }
    }

    public synchronized void releaseSlot(int slotId) {
        if (!this.slotStates.containsKey(slotId)) {
            return;
        }
        this.slotStates.put(slotId, SlotState.FREE);
        this.freeQueue.add(slotId);
    }

    public synchronized SlotState getState(int slotId) {
        return this.slotStates.getOrDefault(slotId, SlotState.FREE);
    }

    public synchronized int getActiveSlotCount() {
        int count = 0;
        for (SlotState s : this.slotStates.values()) {
            if (s == SlotState.ACTIVE) {
                count++;
            }
        }
        return count;
    }

    public synchronized int getResettingSlotCount() {
        int count = 0;
        for (SlotState s : this.slotStates.values()) {
            if (s == SlotState.RESETTING) {
                count++;
            }
        }
        return count;
    }

    public synchronized int getRecycledFreeCount() {
        return this.freeQueue.size();
    }

    public static AllocatedSlot toAllocatedSlot(int slotId) {
        int gridX = slotId % GRID_COLUMNS;
        int gridZ = slotId / GRID_COLUMNS;
        return new AllocatedSlot(slotId, gridX, gridZ, gridX * SLOT_STRIDE, gridZ * SLOT_STRIDE);
    }
}
