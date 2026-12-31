package com.realmbridge.rpg.client;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.hud.M1ClientRegistrar;
import com.realmbridge.rpg.client.hud.PartyMemberHudEntry;
import com.realmbridge.rpg.client.input.RpgScreenOpener;
import com.realmbridge.rpg.client.item.EnhanceLevelItemProperty;
import com.realmbridge.rpg.client.render.entity.BaguaNodeRenderer;
import com.realmbridge.rpg.client.render.entity.BossAlkasRenderer;
import com.realmbridge.rpg.client.render.entity.BossMingyanRenderer;
import com.realmbridge.rpg.client.render.entity.BossXuanxiaoRenderer;
import com.realmbridge.rpg.client.render.entity.FlyingSwordProjRenderer;
import com.realmbridge.rpg.client.render.entity.HolyFlamePillarRenderer;
import com.realmbridge.rpg.client.render.entity.TaixuSteleRenderer;
import com.realmbridge.rpg.client.render.mob.MobArchetypeClientRegistrar;
import com.realmbridge.rpg.client.render.model.BaguaNodeModel;
import com.realmbridge.rpg.client.render.model.BossAlkasModel;
import com.realmbridge.rpg.client.render.model.BossMingyanModel;
import com.realmbridge.rpg.client.render.model.BossXuanxiaoModel;
import com.realmbridge.rpg.client.render.model.FlyingSwordProjModel;
import com.realmbridge.rpg.client.render.model.HolyFlamePillarModel;
import com.realmbridge.rpg.client.render.model.TaixuSteleModel;
import com.realmbridge.rpg.client.render.npc.M4ClientRegistrar;
import com.realmbridge.rpg.client.screen.character.M2ClientRegistrar;
import com.realmbridge.rpg.client.screen.dungeon.M3ClientRegistrar;
import com.realmbridge.rpg.common.entity.mob.RpgM3Entities;
import com.realmbridge.rpg.common.network.m3.ClientM3State;
import com.realmbridge.rpg.common.registry.RpgEntities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only entrypoint registering MC 26.1.2 entity layers, renderers, custom item model properties,
 * and Wave 2 client modules (M1 HUD/Input/Telegraph/VFX/Particles, M2/M3/M4 screens & mob renderers).
 */
@Mod(value = RpgMod.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = RpgMod.MOD_ID, value = Dist.CLIENT)
public class RpgModClient {
    public RpgModClient(IEventBus modEventBus, ModContainer container) {
        M1ClientRegistrar.registerModBus(modEventBus);
        M1ClientRegistrar.registerGameBus(NeoForge.EVENT_BUS);

        M2ClientRegistrar.registerGameBus(NeoForge.EVENT_BUS);
        RpgScreenOpener.register(RpgScreenOpener.KEY_CHARACTER, M2ClientRegistrar::openCharacterScreen);
        RpgScreenOpener.register(RpgScreenOpener.KEY_CLASS_SKILL, M2ClientRegistrar::openClassSkillTreeScreen);
        RpgScreenOpener.register(RpgScreenOpener.KEY_FORGE, M2ClientRegistrar::openForgeAlchemyScreen);

        M4ClientRegistrar.registerModBus(modEventBus);
        M4ClientRegistrar.registerGameBus(NeoForge.EVENT_BUS);
        M4ClientRegistrar.setExternalScreenOpener(RpgScreenOpener::open);
        RpgScreenOpener.register(RpgScreenOpener.KEY_QUEST_LOG, M4ClientRegistrar::openQuestLogScreen);
        RpgScreenOpener.register(RpgScreenOpener.KEY_NPC_DIALOGUE, M4ClientRegistrar::openNpcDialogueScreen);

        M3ClientRegistrar.registerClient();
        RpgScreenOpener.register(RpgScreenOpener.KEY_PARTY_DUNGEON, M3ClientRegistrar::openPartyDungeonScreen);
        PartyMemberHudEntry.setExternalPartyProvider(() -> {
            var members = ClientM3State.getPartyMembers();
            if (members == null || members.isEmpty()) {
                return List.of();
            }
            var mc = Minecraft.getInstance();
            var selfUuid = mc.player != null ? mc.player.getUUID() : null;
            List<PartyMemberHudEntry> entries = new ArrayList<>(members.size());
            for (var m : members) {
                if (selfUuid != null && selfUuid.equals(m.playerUuid())) {
                    continue;
                }
                entries.add(new PartyMemberHudEntry(
                    m.playerUuid(),
                    m.playerName(),
                    m.branchId(),
                    m.level(),
                    m.hp(),
                    m.maxHp(),
                    m.shield(),
                    m.downed(),
                    m.downedRemainingTicks(),
                    0.0
                ));
            }
            return entries;
        });

        RpgMod.LOGGER.info("RealmBridge RPG client module initialized.");
    }

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BossAlkasModel.LAYER_LOCATION, BossAlkasModel::createBodyLayer);
        event.registerLayerDefinition(HolyFlamePillarModel.LAYER_LOCATION, HolyFlamePillarModel::createBodyLayer);
        event.registerLayerDefinition(BossMingyanModel.LAYER_LOCATION, BossMingyanModel::createBodyLayer);
        event.registerLayerDefinition(BossXuanxiaoModel.LAYER_LOCATION, BossXuanxiaoModel::createBodyLayer);
        event.registerLayerDefinition(BaguaNodeModel.LAYER_LOCATION, BaguaNodeModel::createBodyLayer);
        event.registerLayerDefinition(TaixuSteleModel.LAYER_LOCATION, TaixuSteleModel::createBodyLayer);
        event.registerLayerDefinition(FlyingSwordProjModel.LAYER_LOCATION, FlyingSwordProjModel::createBodyLayer);
        MobArchetypeClientRegistrar.registerLayerDefinitions(event);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RpgEntities.BOSS_ALKAS.get(), BossAlkasRenderer::new);
        event.registerEntityRenderer(RpgEntities.PROP_HOLY_FLAME_PILLAR.get(), HolyFlamePillarRenderer::new);
        event.registerEntityRenderer(RpgEntities.BOSS_MINGYAN.get(), BossMingyanRenderer::new);
        event.registerEntityRenderer(RpgEntities.BOSS_XUANXIAO.get(), BossXuanxiaoRenderer::new);
        event.registerEntityRenderer(RpgEntities.PROP_TAIXU_STELE.get(), TaixuSteleRenderer::new);
        event.registerEntityRenderer(RpgEntities.PROJ_FLYING_SWORD.get(), FlyingSwordProjRenderer::new);
        event.registerEntityRenderer(RpgM3Entities.PROP_BAGUA_NODE.get(), BaguaNodeRenderer::new);
        MobArchetypeClientRegistrar.registerMobRenderer(event, RpgM3Entities.RPG_MOB.get(), (mob, state, pt) -> {
            state.applyMobIdentity(mob.getMobId(), mob.getArchetypeId(), mob.getTier(), mob.isStaggered());
            if (mob.getAttackAnimTick() > 0) {
                state.attackAnimProgress = Mth.clamp(1.0F - (mob.getAttackAnimTick() - pt) / 10.0F, 0.0F, 1.0F);
            }
        });
    }

    @SubscribeEvent
    public static void onRegisterRangeSelectItemModelProperties(RegisterRangeSelectItemModelPropertyEvent event) {
        event.register(EnhanceLevelItemProperty.ID, EnhanceLevelItemProperty.MAP_CODEC);
    }
}
