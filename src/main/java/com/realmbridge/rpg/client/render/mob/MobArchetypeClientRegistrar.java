package com.realmbridge.rpg.client.render.mob;

import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.AgileSmallModel;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.FloatingConstructModel;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.HumanoidFighterModel;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.QuadrupedBeastModel;
import java.util.function.Supplier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Clean 2-line client registration facade for all 4 V1 Mob Archetypes and the unified
 * {@link RpgMobArchetypeRenderer}. Designed for zero-friction binding in {@code RpgModClient}.
 *
 * <pre>{@code
 * // In RpgModClient.onRegisterLayerDefinitions:
 * MobArchetypeClientRegistrar.registerLayerDefinitions(event);
 *
 * // In RpgModClient.onRegisterRenderers:
 * MobArchetypeClientRegistrar.registerMobRenderer(event, RpgEntities.RPG_MOB.get(), (mob, state, pt) -> {
 *     state.applyMobIdentity(mob.getMobId(), mob.getArchetypeId(), mob.getTier(), mob.isStaggered());
 * });
 * }</pre>
 */
public final class MobArchetypeClientRegistrar {
    private MobArchetypeClientRegistrar() {}

    /** Registers all 4 V1 mob archetype {@code LayerDefinition}s (32px/block UV 128x128 -> 256x256 PNG). */
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(AgileSmallModel.LAYER_LOCATION, AgileSmallModel::createBodyLayer);
        event.registerLayerDefinition(QuadrupedBeastModel.LAYER_LOCATION, QuadrupedBeastModel::createBodyLayer);
        event.registerLayerDefinition(HumanoidFighterModel.LAYER_LOCATION, HumanoidFighterModel::createBodyLayer);
        event.registerLayerDefinition(FloatingConstructModel.LAYER_LOCATION, FloatingConstructModel::createBodyLayer);
    }

    /**
     * Binds {@link RpgMobArchetypeRenderer} to an entity type whose class implements
     * {@link MobRenderDataProvider}.
     */
    public static <T extends Mob> void registerMobRenderer(
        EntityRenderersEvent.RegisterRenderers event,
        EntityType<T> entityType
    ) {
        event.registerEntityRenderer(entityType, RpgMobArchetypeRenderer::new);
    }

    /**
     * Binds {@link RpgMobArchetypeRenderer} to any {@link Mob} entity type using an explicit
     * extractor lambda (zero hard coupling required on the entity class).
     */
    public static <T extends Mob> void registerMobRenderer(
        EntityRenderersEvent.RegisterRenderers event,
        EntityType<T> entityType,
        RpgMobArchetypeRenderer.MobRenderStateExtractor<T> extractor
    ) {
        event.registerEntityRenderer(entityType, ctx -> new RpgMobArchetypeRenderer<>(ctx, extractor));
    }

    /** One-call ModBus registration helper when entity implements {@link MobRenderDataProvider}. */
    public static <T extends Mob> void registerModBus(IEventBus modBus, Supplier<EntityType<T>> entityTypeSupplier) {
        modBus.addListener(MobArchetypeClientRegistrar::registerLayerDefinitions);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
            registerMobRenderer(event, entityTypeSupplier.get())
        );
    }

    /** One-call ModBus registration helper with custom extractor lambda. */
    public static <T extends Mob> void registerModBus(
        IEventBus modBus,
        Supplier<EntityType<T>> entityTypeSupplier,
        RpgMobArchetypeRenderer.MobRenderStateExtractor<T> extractor
    ) {
        modBus.addListener(MobArchetypeClientRegistrar::registerLayerDefinitions);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
            registerMobRenderer(event, entityTypeSupplier.get(), extractor)
        );
    }
}
