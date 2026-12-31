package com.realmbridge.rpg.client.item;

import com.mojang.serialization.MapCodec;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * MC 26.1.2 Item Model RangeSelect property {@code realmbridge:enhance_level} returning 0.0..15.0
 * from {@link RpgDataComponents#EQUIPMENT_DATA}, powering +5/+10/+15 glowing overlay layers (docs/08 §4.1).
 */
public record EnhanceLevelItemProperty() implements RangeSelectItemModelProperty {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "enhance_level");
    public static final MapCodec<EnhanceLevelItemProperty> MAP_CODEC =
        MapCodec.unit(new EnhanceLevelItemProperty());

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        RpgEquipmentData data = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        return data == null ? 0.0F : (float) data.enhanceLevel();
    }

    @Override
    public MapCodec<? extends RangeSelectItemModelProperty> type() {
        return MAP_CODEC;
    }
}
