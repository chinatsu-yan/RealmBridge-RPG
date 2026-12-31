package com.realmbridge.rpg.common.entity.mob;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * M3 entity registry for data-driven mobs ({@link RpgMobEntity}) and Boss 3 Bagua array nodes
 * ({@link BaguaNodeEntity}). Registered via {@code M3ModuleRegistrar.registerModBus(modBus)}.
 */
public final class RpgM3Entities {
    private RpgM3Entities() {}

    public static final DeferredRegister.Entities ENTITY_TYPES = DeferredRegister.createEntities(RpgMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<RpgMobEntity>> RPG_MOB =
        ENTITY_TYPES.registerEntityType(
            "rpg_mob",
            RpgMobEntity::new,
            MobCategory.MONSTER,
            builder -> builder
                .sized(0.85F, 1.95F)
                .clientTrackingRange(10)
                .updateInterval(2)
        );

    public static final DeferredHolder<EntityType<?>, EntityType<BaguaNodeEntity>> PROP_BAGUA_NODE =
        ENTITY_TYPES.registerEntityType(
            "prop_bagua_node",
            BaguaNodeEntity::new,
            MobCategory.MISC,
            builder -> builder
                .sized(1.4F, 1.2F)
                .fireImmune()
                .clientTrackingRange(10)
                .updateInterval(2)
        );

    public static void onRegisterAttributes(EntityAttributeCreationEvent event) {
        event.put(RPG_MOB.get(), RpgMobEntity.createAttributes().build());
        event.put(PROP_BAGUA_NODE.get(), BaguaNodeEntity.createAttributes().build());
    }
}
