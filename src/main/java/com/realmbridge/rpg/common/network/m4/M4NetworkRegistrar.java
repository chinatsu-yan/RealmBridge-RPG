package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.server.world.NpcDialogueService;
import com.realmbridge.rpg.server.world.QuestManager;
import com.realmbridge.rpg.server.world.WaystoneService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers all M4 C2S and S2C strongly-typed {@code CustomPacketPayload} handlers.
 * Invoked by {@code RpgNetwork.onRegisterPayloadHandlers} via {@code M4NetworkRegistrar.register(registrar)}.
 */
public final class M4NetworkRegistrar {
    private M4NetworkRegistrar() {}

    public static void register(PayloadRegistrar registrar) {
        // C2S: Client Intent -> Server Authoritative M4 Handlers
        registrar.playToServer(
            C2S_NpcDialogueChoicePacket.TYPE,
            C2S_NpcDialogueChoicePacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) {
                    NpcDialogueService.getInstance().handleDialogueChoice(
                        player, payload.npcId(), payload.nodeId(), payload.optionId()
                    );
                }
            })
        );

        registrar.playToServer(
            C2S_ShopBuyPacket.TYPE,
            C2S_ShopBuyPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) {
                    NpcDialogueService.getInstance().handleShopPurchase(
                        player, payload.npcId(), payload.offerId()
                    );
                }
            })
        );

        registrar.playToServer(
            C2S_QuestActionPacket.TYPE,
            C2S_QuestActionPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) {
                    switch (payload.action()) {
                        case ACCEPT -> QuestManager.getInstance().acceptQuest(player, payload.questId());
                        case COMPLETE -> QuestManager.getInstance().completeQuest(player, payload.questId());
                        case TOGGLE_PIN -> QuestManager.getInstance().togglePinQuest(player, payload.questId());
                        case ABANDON -> QuestManager.getInstance().abandonQuest(player, payload.questId());
                        case REFRESH_BOUNTIES -> WaystoneService.getInstance().restAtInnOrSpring(player);
                    }
                }
            })
        );

        registrar.playToServer(
            C2S_WaystoneTeleportPacket.TYPE,
            C2S_WaystoneTeleportPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) {
                    if (payload.recallToCity()) {
                        WaystoneService.getInstance().recallToCity(player);
                    } else {
                        WaystoneService.getInstance().teleportToWaystone(player, payload.waystoneId());
                    }
                }
            })
        );

        // S2C: Server Authoritative M4 State -> Dedicated-server-safe ClientM4State Cache
        registrar.playToClient(
            S2C_OpenNpcDialoguePacket.TYPE,
            S2C_OpenNpcDialoguePacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientM4State.handleOpenDialogue(payload))
        );

        registrar.playToClient(
            S2C_SyncQuestDataPacket.TYPE,
            S2C_SyncQuestDataPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientM4State.handleSyncQuestData(payload))
        );

        registrar.playToClient(
            S2C_M4ClientActionPacket.TYPE,
            S2C_M4ClientActionPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientM4State.handleClientAction(payload))
        );
    }
}
