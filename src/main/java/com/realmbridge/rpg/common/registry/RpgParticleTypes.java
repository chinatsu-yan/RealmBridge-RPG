package com.realmbridge.rpg.common.registry;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom particle registry aligned 1:1 with @assets-pack's 11 particles/*.json definitions (#10).
 */
public final class RpgParticleTypes {
    private RpgParticleTypes() {}

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
        DeferredRegister.create(Registries.PARTICLE_TYPE, RpgMod.MOD_ID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> RPG_VFX = registerSimple("rpg_vfx");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BLACK_FLAME_SPARK = registerSimple("black_flame_spark");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HOLY_STARBURST = registerSimple("holy_starburst");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FROST_SHARD = registerSimple("frost_shard");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> LIGHTNING_ARC = registerSimple("lightning_arc");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> INK_SWORD_DROP = registerSimple("ink_sword_drop");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> AZURE_LOTUS_PETAL = registerSimple("azure_lotus_petal");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PILLFIRE_MIST = registerSimple("pillfire_mist");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BLOOD_SPEAR_SPARK = registerSimple("blood_spear_spark");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PERFECT_DODGE_FLASH = registerSimple("perfect_dodge_flash");
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> TALISMAN_SEAL = registerSimple("talisman_seal");

    private static DeferredHolder<ParticleType<?>, SimpleParticleType> registerSimple(String id) {
        return PARTICLE_TYPES.register(id, () -> new SimpleParticleType(true));
    }
}
