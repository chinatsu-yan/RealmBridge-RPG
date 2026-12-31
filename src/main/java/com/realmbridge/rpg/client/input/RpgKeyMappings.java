package com.realmbridge.rpg.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import com.realmbridge.rpg.RpgMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Zero-conflict ARPG KeyMappings aligned with docs/01 §1.1 & docs/06 §3.3.
 * Strictly avoids vanilla E, Q, F, 1..9, L, P, and Right-Click bindings.
 */
public final class RpgKeyMappings {
    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(
        Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "realmbridge")
    );

    public static final KeyMapping SKILL_Z = createInGame("key.realmbridge.skill_z", GLFW.GLFW_KEY_Z);
    public static final KeyMapping SKILL_X = createInGame("key.realmbridge.skill_x", GLFW.GLFW_KEY_X);
    public static final KeyMapping SKILL_C = createInGame("key.realmbridge.skill_c", GLFW.GLFW_KEY_C);
    public static final KeyMapping SKILL_V = createInGame("key.realmbridge.skill_v", GLFW.GLFW_KEY_V);
    public static final KeyMapping SKILL_R = createInGame("key.realmbridge.skill_r", GLFW.GLFW_KEY_R);

    public static final KeyMapping FLASK = createInGame("key.realmbridge.flask", GLFW.GLFW_KEY_G);
    public static final KeyMapping DODGE = createInGame("key.realmbridge.dodge", GLFW.GLFW_KEY_LEFT_ALT);

    public static final KeyMapping CHARACTER_SHEET = createInGame("key.realmbridge.character_sheet", GLFW.GLFW_KEY_I);
    public static final KeyMapping CLASS_TREE = createInGame("key.realmbridge.class_tree", GLFW.GLFW_KEY_K);
    public static final KeyMapping QUEST_LOG = createInGame("key.realmbridge.quest_log", GLFW.GLFW_KEY_J);
    public static final KeyMapping PARTY_DUNGEON = createInGame("key.realmbridge.party_dungeon", GLFW.GLFW_KEY_O);

    /** Indexed 0..3 = Active Skills Z/X/C/V, 4 = Ultimate R. */
    public static final KeyMapping[] SKILL_KEYS = {
        SKILL_Z, SKILL_X, SKILL_C, SKILL_V, SKILL_R
    };

    private static final KeyMapping[] ALL_KEYS = {
        SKILL_Z, SKILL_X, SKILL_C, SKILL_V, SKILL_R,
        FLASK, DODGE,
        CHARACTER_SHEET, CLASS_TREE, QUEST_LOG, PARTY_DUNGEON
    };

    private RpgKeyMappings() {}

    private static KeyMapping createInGame(String translationKey, int glfwKey) {
        return new KeyMapping(
            translationKey,
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            glfwKey,
            CATEGORY
        );
    }

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        for (KeyMapping mapping : ALL_KEYS) {
            event.register(mapping);
        }
    }

    /**
     * Returns a compact single-token HUD keycap label (e.g., "Z", "R", "G", "ALT").
     */
    public static String shortKeyLabel(KeyMapping mapping, String fallback) {
        if (mapping == null || mapping.isUnbound()) {
            return fallback;
        }
        String raw = mapping.getTranslatedKeyMessage().getString();
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase();
        if (lower.contains("alt")) {
            return "ALT";
        }
        if (lower.contains("shift")) {
            return "SHF";
        }
        if (lower.contains("control") || lower.contains("ctrl")) {
            return "CTL";
        }
        if (lower.contains("button")) {
            String digits = trimmed.replaceAll("[^0-9]", "");
            return digits.isEmpty() ? "M" : "M" + digits;
        }
        return trimmed.length() <= 3 ? trimmed.toUpperCase() : trimmed.substring(0, 3).toUpperCase();
    }
}
