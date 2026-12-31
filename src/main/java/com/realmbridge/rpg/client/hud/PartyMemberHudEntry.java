package com.realmbridge.rpg.client.hud;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Lightweight injectable data model for the left-side Party HUD panel (docs/06 §3.1).
 * M3/M4 party sync handlers can push live snapshots via {@link #setPartyMembers(List)}
 * or bind a dynamic {@link #setExternalPartyProvider(Supplier)}.
 */
public record PartyMemberHudEntry(
    UUID playerUuid,
    String displayName,
    String classId,
    int level,
    double hp,
    double maxHp,
    double shield,
    boolean downed,
    int downedRemainingTicks,
    double distanceBlocks
) {
    private static volatile List<PartyMemberHudEntry> staticMembers = List.of();
    private static volatile Supplier<List<PartyMemberHudEntry>> externalProvider = null;

    public static void setPartyMembers(List<PartyMemberHudEntry> members) {
        staticMembers = members == null ? List.of() : List.copyOf(members);
    }

    public static void setExternalPartyProvider(Supplier<List<PartyMemberHudEntry>> provider) {
        externalProvider = provider;
    }

    public static List<PartyMemberHudEntry> getActiveMembers() {
        Supplier<List<PartyMemberHudEntry>> provider = externalProvider;
        if (provider != null) {
            List<PartyMemberHudEntry> supplied = provider.get();
            if (supplied != null) {
                return supplied;
            }
        }
        return staticMembers;
    }

    public static void clear() {
        staticMembers = List.of();
    }
}
