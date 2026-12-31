package com.realmbridge.rpg.m3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.server.dungeon.DungeonGrading;
import com.realmbridge.rpg.server.dungeon.DungeonInstance;
import com.realmbridge.rpg.server.dungeon.DungeonSlotAllocator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for 1024x1024 DungeonSlotAllocator non-overlap & recycle, S/A/B/C grading thresholds,
 * DungeonInstance solo/multiplayer revive state, and MC 26.1.2 dungeon_pool dimension JSON validity.
 */
class DungeonSlotAndGradingTest {
    private static final Gson GSON = new Gson();

    @Test
    void slotAllocatorSeparatesConcurrentRunsBy1024BlocksAndRecyclesCleanly() {
        DungeonSlotAllocator alloc = new DungeonSlotAllocator();
        Set<String> origins = new HashSet<>();
        DungeonSlotAllocator.AllocatedSlot[] slots = new DungeonSlotAllocator.AllocatedSlot[20];

        for (int i = 0; i < slots.length; i++) {
            slots[i] = alloc.allocate().orElseThrow();
            assertEquals(0, slots[i].originX() % DungeonSlotAllocator.SLOT_STRIDE);
            assertEquals(0, slots[i].originZ() % DungeonSlotAllocator.SLOT_STRIDE);
            String key = slots[i].originX() + "," + slots[i].originZ();
            assertTrue(origins.add(key), "Duplicate slot origin detected: " + key);
        }
        assertEquals(20, alloc.getActiveSlotCount());

        // Verify minimum pairwise distance >= 1024 blocks
        for (int i = 0; i < slots.length; i++) {
            for (int j = i + 1; j < slots.length; j++) {
                int dx = Math.abs(slots[i].originX() - slots[j].originX());
                int dz = Math.abs(slots[i].originZ() - slots[j].originZ());
                assertTrue(Math.max(dx, dz) >= DungeonSlotAllocator.SLOT_STRIDE,
                    "Concurrent dungeon slots must be separated by at least 1024 blocks");
            }
        }

        // Mark slot 3 resetting -> cannot be reallocated until released
        alloc.markResetting(slots[3].slotId());
        assertEquals(DungeonSlotAllocator.SlotState.RESETTING, alloc.getState(slots[3].slotId()));
        assertEquals(19, alloc.getActiveSlotCount());

        DungeonSlotAllocator.AllocatedSlot nextBeforeRelease = alloc.allocate().orElseThrow();
        assertNotEquals(slots[3].slotId(), nextBeforeRelease.slotId());

        // Release slot 3 -> immediately reused on next allocation
        alloc.releaseSlot(slots[3].slotId());
        assertEquals(DungeonSlotAllocator.SlotState.FREE, alloc.getState(slots[3].slotId()));
        DungeonSlotAllocator.AllocatedSlot reused = alloc.allocate().orElseThrow();
        assertEquals(slots[3].slotId(), reused.slotId());
    }

    @Test
    void dungeonGradingEvaluatesSABCThresholdsAccurately() throws IOException {
        Path ashenPath = Path.of("src", "main", "resources", "data", "realmbridge", "rpg", "dungeons", "ashen_sanctum.json");
        RpgWorldModels.DungeonData ashen = null;
        if (Files.exists(ashenPath)) {
            JsonObject obj = GSON.fromJson(Files.readString(ashenPath, StandardCharsets.UTF_8), JsonObject.class);
            ashen = RpgWorldModels.DungeonData.fromJson("ashen_sanctum", obj);
        }

        // S: <= 12000t, 0 deaths, >= 2 staggers
        DungeonGrading.GradeResult s = DungeonGrading.evaluate(ashen, 9_500, 0, 3);
        assertEquals("S", s.grade());
        assertEquals(1.35, s.bonusGoldMult(), 1e-6);

        // Missing stagger requirement drops S -> A
        DungeonGrading.GradeResult aFromStagger = DungeonGrading.evaluate(ashen, 9_500, 0, 1);
        assertEquals("A", aFromStagger.grade());
        assertEquals(1.20, aFromStagger.bonusGoldMult(), 1e-6);

        // 1 death, <= 16800t, 1 stagger -> A
        DungeonGrading.GradeResult a = DungeonGrading.evaluate(ashen, 15_000, 1, 1);
        assertEquals("A", a.grade());

        // 3 deaths, <= 24000t, 0 staggers -> B
        DungeonGrading.GradeResult b = DungeonGrading.evaluate(ashen, 22_000, 3, 0);
        assertEquals("B", b.grade());
        assertEquals(1.10, b.bonusGoldMult(), 1e-6);

        // 5 deaths / slow clear -> C
        DungeonGrading.GradeResult c = DungeonGrading.evaluate(ashen, 34_000, 5, 0);
        assertEquals("C", c.grade());
        assertEquals(1.00, c.bonusGoldMult(), 1e-6);
    }

    @Test
    void dungeonInstanceSoloAndMultiplayerReviveStateWorksDeterministically() {
        DungeonSlotAllocator.AllocatedSlot slot = DungeonSlotAllocator.toAllocatedSlot(0);
        DungeonInstance inst = new DungeonInstance("run_1", slot, "ashen_sanctum", "hard", 1, 3);
        UUID soloId = UUID.randomUUID();
        inst.addMember(soloId, "SoloHero", null);

        assertTrue(inst.isSoloRun());
        assertEquals(3, inst.getRemainingRevives());
        assertTrue(inst.consumeRevive());
        assertTrue(inst.consumeRevive());
        assertTrue(inst.consumeRevive());
        assertFalse(inst.consumeRevive());

        // Retry restores full revives
        inst.resetRevivesForRetry();
        assertEquals(3, inst.getRemainingRevives());

        // Adding a 2nd player switches to multiplayer downed tracking (30s = 600 ticks)
        UUID allyId = UUID.randomUUID();
        inst.addMember(allyId, "HealerAlly", null);
        assertFalse(inst.isSoloRun());
        inst.markDowned(soloId, 5000L + DungeonInstance.MULTIPLAYER_DOWNED_DURATION_TICKS);
        assertTrue(inst.isPlayerDowned(soloId));
        assertEquals(400, inst.getDownedRemainingTicks(soloId, 5200L));
        inst.clearDowned(soloId);
        assertFalse(inst.isPlayerDowned(soloId));
    }

    @Test
    void dungeonPoolDimensionJsonMatchesMinecraft2612Schema() throws IOException {
        Path dimTypePath = Path.of("src", "main", "resources", "data", "realmbridge", "dimension_type", "dungeon_pool.json");
        Path dimPath = Path.of("src", "main", "resources", "data", "realmbridge", "dimension", "dungeon_pool.json");
        if (!Files.exists(dimTypePath) || !Files.exists(dimPath)) {
            return;
        }
        JsonObject dt = GSON.fromJson(Files.readString(dimTypePath, StandardCharsets.UTF_8), JsonObject.class);
        assertTrue(dt.get("has_fixed_time").getAsBoolean());
        assertTrue(dt.get("has_skylight").getAsBoolean());
        assertFalse(dt.get("has_ceiling").getAsBoolean());
        assertFalse(dt.get("has_ender_dragon_fight").getAsBoolean());
        assertEquals(0, dt.get("min_y").getAsInt() % 16);
        assertEquals(0, dt.get("height").getAsInt() % 16);
        assertEquals(0, dt.get("monster_spawn_light_level").getAsInt());
        assertEquals(0, dt.get("monster_spawn_block_light_limit").getAsInt());
        assertTrue(dt.has("infiniburn"));
        assertTrue(dt.has("ambient_light"));

        JsonObject dim = GSON.fromJson(Files.readString(dimPath, StandardCharsets.UTF_8), JsonObject.class);
        assertEquals("realmbridge:dungeon_pool", dim.get("type").getAsString());
        JsonObject gen = dim.getAsJsonObject("generator");
        assertEquals("minecraft:flat", gen.get("type").getAsString());
        assertEquals(0, gen.getAsJsonObject("settings").getAsJsonArray("layers").size());
    }
}
