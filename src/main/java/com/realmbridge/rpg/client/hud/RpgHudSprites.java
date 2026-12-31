package com.realmbridge.rpg.client.hud;

import com.realmbridge.rpg.RpgMod;
import java.util.Locale;
import java.util.Set;
import net.minecraft.resources.Identifier;

/**
 * Strongly-typed sprite {@link Identifier} catalog matching {@code assets/realmbridge/textures/gui/sprites/**}.
 * Used with MC 26.1.2 {@code GuiGraphicsExtractor#blitSprite(RenderPipelines.GUI_TEXTURED, ...)}.
 */
public final class RpgHudSprites {
    // Player Vital Bars
    public static final Identifier BAR_FRAME = sprite("hud/bar_frame");
    public static final Identifier BAR_HP_FILL = sprite("hud/bar_hp_fill");
    public static final Identifier BAR_SHIELD_FILL = sprite("hud/bar_shield_fill");
    public static final Identifier BAR_STAMINA_FILL = sprite("hud/bar_stamina_fill");

    // 6 Class-Specific Resource Bars
    public static final Identifier BAR_RES_HOLY_POWER = sprite("hud/bar_res_holy_power");
    public static final Identifier BAR_RES_MANA = sprite("hud/bar_res_mana");
    public static final Identifier BAR_RES_FOCUS = sprite("hud/bar_res_focus");
    public static final Identifier BAR_RES_SWORD_INTENT = sprite("hud/bar_res_sword_intent");
    public static final Identifier BAR_RES_QI = sprite("hud/bar_res_qi");
    public static final Identifier BAR_RES_BATTLE_SPIRIT = sprite("hud/bar_res_battle_spirit");

    // Boss HP & Independent Stagger Bar
    public static final Identifier BOSS_BAR_FRAME = sprite("hud/boss_bar_frame");
    public static final Identifier BOSS_HP_FILL = sprite("hud/boss_hp_fill");
    public static final Identifier BOSS_STAGGER_FRAME = sprite("hud/boss_stagger_frame");
    public static final Identifier BOSS_STAGGER_FILL = sprite("hud/boss_stagger_fill");
    public static final Identifier BOSS_STAGGER_BROKEN = sprite("hud/boss_stagger_broken");

    // Action Bar Slot Frames
    public static final Identifier SKILL_SLOT_FRAME = sprite("hud/skill_slot_frame");
    public static final Identifier SKILL_SLOT_ULT_FRAME = sprite("hud/skill_slot_ult_frame");
    public static final Identifier FLASK_SLOT_FRAME = sprite("hud/flask_slot_frame");
    public static final Identifier DODGE_SLOT_FRAME = sprite("hud/dodge_slot_frame");

    // Shared UI Panels & Rarity Frames
    public static final Identifier PANEL_MAIN = sprite("widget/panel_main");
    public static final Identifier PANEL_INSET = sprite("widget/panel_inset");
    public static final Identifier DIVIDER_GOLD = sprite("widget/divider_gold");
    public static final Identifier FRAME_RARE = sprite("rarity/frame_rare");
    public static final Identifier FRAME_EPIC = sprite("rarity/frame_epic");
    public static final Identifier FRAME_LEGENDARY = sprite("rarity/frame_legendary");

    // Common Action Icons
    public static final Identifier ICON_COMMON_DODGE = sprite("skill/skill_common_dodge");
    public static final Identifier ICON_COMMON_FLASK = sprite("skill/skill_common_flask");
    public static final Identifier FALLBACK_CLASS_EMBLEM = sprite("class/class_warrior");

    private static final String[] SLOT_SUFFIXES = {"z", "x", "c", "v", "r"};

    private static final Set<String> KNOWN_BRANCH_SKILL_PREFIXES = Set.of(
        "alchemy_spirit", "blade_duelist", "elementalist", "marksman", "paladin", "spear_martial"
    );

    private static final Set<String> KNOWN_CLASS_IDS = Set.of(
        "warrior", "mage", "ranger", "sword_cultivator", "body_cultivator", "daoist",
        "paladin", "paladin_bulwark", "paladin_crusader",
        "berserker", "berserker_earthshaker", "berserker_bloodfrenzy",
        "elementalist", "elementalist_pyromancer", "elementalist_stormfrost",
        "cleric", "cleric_grace", "cleric_discipline",
        "marksman", "marksman_windrunner", "marksman_sniper",
        "assassin", "assassin_nightblade", "assassin_venom",
        "blade_duelist", "blade_duelist_flash", "blade_duelist_iaido",
        "flying_sword", "flying_sword_myriad", "flying_sword_lotus_array",
        "spear_martial", "spear_martial_dragon", "spear_martial_bloodflame",
        "vajra", "vajra_xuanwu", "vajra_arhat",
        "alchemy_spirit", "alchemy_spirit_apothecary", "alchemy_spirit_hex",
        "talisman_array", "talisman_array_thunder", "talisman_array_bagua"
    );

    private RpgHudSprites() {}

    public static Identifier sprite(String path) {
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, path);
    }

    /**
     * Resolves the class-specific resource bar fill sprite from the server resource ID.
     */
    public static Identifier resourceFillSprite(String resourceId) {
        if (resourceId == null || resourceId.isBlank()) {
            return BAR_RES_MANA;
        }
        return switch (resourceId.toLowerCase(Locale.ROOT)) {
            case "holy_power" -> BAR_RES_HOLY_POWER;
            case "mana" -> BAR_RES_MANA;
            case "focus", "shadow_combo" -> BAR_RES_FOCUS;
            case "sword_intent" -> BAR_RES_SWORD_INTENT;
            case "qi", "spirit_qi", "spirit", "vajra_aura" -> BAR_RES_QI;
            case "battle_spirit", "blood_qi", "rage" -> BAR_RES_BATTLE_SPIRIT;
            default -> BAR_RES_MANA;
        };
    }

    /**
     * Resolves the best available class emblem sprite (specialization -> branch -> archetype -> default).
     */
    public static Identifier classEmblemSprite(String specializationId, String branchId, String archetypeId) {
        if (isKnownClassId(specializationId)) {
            return sprite("class/class_" + specializationId.toLowerCase(Locale.ROOT));
        }
        if (isKnownClassId(branchId)) {
            return sprite("class/class_" + branchId.toLowerCase(Locale.ROOT));
        }
        if (isKnownClassId(archetypeId)) {
            return sprite("class/class_" + archetypeId.toLowerCase(Locale.ROOT));
        }
        return FALLBACK_CLASS_EMBLEM;
    }

    public static Identifier classEmblemSprite(String singleClassId) {
        return classEmblemSprite(singleClassId, "", "");
    }

    /**
     * Resolves the active skill icon sprite for slot 0..4 (Z/X/C/V/R).
     */
    public static Identifier skillIconSprite(String branchId, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= SLOT_SUFFIXES.length) {
            return ICON_COMMON_DODGE;
        }
        String normalizedBranch = branchId == null ? "" : branchId.toLowerCase(Locale.ROOT);
        if (!KNOWN_BRANCH_SKILL_PREFIXES.contains(normalizedBranch)) {
            normalizedBranch = "paladin";
        }
        return sprite("skill/skill_" + normalizedBranch + "_" + SLOT_SUFFIXES[slotIndex]);
    }

    private static boolean isKnownClassId(String id) {
        return id != null && !id.isBlank() && KNOWN_CLASS_IDS.contains(id.toLowerCase(Locale.ROOT));
    }
}
