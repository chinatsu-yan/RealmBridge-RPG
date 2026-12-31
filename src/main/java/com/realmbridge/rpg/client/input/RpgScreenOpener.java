package com.realmbridge.rpg.client.input;

import com.realmbridge.rpg.RpgMod;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Decoupled client GUI screen-opener callback registry.
 * M2/M3/M4 modules (or RpgModClient during integration) register Screen opener lambdas by key
 * so M1 input mappings never depend directly on unbuilt Screen classes.
 */
public final class RpgScreenOpener {
    public static final String KEY_CHARACTER = "character";
    public static final String KEY_CLASS_SKILL = "class_skill";
    public static final String KEY_QUEST_LOG = "quest_log";
    public static final String KEY_PARTY_DUNGEON = "party_dungeon";
    public static final String KEY_FORGE = "forge";
    public static final String KEY_NPC_DIALOGUE = "npc_dialogue";

    private static final Map<String, Consumer<Object>> REGISTRY = new ConcurrentHashMap<>();

    private RpgScreenOpener() {}

    public static void register(String screenKey, Runnable opener) {
        if (screenKey == null || screenKey.isBlank() || opener == null) {
            return;
        }
        REGISTRY.put(screenKey, ignored -> opener.run());
    }

    public static void register(String screenKey, Consumer<Object> openerWithContext) {
        if (screenKey == null || screenKey.isBlank() || openerWithContext == null) {
            return;
        }
        REGISTRY.put(screenKey, openerWithContext);
    }

    public static void unregister(String screenKey) {
        if (screenKey != null) {
            REGISTRY.remove(screenKey);
        }
    }

    public static boolean isRegistered(String screenKey) {
        return screenKey != null && REGISTRY.containsKey(screenKey);
    }

    public static boolean open(String screenKey) {
        return open(screenKey, null);
    }

    public static boolean open(String screenKey, Object context) {
        if (screenKey == null || screenKey.isBlank()) {
            return false;
        }
        Consumer<Object> handler = REGISTRY.get(screenKey);
        if (handler == null) {
            RpgMod.LOGGER.debug("No client screen opener registered for key '{}'", screenKey);
            return false;
        }
        handler.accept(context);
        return true;
    }

    public static void clearAll() {
        REGISTRY.clear();
    }
}
