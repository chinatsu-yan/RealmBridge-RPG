package com.realmbridge.rpg.common.network.m2;

import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Pure client-side M2 state cache (ZERO {@code net.minecraft.client.*} imports so it is safe to
 * reference from common network payload handlers on Dedicated Servers).
 *
 * <p>Caches the synced M2 datapack catalog (for multiplayer parity with automatic singleplayer fallback
 * to {@link RpgDataManager#getCurrent()}), the latest {@link S2C_ForgeResultPacket}, and any pending
 * side-by-side reforge preview affixes.
 */
public final class M2ClientState {
    private static volatile RpgDataRegistry syncedCatalog = null;
    private static volatile S2C_ForgeResultPacket lastForgeResult = null;
    private static final AtomicLong FORGE_RESULT_SEQ = new AtomicLong(0L);

    private static volatile int pendingReforgeSlot = -1;
    private static volatile List<RpgEquipmentData.AffixInstance> pendingReforgeAffixes = List.of();

    private M2ClientState() {}

    public static void handleCatalogSync(S2C_M2CatalogSyncPacket packet) {
        if (packet != null) {
            syncedCatalog = packet.toClientRegistry();
        }
    }

    public static void handleForgeResult(S2C_ForgeResultPacket packet) {
        if (packet == null) {
            return;
        }
        lastForgeResult = packet;
        FORGE_RESULT_SEQ.incrementAndGet();

        if ("REFORGE_PREVIEW".equals(packet.actionType()) && packet.success() && !packet.previewAffixes().isEmpty()) {
            pendingReforgeSlot = packet.targetSlot();
            pendingReforgeAffixes = List.copyOf(packet.previewAffixes());
        } else if ("REFORGE_REPLACE".equals(packet.actionType())
            || "REFORGE_KEEP".equals(packet.actionType())
            || ("REFORGE_CONFIRM".equals(packet.actionType()) && !packet.success())) {
            clearPendingReforge();
        }
    }

    public static RpgDataRegistry getRegistry() {
        RpgDataRegistry synced = syncedCatalog;
        if (synced != null && (!synced.classes().isEmpty() || !synced.itemTemplates().isEmpty())) {
            return synced;
        }
        return RpgDataManager.getCurrent();
    }

    public static S2C_ForgeResultPacket getLastForgeResult() {
        return lastForgeResult;
    }

    public static long getForgeResultSequence() {
        return FORGE_RESULT_SEQ.get();
    }

    public static boolean hasPendingReforgeForSlot(int invSlot) {
        return pendingReforgeSlot == invSlot && !pendingReforgeAffixes.isEmpty();
    }

    public static int getPendingReforgeSlot() {
        return pendingReforgeSlot;
    }

    public static List<RpgEquipmentData.AffixInstance> getPendingReforgeAffixes() {
        return pendingReforgeAffixes;
    }

    public static void clearPendingReforge() {
        pendingReforgeSlot = -1;
        pendingReforgeAffixes = List.of();
    }

    public static void clear() {
        syncedCatalog = null;
        lastForgeResult = null;
        clearPendingReforge();
    }
}
