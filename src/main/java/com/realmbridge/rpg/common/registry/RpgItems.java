package com.realmbridge.rpg.common.registry;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Data-driven generic RPG item archetypes (docs/08 §4.1: zero-class-explosion via DataComponents.ITEM_MODEL
 * + RpgDataComponents.EQUIPMENT_DATA).
 */
public final class RpgItems {
    private RpgItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RpgMod.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RpgMod.MOD_ID);

    public static final DeferredItem<Item> RPG_WEAPON =
        ITEMS.registerSimpleItem("rpg_weapon", props -> props.stacksTo(1));
    public static final DeferredItem<Item> RPG_OFFHAND =
        ITEMS.registerSimpleItem("rpg_offhand", props -> props.stacksTo(1));
    public static final DeferredItem<Item> RPG_ARMOR =
        ITEMS.registerSimpleItem("rpg_armor", props -> props.stacksTo(1));
    public static final DeferredItem<Item> RPG_ACCESSORY =
        ITEMS.registerSimpleItem("rpg_accessory", props -> props.stacksTo(1));
    public static final DeferredItem<Item> RPG_RELIC =
        ITEMS.registerSimpleItem("rpg_relic", props -> props.stacksTo(1));
    public static final DeferredItem<Item> RPG_GEM =
        ITEMS.registerSimpleItem("rpg_gem", props -> props.stacksTo(16));
    public static final DeferredItem<Item> RPG_MATERIAL =
        ITEMS.registerSimpleItem("rpg_material", props -> props.stacksTo(64));
    public static final DeferredItem<Item> RPG_CONSUMABLE =
        ITEMS.registerSimpleItem("rpg_consumable", props -> props.stacksTo(16));
    public static final DeferredItem<Item> RPG_QUEST_ITEM =
        ITEMS.registerSimpleItem("rpg_quest_item", props -> props.stacksTo(64));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> RPG_TAB =
        CREATIVE_TABS.register("rpg_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + RpgMod.MOD_ID))
            .icon(() -> RPG_WEAPON.get().getDefaultInstance())
            .displayItems((params, output) -> {
                output.accept(RPG_WEAPON.get());
                output.accept(RPG_OFFHAND.get());
                output.accept(RPG_ARMOR.get());
                output.accept(RPG_ACCESSORY.get());
                output.accept(RPG_RELIC.get());
                output.accept(RPG_GEM.get());
                output.accept(RPG_MATERIAL.get());
                output.accept(RPG_CONSUMABLE.get());
            })
            .build());
}
