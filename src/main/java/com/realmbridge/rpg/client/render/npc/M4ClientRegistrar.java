package com.realmbridge.rpg.client.render.npc;

import com.realmbridge.rpg.client.screen.npc.NpcDialogueShopScreen;
import com.realmbridge.rpg.client.screen.quest.QuestLogScreen;
import com.realmbridge.rpg.common.network.m4.ClientM4State;
import com.realmbridge.rpg.common.network.m4.S2C_M4ClientActionPacket;
import com.realmbridge.rpg.common.network.m4.S2C_OpenNpcDialoguePacket;
import com.realmbridge.rpg.server.world.M4ModuleRegistrar;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Single client-side registrar for M4 entity renderer, NPC dialogue/shop UI, and Quest Log (J) screen.
 *
 * {@code @m0-engine} wires this in {@code RpgModClient}:
 * 1) {@code M4ClientRegistrar.registerModBus(modEventBus);}
 * 2) {@code M4ClientRegistrar.registerGameBus(NeoForge.EVENT_BUS);}
 * 3) {@code M4ClientRegistrar.setExternalScreenOpener(RpgScreenOpener::open);}
 * 4) {@code RpgScreenOpener.register("quest_log", M4ClientRegistrar::openQuestLogScreen);}
 * 5) {@code RpgScreenOpener.register("npc_dialogue", M4ClientRegistrar::openNpcDialogueScreen);}
 */
public final class M4ClientRegistrar {
    private static volatile Consumer<String> externalScreenOpener = null;

    private M4ClientRegistrar() {}

    public static void registerModBus(IEventBus modEventBus) {
        modEventBus.addListener(M4ClientRegistrar::onRegisterRenderers);
    }

    public static void registerGameBus(IEventBus gameEventBus) {
        ClientM4State.setDialogueOpenListener(M4ClientRegistrar::handleOpenDialogue);
        ClientM4State.setClientActionListener(M4ClientRegistrar::handleClientAction);
        gameEventBus.addListener(M4ClientRegistrar::onLoggingOut);
    }

    /**
     * Bridges NPC service buttons ("forge", "class_skill", "party_dungeon") to M1's {@code RpgScreenOpener}.
     */
    public static void setExternalScreenOpener(Consumer<String> opener) {
        externalScreenOpener = opener;
    }

    public static void openQuestLogScreen() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new QuestLogScreen(QuestLogScreen.Tab.MAIN));
    }

    public static void openWaystoneScreen() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new QuestLogScreen(QuestLogScreen.Tab.WAYSTONES));
    }

    public static void openNpcDialogueScreen() {
        S2C_OpenNpcDialoguePacket active = ClientM4State.getActiveDialogue();
        if (active != null) {
            Minecraft.getInstance().setScreen(new NpcDialogueShopScreen(active));
        }
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(M4ModuleRegistrar.RPG_NPC.get(), RpgNpcRenderer::new);
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientM4State.clear();
    }

    private static void handleOpenDialogue(S2C_OpenNpcDialoguePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof NpcDialogueShopScreen current && current.getNpcId().equals(packet.npcId())) {
            current.applyPacketUpdate(packet);
        } else {
            mc.setScreen(new NpcDialogueShopScreen(packet));
        }
    }

    private static void handleClientAction(String action, String target) {
        Minecraft mc = Minecraft.getInstance();
        if (S2C_M4ClientActionPacket.ACTION_CLOSE_SCREEN.equals(action)) {
            if (mc.screen instanceof NpcDialogueShopScreen) {
                mc.setScreen(null);
            }
            return;
        }
        if (S2C_M4ClientActionPacket.ACTION_OPEN_WAYSTONES.equals(action)) {
            openWaystoneScreen();
            return;
        }
        if (S2C_M4ClientActionPacket.ACTION_OPEN_SCREEN.equals(action)) {
            Consumer<String> opener = externalScreenOpener;
            if (opener != null && target != null && !target.isBlank()) {
                opener.accept(target);
            }
        }
    }
}
