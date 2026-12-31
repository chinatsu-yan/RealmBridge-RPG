package com.realmbridge.rpg.server.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.realmbridge.rpg.RpgMod;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * World-level persistent marker recording whether the zero-config Starwave Nexus sample world
 * has already been generated, preventing repeated overwrites on subsequent logins/restarts.
 */
public final class SampleWorldData extends SavedData {
    public static final Identifier DATA_ID =
        Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "sample_world_state");

    public static final Codec<SampleWorldData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
        Codec.BOOL.optionalFieldOf("generated", false).forGetter(SampleWorldData::isGenerated),
        Codec.INT.optionalFieldOf("hub_x", 0).forGetter(d -> d.hubOrigin.getX()),
        Codec.INT.optionalFieldOf("hub_y", 64).forGetter(d -> d.hubOrigin.getY()),
        Codec.INT.optionalFieldOf("hub_z", 0).forGetter(d -> d.hubOrigin.getZ()),
        Codec.LONG.optionalFieldOf("generated_at_tick", 0L).forGetter(SampleWorldData::getGeneratedAtTick),
        Codec.STRING.listOf().optionalFieldOf("spawned_npcs", List.of()).forGetter(SampleWorldData::getSpawnedNpcIds)
    ).apply(inst, SampleWorldData::new));

    public static final SavedDataType<SampleWorldData> TYPE =
        new SavedDataType<>(DATA_ID, SampleWorldData::new, CODEC);

    private boolean generated;
    private BlockPos hubOrigin;
    private long generatedAtTick;
    private final Set<String> spawnedNpcIds;

    public SampleWorldData() {
        this(false, 0, 64, 0, 0L, List.of());
    }

    private SampleWorldData(
        boolean generated,
        int hubX,
        int hubY,
        int hubZ,
        long generatedAtTick,
        List<String> spawnedNpcs
    ) {
        this.generated = generated;
        this.hubOrigin = new BlockPos(hubX, hubY, hubZ);
        this.generatedAtTick = generatedAtTick;
        this.spawnedNpcIds = new LinkedHashSet<>(spawnedNpcs == null ? List.of() : spawnedNpcs);
    }

    public static SampleWorldData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean isGenerated() {
        return this.generated;
    }

    public BlockPos getHubOrigin() {
        return this.hubOrigin;
    }

    public long getGeneratedAtTick() {
        return this.generatedAtTick;
    }

    public List<String> getSpawnedNpcIds() {
        return new ArrayList<>(this.spawnedNpcIds);
    }

    public boolean hasSpawnedNpc(String npcId) {
        return this.spawnedNpcIds.contains(npcId);
    }

    public void markGenerated(BlockPos origin, long tick) {
        this.generated = true;
        this.hubOrigin = origin.immutable();
        this.generatedAtTick = tick;
        this.setDirty();
    }

    public void markNpcSpawned(String npcId) {
        if (npcId != null && !npcId.isBlank() && this.spawnedNpcIds.add(npcId)) {
            this.setDirty();
        }
    }

    public void clearSpawnedNpcs() {
        this.spawnedNpcIds.clear();
        this.setDirty();
    }
}
