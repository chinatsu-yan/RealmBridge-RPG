package com.realmbridge.rpg.common.network.m2;

import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.server.clazz.ClassProgressionService;
import com.realmbridge.rpg.server.item.AccessorySlotService;
import com.realmbridge.rpg.server.item.ForgeAlchemyService;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers all M2 C2S and S2C strongly-typed {@code CustomPacketPayload} handlers.
 * Designed for a 1-line call from {@code RpgNetwork#onRegisterPayloadHandlers(RegisterPayloadHandlersEvent)}.
 */
public final class M2NetworkRegistrar {
    private M2NetworkRegistrar() {}

    public static void register(PayloadRegistrar registrar) {
        // C2S: Class progression, talents, and respec
        registrar.playToServer(
            C2S_SelectClassPacket.TYPE,
            C2S_SelectClassPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer player)) {
                    return;
                }
                ClassProgressionService svc = ClassProgressionService.getInstance();
                ClassProgressionService.ActionResult res = switch (payload.action()) {
                    case SELECT_ARCHETYPE -> svc.handleSelectArchetype(player, payload.targetId());
                    case SELECT_BRANCH -> svc.handleSelectBranch(player, payload.targetId());
                    case SELECT_SPECIALIZATION -> svc.handleSelectSpecialization(player, payload.targetId());
                    case UNLOCK_TALENT -> svc.handleUnlockTalent(player, payload.targetId());
                    case RESPEC_TALENTS -> svc.handleRespec(player, ClassProgressionService.RespecMode.TALENTS_ONLY);
                    case RESPEC_SPECIALIZATION -> svc.handleRespec(player, ClassProgressionService.RespecMode.SPECIALIZATION);
                    case RESPEC_BRANCH -> svc.handleRespec(player, ClassProgressionService.RespecMode.BRANCH);
                };
                // Notify client UI banner via S2C_ForgeResultPacket channel with CLASS_ACTION tag
                RpgNetwork.sendToPlayer(player, new S2C_ForgeResultPacket(
                    "CLASS_" + payload.action().name(),
                    res.success(),
                    res.messageKey(),
                    res.detail(),
                    0, 0, -1, List.of(), 0L, 1
                ));
            })
        );

        // C2S: 4-slot RPG accessory equip/unequip & loot overflow claim
        registrar.playToServer(
            C2S_EquipAccessoryPacket.TYPE,
            C2S_EquipAccessoryPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer player)) {
                    return;
                }
                AccessorySlotService svc = AccessorySlotService.getInstance();
                AccessorySlotService.SlotActionResult res = switch (payload.action()) {
                    case EQUIP_FROM_INVENTORY -> svc.equipFromInventory(player, payload.sourceSlot(), payload.accessorySlot());
                    case UNEQUIP_TO_INVENTORY -> svc.unequipToInventory(player, payload.accessorySlot());
                    case CLAIM_OVERFLOW_ONE -> svc.claimOverflowOne(player, payload.sourceSlot());
                    case CLAIM_OVERFLOW_ALL -> svc.claimAllOverflow(player);
                };
                RpgNetwork.sendToPlayer(player, new S2C_ForgeResultPacket(
                    "ACCESSORY_" + payload.action().name(),
                    res.success(),
                    res.messageKey(),
                    String.valueOf(res.countMoved()),
                    0, 0, payload.accessorySlot(), List.of(), 0L, res.countMoved()
                ));
            })
        );

        // C2S: 4-tab Forge / Alchemy Pavilion operations
        registrar.playToServer(
            C2S_ForgeActionPacket.TYPE,
            C2S_ForgeActionPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer player)) {
                    return;
                }
                ForgeAlchemyService svc = ForgeAlchemyService.getInstance();
                switch (payload.action()) {
                    case ENHANCE -> svc.handleEnhance(player, payload.primarySlot());
                    case INHERIT -> svc.handleInherit(player, payload.primarySlot(), payload.secondarySlot());
                    case REFORGE_PREVIEW -> svc.handleReforgePreview(player, payload.primarySlot(), payload.auxIndex());
                    case REFORGE_CONFIRM_REPLACE -> svc.handleReforgeConfirm(player, true);
                    case REFORGE_CONFIRM_KEEP -> svc.handleReforgeConfirm(player, false);
                    case SOCKET_GEM -> svc.handleSocketGem(player, payload.primarySlot(), payload.secondarySlot(), payload.auxIndex());
                    case UNSOCKET_GEM -> svc.handleUnsocketGem(player, payload.primarySlot(), payload.auxIndex());
                    case SYNTHESIZE_GEM -> svc.handleSynthesizeGem(player, payload.stringParam());
                    case BATCH_SALVAGE -> svc.handleBatchSalvage(player, payload.stringParam());
                }
            })
        );

        // S2C: Forge / class / accessory feedback & reforge preview affixes
        registrar.playToClient(
            S2C_ForgeResultPacket.TYPE,
            S2C_ForgeResultPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> M2ClientState.handleForgeResult(payload))
        );

        // S2C: Compact M2 datapack catalog sync (dedicated-server multiplayer parity)
        registrar.playToClient(
            S2C_M2CatalogSyncPacket.TYPE,
            S2C_M2CatalogSyncPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> M2ClientState.handleCatalogSync(payload))
        );
    }
}
