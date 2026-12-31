package com.realmbridge.rpg.client.screen.dungeon;

import com.realmbridge.rpg.common.network.m3.ClientM3State;
import com.realmbridge.rpg.common.network.m3.S2C_DungeonResultPacket;
import net.minecraft.client.Minecraft;

/**
 * Client-side M3 UI entrypoint for {@code @m0-engine} integration inside {@code RpgModClient}.
 * Binds automatic {@link DungeonClearScreen} popup on {@link S2C_DungeonResultPacket} receipt
 * and exposes screen-opener methods for the {@code O} key / NPC Dungeon Quartermaster.
 */
public final class M3ClientRegistrar {
    private M3ClientRegistrar() {}

    public static void registerClient() {
        ClientM3State.setOnDungeonResultCallback(M3ClientRegistrar::openDungeonClearScreen);
    }

    public static void openPartyDungeonScreen() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.setScreen(new PartyDungeonScreen()));
    }

    public static void openDungeonClearScreen(S2C_DungeonResultPacket result) {
        if (result == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.setScreen(new DungeonClearScreen(result)));
    }
}
