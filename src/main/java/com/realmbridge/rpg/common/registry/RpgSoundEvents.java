package com.realmbridge.rpg.common.registry;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Core RPG sound event registry.
 */
public final class RpgSoundEvents {
    private RpgSoundEvents() {}

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
        DeferredRegister.create(Registries.SOUND_EVENT, RpgMod.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> COMBAT_BASIC_SWING = register("combat.basic_swing");
    public static final DeferredHolder<SoundEvent, SoundEvent> COMBAT_DODGE = register("combat.dodge");
    public static final DeferredHolder<SoundEvent, SoundEvent> COMBAT_PERFECT_DODGE = register("combat.perfect_dodge");
    public static final DeferredHolder<SoundEvent, SoundEvent> COMBAT_STAGGER_BREAK = register("combat.stagger_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> COMBAT_FLASK_USE = register("combat.flask_use");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKILL_HOLY_SLASH = register("skill.holy_slash");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKILL_ARCANE_CAST = register("skill.arcane_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKILL_SWORD_QI = register("skill.sword_qi");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_ALKAS_IGNITE = register("boss.alkas_ignite");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_PILLAR_SHATTER = register("boss.pillar_shatter");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String path) {
        return SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, path)
        ));
    }
}
