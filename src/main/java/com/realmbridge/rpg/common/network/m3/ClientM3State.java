package com.realmbridge.rpg.common.network.m3;

import com.realmbridge.rpg.server.party.PartyModels;
import java.util.List;
import java.util.function.Consumer;

/**
 * Pure static client state cache for M3 Party & Dungeon UI / HUD.
 * Strictly zero {@code net.minecraft.client.*} imports so it is 100% dedicated-server safe
 * when referenced from {@link M3NetworkRegistrar}.
 */
public final class ClientM3State {
    private static volatile S2C_PartySyncPacket latestPartySync = new S2C_PartySyncPacket(
        PartyModels.PartySnapshot.EMPTY,
        List.of(),
        List.of(),
        false,
        "",
        "normal",
        0,
        0,
        0
    );
    private static volatile S2C_DungeonResultPacket latestDungeonResult = null;
    private static volatile Consumer<S2C_DungeonResultPacket> onDungeonResultCallback = null;

    private ClientM3State() {}

    public static void handlePartySync(S2C_PartySyncPacket packet) {
        if (packet != null) {
            latestPartySync = packet;
        }
    }

    public static void handleDungeonResult(S2C_DungeonResultPacket packet) {
        if (packet != null) {
            latestDungeonResult = packet;
            Consumer<S2C_DungeonResultPacket> cb = onDungeonResultCallback;
            if (cb != null) {
                cb.accept(packet);
            }
        }
    }

    public static void setOnDungeonResultCallback(Consumer<S2C_DungeonResultPacket> callback) {
        onDungeonResultCallback = callback;
    }

    public static S2C_PartySyncPacket getPartySync() {
        return latestPartySync;
    }

    public static PartyModels.PartySnapshot getParty() {
        return latestPartySync.party();
    }

    public static List<PartyModels.PartyMemberSnapshot> getPartyMembers() {
        return latestPartySync.party().members();
    }

    public static List<PartyModels.PendingInviteSnapshot> getPendingInvites() {
        return latestPartySync.pendingInvites();
    }

    public static List<PartyModels.RecruitmentEntry> getRecruitmentBoard() {
        return latestPartySync.recruitmentBoard();
    }

    public static boolean isInDungeon() {
        return latestPartySync.inDungeon();
    }

    public static S2C_DungeonResultPacket getLatestDungeonResult() {
        return latestDungeonResult;
    }

    public static void clear() {
        latestPartySync = new S2C_PartySyncPacket(
            PartyModels.PartySnapshot.EMPTY, List.of(), List.of(), false, "", "normal", 0, 0, 0
        );
        latestDungeonResult = null;
    }
}
