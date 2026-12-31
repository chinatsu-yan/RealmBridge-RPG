package com.realmbridge.rpg.client.screen.dungeon;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Shared Starwave Darkstone nine-slice GUI sprite helpers for M3 screens,
 * consuming {@code @assets-pack} sprites under {@code assets/realmbridge/textures/gui/sprites/**}.
 */
public final class StarwaveGuiHelper {
    public static final Identifier PANEL_MAIN = sprite("widget/panel_main");
    public static final Identifier PANEL_INSET = sprite("widget/panel_inset");
    public static final Identifier BUTTON_NORMAL = sprite("widget/button_normal");
    public static final Identifier BUTTON_HOVER = sprite("widget/button_hover");
    public static final Identifier BUTTON_PRESSED = sprite("widget/button_pressed");
    public static final Identifier BUTTON_DISABLED = sprite("widget/button_disabled");
    public static final Identifier TAB_ACTIVE = sprite("widget/tab_active");
    public static final Identifier TAB_INACTIVE = sprite("widget/tab_inactive");
    public static final Identifier DIVIDER_GOLD = sprite("widget/divider_gold");
    public static final Identifier SLOT_BG = sprite("widget/slot_bg");
    public static final Identifier BAR_FRAME = sprite("hud/bar_frame");
    public static final Identifier BAR_HP_FILL = sprite("hud/bar_hp_fill");
    public static final Identifier BAR_SHIELD_FILL = sprite("hud/bar_shield_fill");
    public static final Identifier FRAME_LEGENDARY = sprite("rarity/frame_legendary");
    public static final Identifier FRAME_EPIC = sprite("rarity/frame_epic");
    public static final Identifier FRAME_RARE = sprite("rarity/frame_rare");
    public static final Identifier FRAME_UNCOMMON = sprite("rarity/frame_uncommon");

    public static final int COLOR_GOLD = 0xFFF4D584;
    public static final int COLOR_TEXT = 0xFFE8ECF5;
    public static final int COLOR_MUTED = 0xFF9AA3B5;
    public static final int COLOR_CYAN = 0xFF67E8F9;
    public static final int COLOR_CRIMSON = 0xFFFF6B5B;
    public static final int COLOR_EMERALD = 0xFF55E69A;
    public static final int COLOR_EPIC = 0xFFC084FC;

    private StarwaveGuiHelper() {}

    public static Identifier sprite(String path) {
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, path);
    }

    public static Identifier classIcon(String branchId) {
        String id = (branchId == null || branchId.isBlank()) ? "warrior" : branchId;
        return sprite("class/class_" + id);
    }

    public static void drawPanel(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_MAIN, x, y, w, h);
    }

    public static void drawInset(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_INSET, x, y, w, h);
    }

    public static void drawGoldDivider(GuiGraphicsExtractor graphics, int x, int y, int w) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, DIVIDER_GOLD, x, y, w, 4);
    }

    public static void drawHpBar(
        GuiGraphicsExtractor graphics,
        int x,
        int y,
        int w,
        int h,
        double hp,
        double maxHp,
        double shield
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BAR_FRAME, x, y, w, h);
        double safeMax = Math.max(1.0, maxHp);
        int innerW = Math.max(0, w - 4);
        int hpW = (int) Math.round(innerW * Math.max(0.0, Math.min(1.0, hp / safeMax)));
        if (hpW > 0) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BAR_HP_FILL, x + 2, y + 2, hpW, Math.max(1, h - 4));
        }
        if (shield > 0.0) {
            int shieldW = (int) Math.round(innerW * Math.max(0.0, Math.min(1.0, shield / safeMax)));
            if (shieldW > 0) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BAR_SHIELD_FILL, x + 2, y + 2, shieldW, Math.max(1, h - 4));
            }
        }
    }

    public static String formatTicksAsTime(int ticks) {
        int totalSec = Math.max(0, ticks / 20);
        int mins = totalSec / 60;
        int secs = totalSec % 60;
        return String.format("%02d:%02d", mins, secs);
    }

    /**
     * Starwave Darkstone nine-slice styled Button widget (MC 26.1.2 {@link GuiGraphicsExtractor}).
     */
    public static final class StarwaveButton extends Button {
        private final boolean tabStyle;
        private boolean selected;

        public StarwaveButton(int x, int y, int width, int height, Component message, OnPress onPress) {
            this(x, y, width, height, message, onPress, false, false);
        }

        public StarwaveButton(
            int x,
            int y,
            int width,
            int height,
            Component message,
            OnPress onPress,
            boolean tabStyle,
            boolean selected
        ) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.tabStyle = tabStyle;
            this.selected = selected;
        }

        public void setSelected(boolean selected) {
            this.selected = selected;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
            Identifier bg;
            if (this.tabStyle) {
                bg = this.selected ? TAB_ACTIVE : TAB_INACTIVE;
            } else if (!this.active) {
                bg = BUTTON_DISABLED;
            } else if (this.selected) {
                bg = BUTTON_PRESSED;
            } else if (this.isHoveredOrFocused()) {
                bg = BUTTON_HOVER;
            } else {
                bg = BUTTON_NORMAL;
            }
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, bg, getX(), getY(), getWidth(), getHeight());

            int textColor = !this.active ? 0xFF707685
                : (this.selected ? COLOR_GOLD : (this.isHoveredOrFocused() ? 0xFFFFFFFF : COLOR_TEXT));
            var font = Minecraft.getInstance().font;
            int textY = getY() + (getHeight() - 8) / 2;
            graphics.centeredText(font, getMessage(), getX() + getWidth() / 2, textY, textColor);
        }
    }
}
