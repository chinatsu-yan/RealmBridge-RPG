package com.realmbridge.rpg.client.screen.character;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgElement;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Shared Starlight Dark-Stone nine-slice UI sprites, palette constants, slot renderer,
 * and reusable nine-slice button widget aligned 1:1 with {@code @assets-pack} (#12).
 *
 * <p>All colors carry explicit full alpha ({@code 0xFF......}) as required by MC 26.1.2
 * {@link GuiGraphicsExtractor#text} ({@code ARGB.alpha(color) != 0}).
 */
public final class RpgUiAssets {
    private RpgUiAssets() {}

    // Nine-slice widget sprites (assets/realmbridge/textures/gui/sprites/widget/*.png + .mcmeta)
    public static final Identifier PANEL_MAIN = sprite("widget/panel_main");
    public static final Identifier PANEL_INSET = sprite("widget/panel_inset");
    public static final Identifier BUTTON_NORMAL = sprite("widget/button_normal");
    public static final Identifier BUTTON_HOVER = sprite("widget/button_hover");
    public static final Identifier BUTTON_PRESSED = sprite("widget/button_pressed");
    public static final Identifier BUTTON_DISABLED = sprite("widget/button_disabled");
    public static final Identifier TAB_ACTIVE = sprite("widget/tab_active");
    public static final Identifier TAB_INACTIVE = sprite("widget/tab_inactive");
    public static final Identifier SLOT_BG = sprite("widget/slot_bg");
    public static final Identifier DIVIDER_GOLD = sprite("widget/divider_gold");
    public static final Identifier TOOLTIP_BG = sprite("widget/tooltip_bg");

    // 5 hollow rarity overlay frames
    public static final Identifier FRAME_COMMON = sprite("rarity/frame_common");
    public static final Identifier FRAME_UNCOMMON = sprite("rarity/frame_uncommon");
    public static final Identifier FRAME_RARE = sprite("rarity/frame_rare");
    public static final Identifier FRAME_EPIC = sprite("rarity/frame_epic");
    public static final Identifier FRAME_LEGENDARY = sprite("rarity/frame_legendary");

    // 9 slot watermarks
    public static final Identifier WM_HELMET = sprite("slot/watermark_helmet");
    public static final Identifier WM_CHESTPLATE = sprite("slot/watermark_chestplate");
    public static final Identifier WM_LEGGINGS = sprite("slot/watermark_leggings");
    public static final Identifier WM_BOOTS = sprite("slot/watermark_boots");
    public static final Identifier WM_WEAPON = sprite("slot/watermark_weapon");
    public static final Identifier WM_OFFHAND = sprite("slot/watermark_offhand");
    public static final Identifier WM_NECKLACE = sprite("slot/watermark_necklace");
    public static final Identifier WM_RING = sprite("slot/watermark_ring");
    public static final Identifier WM_RELIC = sprite("slot/watermark_relic");

    // Starlight Dark-Stone ARGB palette (full opaque alpha for MC 26.1.2)
    public static final int COLOR_GOLD = 0xFFE6C882;
    public static final int COLOR_GOLD_DIM = 0xFFA88B52;
    public static final int COLOR_TEXT_PRIMARY = 0xFFF2EFE9;
    public static final int COLOR_TEXT_SECONDARY = 0xFFB0B6C8;
    public static final int COLOR_TEXT_MUTED = 0xFF777E92;
    public static final int COLOR_POSITIVE = 0xFF55EE77;
    public static final int COLOR_NEGATIVE = 0xFFFF6060;
    public static final int COLOR_INFO_CYAN = 0xFF67E8F9;
    public static final int COLOR_WESTERN = 0xFF7DB5FF;
    public static final int COLOR_EASTERN = 0xFF5EEAD4;
    public static final int COLOR_HOVER_RING = 0x99F4D584;
    public static final int COLOR_SELECTED_RING = 0xFFE6C882;

    public static Identifier sprite(String path) {
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, path);
    }

    public static Identifier classIcon(String iconName) {
        String safe = (iconName == null || iconName.isBlank()) ? "class_warrior" : iconName;
        return sprite("class/" + safe);
    }

    public static Identifier skillIcon(String iconName) {
        String safe = (iconName == null || iconName.isBlank()) ? "skill_common_dodge" : iconName;
        return sprite("skill/" + safe);
    }

    public static Identifier rarityFrame(RpgRarity rarity) {
        if (rarity == null) {
            return FRAME_COMMON;
        }
        return switch (rarity) {
            case COMMON -> FRAME_COMMON;
            case UNCOMMON -> FRAME_UNCOMMON;
            case RARE -> FRAME_RARE;
            case EPIC -> FRAME_EPIC;
            case LEGENDARY -> FRAME_LEGENDARY;
        };
    }

    public static Identifier slotWatermark(String slotKey) {
        if (slotKey == null) {
            return WM_WEAPON;
        }
        return switch (slotKey.toLowerCase(Locale.ROOT)) {
            case "helmet" -> WM_HELMET;
            case "chestplate" -> WM_CHESTPLATE;
            case "leggings" -> WM_LEGGINGS;
            case "boots" -> WM_BOOTS;
            case "offhand" -> WM_OFFHAND;
            case "necklace" -> WM_NECKLACE;
            case "ring", "ring_left", "ring_right" -> WM_RING;
            case "relic" -> WM_RELIC;
            default -> WM_WEAPON;
        };
    }

    public static int argb(int rgb) {
        return 0xFF000000 | (rgb & 0x00FFFFFF);
    }

    public static int tierColorRgb(int tier) {
        return switch (tier) {
            case 2 -> 0x55FF55;
            case 3 -> 0x55AAFF;
            case 4 -> 0xCC66FF;
            case 5 -> 0xFFAA22;
            default -> 0xC8CEDB;
        };
    }

    public static int elementColorRgb(RpgElement element) {
        if (element == null) {
            return 0xE2E8F0;
        }
        return switch (element) {
            case FIRE -> 0xFF7744;
            case ICE -> 0x67E8F9;
            case LIGHTNING -> 0xC084FC;
            case NATURE -> 0x4ADE80;
            case LIGHT -> 0xFDE047;
            case DARK -> 0xA855F7;
            case PHYSICAL -> 0xE2E8F0;
        };
    }

    public static void playClickSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /**
     * Draws a Starlight Dark-Stone equipment slot with optional watermark, item icon,
     * hollow rarity frame overlay, enhancement {@code +N} badge, and selection/hover border.
     */
    public static void drawRpgSlot(
        GuiGraphicsExtractor graphics,
        Font font,
        int x,
        int y,
        int size,
        ItemStack stack,
        Identifier emptyWatermark,
        boolean selected,
        boolean hovered
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_BG, x, y, size, size);

        if (stack == null || stack.isEmpty()) {
            if (emptyWatermark != null) {
                int pad = Math.max(2, (size - 16) / 2);
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, emptyWatermark, x + pad, y + pad, size - pad * 2, size - pad * 2, 0.55F);
            }
        } else {
            int itemX = x + (size - 16) / 2;
            int itemY = y + (size - 16) / 2;
            graphics.item(stack, itemX, itemY);
            graphics.itemDecorations(font, stack, itemX, itemY);

            RpgRarity rarity = resolveStackRarity(stack);
            if (rarity != null) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, rarityFrame(rarity), x, y, size, size);
            }

            RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
            if (eq != null && eq.enhanceLevel() > 0) {
                String badge = "+" + eq.enhanceLevel();
                int bw = font.width(badge);
                graphics.text(font, badge, x + size - bw - 1, y + 1, COLOR_GOLD, true);
            }
        }

        if (selected) {
            graphics.outline(x - 1, y - 1, size + 2, size + 2, COLOR_SELECTED_RING);
        } else if (hovered) {
            graphics.outline(x, y, size, size, COLOR_HOVER_RING);
        }
    }

    public static RpgRarity resolveStackRarity(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (eq != null && !eq.templateId().isBlank()) {
            return RpgRarity.fromId(eq.rarity());
        }
        RpgEquipmentData.GemData gd = stack.get(RpgDataComponents.GEM_DATA.get());
        if (gd != null && !gd.gemId().isBlank()) {
            return switch (gd.tier()) {
                case 2 -> RpgRarity.UNCOMMON;
                case 3 -> RpgRarity.RARE;
                case 4 -> RpgRarity.EPIC;
                default -> RpgRarity.COMMON;
            };
        }
        return null;
    }

    /**
     * Draws a nine-slice Starlight tab button ({@code tab_active} / {@code tab_inactive}).
     */
    public static void drawTab(
        GuiGraphicsExtractor graphics,
        Font font,
        int x,
        int y,
        int width,
        int height,
        Component label,
        boolean active,
        boolean hovered
    ) {
        Identifier tex = active ? TAB_ACTIVE : TAB_INACTIVE;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, tex, x, y, width, height);
        if (hovered && !active) {
            graphics.outline(x, y, width, height, COLOR_HOVER_RING);
        }
        int textColor = active ? COLOR_GOLD : (hovered ? COLOR_TEXT_PRIMARY : COLOR_TEXT_SECONDARY);
        graphics.centeredText(font, label, x + width / 2, y + (height - font.lineHeight) / 2, textColor);
    }

    /**
     * Draws a Starlight progress bar inset with smooth colored fill and centered label.
     */
    public static void drawProgressBar(
        GuiGraphicsExtractor graphics,
        Font font,
        int x,
        int y,
        int width,
        int height,
        double progress,
        int fillColorArgb,
        String label
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_INSET, x, y, width, height);
        double clamped = Math.max(0.0, Math.min(1.0, progress));
        int fillW = (int) Math.round((width - 4) * clamped);
        if (fillW > 0) {
            graphics.fill(x + 2, y + 2, x + 2 + fillW, y + height - 2, fillColorArgb);
        }
        if (label != null && !label.isEmpty()) {
            graphics.centeredText(font, label, x + width / 2, y + (height - font.lineHeight) / 2, COLOR_TEXT_PRIMARY);
        }
    }

    public static String formatStatValue(RpgStatKey key, double value) {
        if (key == null) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        if (key.isPercentage()) {
            return String.format(Locale.ROOT, "%.1f%%", value * 100.0);
        }
        if (Math.abs(value - Math.round(value)) < 0.05) {
            return String.valueOf(Math.round(value));
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    public static String formatSignedStatDelta(RpgStatKey key, double delta, boolean forcePercent) {
        String sign = delta >= 0.0 ? "+" : "";
        if (forcePercent || (key != null && key.isPercentage())) {
            return String.format(Locale.ROOT, "%s%.1f%%", sign, delta * 100.0);
        }
        if (Math.abs(delta - Math.round(delta)) < 0.05) {
            return sign + Math.round(delta);
        }
        return String.format(Locale.ROOT, "%s%.1f", sign, delta);
    }

    public static Component statName(RpgStatKey key) {
        return Component.translatableWithFallback("realmbridge.stat." + key.key(), key.key());
    }

    public static Component rarityName(RpgRarity rarity) {
        return Component.translatableWithFallback("realmbridge.rarity." + rarity.id(), rarity.id());
    }

    public static Component slotName(String slotKey) {
        return Component.translatableWithFallback("realmbridge.slot." + slotKey, slotKey);
    }

    public static Component formatAffixComponent(RpgEquipmentData.AffixInstance affix, RpgDataRegistry registry) {
        var keyOpt = RpgStatKey.fromKey(affix.statKey());
        boolean isPct = "percent_add".equalsIgnoreCase(affix.operation()) || keyOpt.map(RpgStatKey::isPercentage).orElse(false);
        String valStr = formatSignedStatDelta(keyOpt.orElse(null), affix.value(), isPct);
        Component statLabel = keyOpt.map(RpgUiAssets::statName)
            .orElseGet(() -> Component.literal(affix.statKey()));
        int tierRgb = tierColorRgb(affix.tier());
        return Component.literal("[T" + affix.tier() + "] ")
            .withStyle(s -> s.withColor(tierRgb))
            .append(Component.literal(valStr + " ").withStyle(s -> s.withColor(0xE8F0FF)))
            .append(statLabel.copy().withStyle(s -> s.withColor(0xD0D8EA)));
    }

    public static String translateForgeMessage(String messageKey, String detail) {
        String base = switch (messageKey == null ? "" : messageKey) {
            case "realmbridge.m2.forge.enhance_success" -> "强化成功！";
            case "realmbridge.m2.forge.enhance_pity_success" -> "祝福保底触发，强化必成！";
            case "realmbridge.m2.forge.enhance_milestone" -> "里程碑突破！强化成功并额外提升词条！";
            case "realmbridge.m2.forge.enhance_fail_blessed" -> "强化未成（不碎不降），祝福值已累积";
            case "realmbridge.m2.forge.already_max" -> "已达最高强化等级 (+15)";
            case "realmbridge.m2.forge.inherit_success" -> "无损继承成功！";
            case "realmbridge.m2.forge.inherit_slot_mismatch" -> "仅同部位装备可进行无损继承";
            case "realmbridge.m2.forge.inherit_ilvl_too_low" -> "目标装等不可低于原装备";
            case "realmbridge.m2.forge.inherit_level_too_low" -> "原装备强化等级不足以继承";
            case "realmbridge.m2.forge.reforge_preview_ready" -> "重铸预览已生成，请选择保留或替换";
            case "realmbridge.m2.forge.reforge_replaced" -> "已替换为新词条！";
            case "realmbridge.m2.forge.reforge_kept_old" -> "已保留原有词条";
            case "realmbridge.m2.forge.gem_socketed" -> "宝石/灵石镶嵌成功！";
            case "realmbridge.m2.forge.gem_unsocketed" -> "无损拆卸成功，已返还背包！";
            case "realmbridge.m2.forge.gem_synthesized" -> "3 合 1 升阶成功！";
            case "realmbridge.m2.forge.gem_max_tier" -> "该宝石已达最高阶 (T4)";
            case "realmbridge.m2.forge.insufficient_gems" -> "同类宝石数量不足 (需要 3 颗)";
            case "realmbridge.m2.forge.salvage_success" -> "批量分解完成！";
            case "realmbridge.m2.forge.salvage_none" -> "背包内无符合条件的未绑定 +0 装备";
            case "realmbridge.m2.forge.insufficient_gold", "realmbridge.m2.class.insufficient_gold" -> "金币不足";
            case "realmbridge.m2.forge.insufficient_materials" -> "所需锻造材料不足";
            case "realmbridge.m2.class.archetype_selected" -> "已确立职业大类并获得初始装备！";
            case "realmbridge.m2.class.branch_selected" -> "分支转职成功！";
            case "realmbridge.m2.class.spec_selected" -> "职业专精已解锁！";
            case "realmbridge.m2.talent.unlocked" -> "专精天赋已激活！";
            case "realmbridge.m2.respec.success" -> "洗点重置完成，天赋点已全额返还！";
            case "realmbridge.m2.class.level_too_low", "realmbridge.m2.talent.level_too_low" -> "角色等级尚未满足要求";
            case "realmbridge.m2.class.archetype_locked" -> "职业大类已锁定，请在当前大类下进阶";
            case "realmbridge.m2.class.parent_mismatch", "realmbridge.m2.class.branch_required" -> "需先完成前置职业进阶";
            case "realmbridge.gui.v1_1_locked" -> "V1.1 版本敬请期待";
            case "realmbridge.m2.accessory.equipped" -> "饰品穿戴成功";
            case "realmbridge.m2.accessory.unequipped" -> "饰品已卸下至背包";
            case "realmbridge.m2.accessory.inventory_full" -> "背包已满，无法操作";
            case "realmbridge.m2.overflow.claimed" -> "已领取溢出战利品";
            default -> Component.translatableWithFallback(messageKey == null ? "" : messageKey, messageKey == null ? "" : messageKey).getString();
        };
        return (detail != null && !detail.isBlank()) ? (base + " (" + detail + ")") : base;
    }

    /**
     * Starlight Dark-Stone nine-slice button extending MC 26.1.2 {@link AbstractButton}.
     */
    public static final class NineSliceButton extends AbstractButton {
        private final Runnable onPressAction;

        public NineSliceButton(int x, int y, int width, int height, Component message, Runnable onPressAction) {
            super(x, y, width, height, message);
            this.onPressAction = onPressAction;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (this.active && this.onPressAction != null) {
                this.onPressAction.run();
            }
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
            Identifier tex = !this.active
                ? BUTTON_DISABLED
                : (this.isHoveredOrFocused() ? BUTTON_HOVER : BUTTON_NORMAL);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, tex, this.getX(), this.getY(), this.getWidth(), this.getHeight());
            int textColor = !this.active
                ? COLOR_TEXT_MUTED
                : (this.isHoveredOrFocused() ? COLOR_GOLD : COLOR_TEXT_PRIMARY);
            Font font = Minecraft.getInstance().font;
            graphics.centeredText(font, this.getMessage(), this.getX() + this.getWidth() / 2,
                this.getY() + (this.getHeight() - font.lineHeight) / 2, textColor);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            this.defaultButtonNarrationText(output);
        }
    }
}
