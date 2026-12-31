package com.realmbridge.rpg.common.registry;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom NeoForge DataComponentType registry for RPG equipment and gems.
 */
public final class RpgDataComponents {
    private RpgDataComponents() {}

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RpgMod.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RpgEquipmentData>> EQUIPMENT_DATA =
        DATA_COMPONENTS.registerComponentType("equipment_data", builder -> builder
            .persistent(RpgEquipmentData.CODEC)
            .networkSynchronized(RpgEquipmentData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RpgEquipmentData.GemData>> GEM_DATA =
        DATA_COMPONENTS.registerComponentType("gem_data", builder -> builder
            .persistent(RpgEquipmentData.GemData.CODEC)
            .networkSynchronized(RpgEquipmentData.GemData.STREAM_CODEC));
}
