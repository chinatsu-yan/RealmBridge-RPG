package com.realmbridge.rpg.common.registry;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.entity.BossAlkasEntity;
import com.realmbridge.rpg.common.entity.BossMingyanEntity;
import com.realmbridge.rpg.common.entity.BossXuanxiaoEntity;
import com.realmbridge.rpg.common.entity.FlyingSwordProjEntity;
import com.realmbridge.rpg.common.entity.HolyFlamePillarEntity;
import com.realmbridge.rpg.common.entity.TaixuSteleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * RPG custom Boss, Prop &amp; Projectile entity registry (all 3 V1 Bosses + dungeon props/projectiles).
 * Note: {@code rpg_mob} and {@code prop_bagua_node} are registered in {@code RpgM3Entities}; {@code rpg_npc} in {@code M4ModuleRegistrar}.
 */
public final class RpgEntities {
    private RpgEntities() {}

    public static final DeferredRegister.Entities ENTITY_TYPES = DeferredRegister.createEntities(RpgMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<BossAlkasEntity>> BOSS_ALKAS =
        ENTITY_TYPES.registerEntityType(
            "boss_alkas",
            BossAlkasEntity::new,
            MobCategory.MONSTER,
            builder -> builder
                .sized(1.5F, 3.8F)
                .fireImmune()
                .clientTrackingRange(12)
                .updateInterval(2)
        );

    public static final DeferredHolder<EntityType<?>, EntityType<HolyFlamePillarEntity>> PROP_HOLY_FLAME_PILLAR =
        ENTITY_TYPES.registerEntityType(
            "prop_holy_flame_pillar",
            HolyFlamePillarEntity::new,
            MobCategory.MISC,
            builder -> builder
                .sized(1.1F, 2.9F)
                .fireImmune()
                .clientTrackingRange(10)
                .updateInterval(3)
        );

    public static final DeferredHolder<EntityType<?>, EntityType<BossMingyanEntity>> BOSS_MINGYAN =
        ENTITY_TYPES.registerEntityType(
            "boss_mingyan",
            BossMingyanEntity::new,
            MobCategory.MONSTER,
            builder -> builder
                .sized(2.4F, 4.4F)
                .fireImmune()
                .clientTrackingRange(14)
                .updateInterval(2)
        );

    public static final DeferredHolder<EntityType<?>, EntityType<BossXuanxiaoEntity>> BOSS_XUANXIAO =
        ENTITY_TYPES.registerEntityType(
            "boss_xuanxiao",
            BossXuanxiaoEntity::new,
            MobCategory.MONSTER,
            builder -> builder
                .sized(1.3F, 4.0F)
                .fireImmune()
                .clientTrackingRange(14)
                .updateInterval(2)
        );

    public static final DeferredHolder<EntityType<?>, EntityType<TaixuSteleEntity>> PROP_TAIXU_STELE =
        ENTITY_TYPES.registerEntityType(
            "prop_taixu_stele",
            TaixuSteleEntity::new,
            MobCategory.MISC,
            builder -> builder
                .sized(1.1F, 2.7F)
                .fireImmune()
                .clientTrackingRange(10)
                .updateInterval(3)
        );

    public static final DeferredHolder<EntityType<?>, EntityType<FlyingSwordProjEntity>> PROJ_FLYING_SWORD =
        ENTITY_TYPES.registerEntityType(
            "proj_flying_sword",
            FlyingSwordProjEntity::new,
            MobCategory.MISC,
            builder -> builder
                .sized(0.75F, 0.75F)
                .fireImmune()
                .clientTrackingRange(10)
                .updateInterval(2)
        );

    public static void onRegisterAttributes(EntityAttributeCreationEvent event) {
        event.put(BOSS_ALKAS.get(), BossAlkasEntity.createAttributes().build());
        event.put(PROP_HOLY_FLAME_PILLAR.get(), HolyFlamePillarEntity.createAttributes().build());
        event.put(BOSS_MINGYAN.get(), BossMingyanEntity.createAttributes().build());
        event.put(BOSS_XUANXIAO.get(), BossXuanxiaoEntity.createAttributes().build());
        event.put(PROP_TAIXU_STELE.get(), TaixuSteleEntity.createAttributes().build());
        event.put(PROJ_FLYING_SWORD.get(), FlyingSwordProjEntity.createAttributes().build());
    }
}
