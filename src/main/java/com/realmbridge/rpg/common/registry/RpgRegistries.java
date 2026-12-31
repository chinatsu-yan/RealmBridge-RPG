package com.realmbridge.rpg.common.registry;

import net.neoforged.bus.api.IEventBus;

/**
 * Central bootstrap for all RealmBridge RPG DeferredRegisters.
 */
public final class RpgRegistries {
    private RpgRegistries() {}

    public static void registerAll(IEventBus modEventBus) {
        RpgDataComponents.DATA_COMPONENTS.register(modEventBus);
        RpgAttachments.ATTACHMENTS.register(modEventBus);
        RpgItems.ITEMS.register(modEventBus);
        RpgItems.CREATIVE_TABS.register(modEventBus);
        RpgEntities.ENTITY_TYPES.register(modEventBus);
        RpgSoundEvents.SOUND_EVENTS.register(modEventBus);
        RpgParticleTypes.PARTICLE_TYPES.register(modEventBus);
        modEventBus.addListener(RpgEntities::onRegisterAttributes);
    }
}
