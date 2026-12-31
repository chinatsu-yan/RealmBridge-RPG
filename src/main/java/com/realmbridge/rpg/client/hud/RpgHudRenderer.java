package com.realmbridge.rpg.client.hud;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.input.RpgKeyMappings;
import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.network.S2C_BossBarSyncPacket;
import com.realmbridge.rpg.common.network.S2C_CombatStatePacket;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Native MC 26.1.2 ARPG HUD Overlay built on {@link RegisterGuiLayersEvent} and {@link GuiGraphicsExtractor}.
 * All cooldowns, buff timers, combo windows, stagger flashes, and dodge vignettes run strictly on
 * {@code clientWorldTick + partialTick} (zero wall-clock timers), guaranteeing zero drift on Esc pause.
 *
 * <p>Layout avoids vanilla 1..9 hotbar, offhand slot, crosshair, and chat bubbles:
 * <ul>
 *   <li>Top-Left: Class emblem, level, HP/Shield stacked bar, 6 class-specific resource bars, stamina bar, Solo Stance badge, Buff/Debuff countdown row</li>
 *   <li>Bottom-Left: Z/X/C/V/R skill bar (cooldown curtain/seconds + insufficient-resource tint + 3-pip combo indicator) + G Flask charges + Alt Dodge slot</li>
 *   <li>Top-Center: Boss HP bar (phase notches + name/level) + independent yellow Stagger bar (flashing {@code boss_stagger_broken} on break)</li>
 *   <li>Left / Right lightweight docks: Injectable Party frame + Pinned Quest tracker</li>
 * </ul>
 */
public final class RpgHudRenderer {
    public static final Identifier HUD_LAYER_ID = Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "arpg_hud");

    private static final int COLOR_TEXT_WHITE = 0xFFF8FAFC;
    private static final int COLOR_TEXT_GOLD = 0xFFF4D584;
    private static final int COLOR_TEXT_MUTED = 0xFFCBD5E1;
    private static final int COLOR_TEXT_CYAN = 0xFF67E8F9;
    private static final int COLOR_TEXT_STAGGER = 0xFFFDE047;
    private static final int COLOR_TEXT_DANGER = 0xFFFCA5A5;
    private static final int COLOR_NO_RESOURCE_VEIL = 0x99162036;
    private static final int COLOR_COOLDOWN_VEIL = 0xB8090C14;

    private static final double DEFAULT_DODGE_STAMINA_COST = 30.0;
    private static final long DEFAULT_DODGE_COOLDOWN_TICKS = 12L;
    private static final long DEFAULT_FLASK_COOLDOWN_TICKS = 40L;
    private static final int PERFECT_DODGE_FLASH_DURATION_TICKS = 16;

    private static final long[] OBSERVED_SKILL_COOLDOWN_TICKS = new long[]{100L, 120L, 160L, 200L, 600L};
    private static final long[] LAST_SEEN_SKILL_CD_END = new long[5];

    private static volatile long perfectDodgeFlashStartTick = Long.MIN_VALUE;

    private RpgHudRenderer() {}

    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, HUD_LAYER_ID, RpgHudRenderer::render);
    }

    /**
     * Suppresses vanilla Boss Overlay only while custom RPG Boss bars are active so they never overlap at top-center.
     */
    public static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.BOSS_OVERLAY) && !ClientRpgState.getActiveBossBars().isEmpty()) {
            event.setCanceled(true);
        }
    }

    public static void triggerPerfectDodgeFlash(long currentWorldTick) {
        perfectDodgeFlashStartTick = currentWorldTick;
    }

    public static void clearTransientState() {
        perfectDodgeFlashStartTick = Long.MIN_VALUE;
        for (int i = 0; i < LAST_SEEN_SKILL_CD_END.length; i++) {
            LAST_SEEN_SKILL_CD_END[i] = 0L;
        }
        PartyMemberHudEntry.clear();
    }

    private static void render(GuiGraphicsExtractor gui, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()) {
            return;
        }

        float partialTick = mc.isPaused() ? 0.0F : deltaTracker.getGameTimeDeltaPartialTick(false);
        long clientWorldTick = mc.level.getGameTime();
        double smoothTick = clientWorldTick + partialTick;
        ClientRpgState.pruneStaleBossBars(clientWorldTick, mc.level.dimension().identifier().toString());

        PlayerRpgProfile profile = ClientRpgState.getProfile();
        S2C_CombatStatePacket combat = ClientRpgState.getCombatState();
        Font font = mc.font;
        int screenW = gui.guiWidth();
        int screenH = gui.guiHeight();

        // 1. Perfect Dodge 2D Screen-Corner Vignette Flash (Zero Post-Shader, Shader-Safe)
        renderPerfectDodgeCornerFlash(gui, font, screenW, screenH, smoothTick);

        // 2. Top-Left: Player Emblem, Level, HP/Shield, Class Resource, Stamina, Solo Stance, Buffs
        int topLeftBottomY = renderTopLeftPlayerVitals(gui, font, profile, combat, clientWorldTick, smoothTick);

        // 3. Left-Side Lightweight Party Panel (auto-hidden when solo / empty)
        renderLeftPartyPanel(gui, font, topLeftBottomY + 6, smoothTick);

        // 4. Bottom-Left: Action Bar (Z/X/C/V/R + Combo + G Flask + Alt Dodge), strictly clearing vanilla hotbar & chat
        renderBottomLeftActionBar(gui, font, screenW, screenH, profile, combat, clientWorldTick, smoothTick);

        // 5. Top-Center: Boss HP Bar + Independent Yellow Stagger Bar
        renderTopCenterBossBars(gui, font, screenW, smoothTick);

        // 6. Right-Side Lightweight Pinned Quest Tracker (auto-hidden if no pinned quests)
        renderRightQuestTracker(gui, font, screenW, profile);
    }

    private static int renderTopLeftPlayerVitals(
        GuiGraphicsExtractor gui,
        Font font,
        PlayerRpgProfile profile,
        S2C_CombatStatePacket combat,
        long clientWorldTick,
        double smoothTick
    ) {
        int x = 8;
        int y = 8;
        int panelW = 206;
        int panelH = 56;

        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.PANEL_MAIN, x, y, panelW, panelH);

        // Class Emblem (28x28) + Level pill
        PlayerRpgProfile.ClassProgress cp = profile.classProgress();
        Identifier emblem = RpgHudSprites.classEmblemSprite(cp.specializationId(), cp.branchId(), cp.archetypeId());
        int emblemX = x + 6;
        int emblemY = y + 6;
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.PANEL_INSET, emblemX - 1, emblemY - 1, 30, 30);
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, emblem, emblemX, emblemY, 28, 28);

        String lvText = "Lv." + profile.level();
        gui.centeredText(font, lvText, emblemX + 14, emblemY + 32, COLOR_TEXT_GOLD);

        // Vitals fallback values before first S2C_CombatStatePacket arrives
        double hp = combat != null ? combat.hp() : 100.0;
        double maxHp = combat != null ? Math.max(1.0, combat.maxHp()) : 100.0;
        double shield = combat != null ? Math.max(0.0, combat.shield()) : 0.0;
        double resource = combat != null ? combat.resource() : 0.0;
        double maxResource = combat != null ? Math.max(1.0, combat.maxResource()) : 100.0;
        String resourceId = combat != null ? combat.resourceId() : "mana";
        double stamina = combat != null ? combat.stamina() : 100.0;
        double maxStamina = combat != null ? Math.max(1.0, combat.maxStamina()) : 100.0;

        int barX = x + 42;
        int barW = 156;

        // Row 1: HP + Stacked Shield Bar
        int hpY = y + 6;
        int hpH = 14;
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BAR_FRAME, barX, hpY, barW, hpH);
        int innerW = barW - 4;
        float hpRatio = (float) Mth.clamp(hp / maxHp, 0.0, 1.0);
        int hpFillW = Math.round(innerW * hpRatio);
        if (hpFillW > 0) {
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BAR_HP_FILL, barX + 2, hpY + 2, hpFillW, hpH - 4);
        }
        if (shield > 0.5) {
            float shieldRatio = (float) Mth.clamp(shield / maxHp, 0.0, 1.0);
            int shieldW = Math.max(2, Math.round(innerW * shieldRatio));
            int shieldStartX = (hpFillW + shieldW <= innerW)
                ? (barX + 2 + hpFillW)
                : (barX + 2 + innerW - shieldW);
            gui.blitSprite(
                RenderPipelines.GUI_TEXTURED,
                RpgHudSprites.BAR_SHIELD_FILL,
                shieldStartX,
                hpY + 2,
                Math.min(shieldW, innerW),
                hpH - 4,
                0xD8FFFFFF
            );
        }
        String hpLabel = shield > 0.5
            ? String.format(Locale.ROOT, "%d/%d (+%d)", Math.round(hp), Math.round(maxHp), Math.round(shield))
            : String.format(Locale.ROOT, "%d / %d", Math.round(hp), Math.round(maxHp));
        gui.centeredText(font, hpLabel, barX + barW / 2, hpY + 3, COLOR_TEXT_WHITE);

        // Row 2: 6-Variant Class Resource Bar
        int resY = y + 23;
        int resH = 12;
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BAR_FRAME, barX, resY, barW, resH);
        float resRatio = (float) Mth.clamp(resource / maxResource, 0.0, 1.0);
        int resFillW = Math.round(innerW * resRatio);
        if (resFillW > 0) {
            Identifier resSprite = RpgHudSprites.resourceFillSprite(resourceId);
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, resSprite, barX + 2, resY + 2, resFillW, resH - 4);
        }
        String resLabel = String.format(Locale.ROOT, "%d / %d", Math.round(resource), Math.round(maxResource));
        gui.centeredText(font, resLabel, barX + barW / 2, resY + 2, COLOR_TEXT_WHITE);

        // Row 3: Universal Stamina Bar
        int stamY = y + 38;
        int stamH = 10;
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BAR_FRAME, barX, stamY, barW, stamH);
        float stamRatio = (float) Mth.clamp(stamina / maxStamina, 0.0, 1.0);
        int stamFillW = Math.round(innerW * stamRatio);
        if (stamFillW > 0) {
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BAR_STAMINA_FILL, barX + 2, stamY + 2, stamFillW, stamH - 4);
        }

        // Solo Stance Badge directly BELOW top-left card (never collides with top-center Boss Bars at 1280x720)
        int bottomY = y + panelH;
        if (combat != null && combat.soloStanceActive()) {
            String soloLabel = I18n.exists("realmbridge.hud.solo_stance_active")
                ? I18n.get("realmbridge.hud.solo_stance_active")
                : "Solo Stance";
            int badgeW = Math.min(panelW, font.width(soloLabel) + 12);
            int badgeX = x;
            int badgeY = bottomY + 3;
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.PANEL_INSET, badgeX, badgeY, badgeW, 14);
            gui.outline(badgeX, badgeY, badgeW, 14, 0xCCDFB968);
            gui.text(font, soloLabel, badgeX + 6, badgeY + 3, COLOR_TEXT_GOLD);
            bottomY = badgeY + 14;
        }

        // Active Buff / Debuff Countdown Row (100% clientWorldTick driven)
        if (combat != null && !combat.activeBuffs().isEmpty()) {
            int buffY = bottomY + 4;
            int buffX = x;
            int drawn = 0;
            for (S2C_CombatStatePacket.BuffEntry buff : combat.activeBuffs()) {
                if (drawn >= 8) {
                    break;
                }
                double remainingTicks = buff.expireTick() - smoothTick;
                if (remainingTicks <= 0.0) {
                    continue;
                }
                int cellW = 24;
                int cellH = 22;
                int bg = buff.debuff() ? 0xCC3B111A : 0xCC122836;
                int border = buff.debuff() ? 0xFFEF4444 : 0xFF38BDF8;
                gui.fill(buffX, buffY, buffX + cellW, buffY + cellH, bg);
                gui.outline(buffX, buffY, cellW, cellH, border);

                String abbrev = abbreviateBuffId(buff.buffId());
                gui.centeredText(font, abbrev, buffX + cellW / 2, buffY + 2, buff.debuff() ? COLOR_TEXT_DANGER : COLOR_TEXT_CYAN);

                String timer = formatSecondsCompact(remainingTicks / 20.0);
                gui.centeredText(font, timer, buffX + cellW / 2, buffY + 12, COLOR_TEXT_WHITE);

                if (buff.stacks() > 1) {
                    gui.text(font, String.valueOf(buff.stacks()), buffX + cellW - 6, buffY + 1, COLOR_TEXT_GOLD);
                }

                buffX += cellW + 2;
                drawn++;
            }
            if (drawn > 0) {
                bottomY = buffY + 22;
            }
        }
        return bottomY;
    }

    private static void renderBottomLeftActionBar(
        GuiGraphicsExtractor gui,
        Font font,
        int screenW,
        int screenH,
        PlayerRpgProfile profile,
        S2C_CombatStatePacket combat,
        long clientWorldTick,
        double smoothTick
    ) {
        // Reserve vanilla hotbar (182px centered) + offhand slot (29px on left) + 10px safety margin
        int leftAvailableWidth = Math.max(120, (screenW / 2) - 128);
        int baseWidth = 186;
        float scale = leftAvailableWidth < baseWidth ? Math.max(0.65F, (float) leftAvailableWidth / baseWidth) : 1.0F;

        int anchorX = 8;
        int anchorBottomY = screenH - 6;

        gui.pose().pushMatrix();
        gui.pose().translate(anchorX, anchorBottomY);
        gui.pose().scale(scale, scale);

        String branchId = profile.classProgress().branchId();
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgClassData branchData = registry.findClass(branchId).orElse(null);

        // Combo 3-Pip Indicator directly above skill slots (only visible during active combo window)
        if (combat != null && combat.comboStep() > 0 && smoothTick < combat.comboExpireTick()) {
            int comboY = -42;
            int step = Mth.clamp(combat.comboStep(), 1, 3);
            for (int i = 0; i < 3; i++) {
                int px = i * 16;
                boolean lit = i < step;
                gui.fill(px, comboY, px + 13, comboY + 4, lit ? 0xFFF4D584 : 0x881B1E28);
                gui.outline(px, comboY, 13, 4, lit ? 0xFFFFF3C4 : 0xAA64748B);
            }
            String comboTag = "x" + step;
            gui.text(font, comboTag, 52, comboY - 2, COLOR_TEXT_GOLD);
        }

        int cursorX = 0;
        long[] cooldownEnds = combat != null ? combat.skillCooldownEndTicks() : new long[0];
        double currentResource = combat != null ? combat.resource() : 100.0;
        double currentStamina = combat != null ? combat.stamina() : 100.0;

        // 5 Skill Slots: Z (0), X (1), C (2), V (3), R Ultimate (4)
        String[] defaultLabels = {"Z", "X", "C", "V", "R"};
        for (int slot = 0; slot < 5; slot++) {
            boolean isUlt = (slot == 4);
            int slotSize = isUlt ? 28 : 24;
            int slotY = -slotSize;

            Identifier frameSprite = isUlt ? RpgHudSprites.SKILL_SLOT_ULT_FRAME : RpgHudSprites.SKILL_SLOT_FRAME;
            Identifier iconSprite = RpgHudSprites.skillIconSprite(branchId, slot);

            gui.blitSprite(RenderPipelines.GUI_TEXTURED, frameSprite, cursorX, slotY, slotSize, slotSize);
            int pad = isUlt ? 4 : 3;
            int iconSize = slotSize - pad * 2;
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, iconSprite, cursorX + pad, slotY + pad, iconSize, iconSize);

            // Check resource/stamina sufficiency from loaded skill data (when available)
            RpgSkillData skillData = resolveSlotSkill(branchData, registry, slot);
            boolean lowResource = skillData != null && (
                (skillData.resourceCost() > 0.0 && currentResource < skillData.resourceCost())
                    || (skillData.staminaCost() > 0.0 && currentStamina < skillData.staminaCost())
            );
            if (lowResource) {
                gui.fill(cursorX + pad, slotY + pad, cursorX + pad + iconSize, slotY + pad + iconSize, COLOR_NO_RESOURCE_VEIL);
            }

            // World-tick cooldown tracking & sweeping curtain overlay
            long cdEnd = slot < cooldownEnds.length ? cooldownEnds[slot] : 0L;
            if (cdEnd > LAST_SEEN_SKILL_CD_END[slot]) {
                long observed = Math.max(1L, cdEnd - clientWorldTick);
                long dataCd = skillData != null && skillData.cooldownTicks() > 0 ? skillData.cooldownTicks() : observed;
                OBSERVED_SKILL_COOLDOWN_TICKS[slot] = Math.max(observed, dataCd);
                LAST_SEEN_SKILL_CD_END[slot] = cdEnd;
            }
            double remTicks = cdEnd - smoothTick;
            if (remTicks > 0.0) {
                long totalCd = Math.max(1L, OBSERVED_SKILL_COOLDOWN_TICKS[slot]);
                float frac = (float) Mth.clamp(remTicks / totalCd, 0.0, 1.0);
                int sweepH = Math.max(1, Math.round(iconSize * frac));
                gui.fill(
                    cursorX + pad,
                    slotY + pad + (iconSize - sweepH),
                    cursorX + pad + iconSize,
                    slotY + pad + iconSize,
                    COLOR_COOLDOWN_VEIL
                );
                String cdText = formatSecondsCompact(remTicks / 20.0);
                gui.centeredText(font, cdText, cursorX + slotSize / 2, slotY + (slotSize - 8) / 2, COLOR_TEXT_WHITE);
            }

            // Corner keybind label
            String keyLabel = RpgKeyMappings.shortKeyLabel(RpgKeyMappings.SKILL_KEYS[slot], defaultLabels[slot]);
            gui.text(font, keyLabel, cursorX + 2, slotY + slotSize - 9, isUlt ? COLOR_TEXT_GOLD : COLOR_TEXT_MUTED);

            cursorX += slotSize + (slot == 3 ? 4 : 2);
        }

        // G: Rechargeable Healing Flask / Spiritual Elixir Slot
        cursorX += 2;
        int flaskSize = 24;
        int flaskY = -flaskSize;
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.FLASK_SLOT_FRAME, cursorX, flaskY, flaskSize, flaskSize);
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.ICON_COMMON_FLASK, cursorX + 3, flaskY + 3, flaskSize - 6, flaskSize - 6);

        int charges = combat != null ? combat.flaskCharges() : profile.flaskProgress().charges();
        int maxCharges = Math.max(1, combat != null ? combat.maxFlaskCharges() : profile.flaskProgress().maxCharges());
        if (charges <= 0) {
            gui.fill(cursorX + 3, flaskY + 3, cursorX + flaskSize - 3, flaskY + flaskSize - 3, COLOR_NO_RESOURCE_VEIL);
        }
        double flaskRem = combat != null ? (combat.flaskCooldownEndTick() - smoothTick) : 0.0;
        if (flaskRem > 0.0) {
            float frac = (float) Mth.clamp(flaskRem / DEFAULT_FLASK_COOLDOWN_TICKS, 0.0, 1.0);
            int sweepH = Math.max(1, Math.round((flaskSize - 6) * frac));
            gui.fill(cursorX + 3, flaskY + 3 + (flaskSize - 6 - sweepH), cursorX + flaskSize - 3, flaskY + flaskSize - 3, COLOR_COOLDOWN_VEIL);
            gui.centeredText(font, formatSecondsCompact(flaskRem / 20.0), cursorX + flaskSize / 2, flaskY + 8, COLOR_TEXT_WHITE);
        }
        // Charge pips along top edge + count at bottom-right
        int pipW = Math.max(2, (flaskSize - 4) / maxCharges - 1);
        for (int c = 0; c < maxCharges; c++) {
            int px = cursorX + 2 + c * (pipW + 1);
            gui.fill(px, flaskY - 4, px + pipW, flaskY - 1, c < charges ? 0xFF4ADE80 : 0x88334155);
        }
        gui.text(font, RpgKeyMappings.shortKeyLabel(RpgKeyMappings.FLASK, "G"), cursorX + 2, flaskY + flaskSize - 9, COLOR_TEXT_MUTED);
        gui.text(font, String.valueOf(charges), cursorX + flaskSize - 7, flaskY + 2, charges > 0 ? 0xFF86EFAC : COLOR_TEXT_DANGER);
        cursorX += flaskSize + 2;

        // Alt: Dodge Roll Slot + I-Frame Highlight
        int dodgeSize = 22;
        int dodgeY = -dodgeSize;
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.DODGE_SLOT_FRAME, cursorX, dodgeY, dodgeSize, dodgeSize);
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.ICON_COMMON_DODGE, cursorX + 3, dodgeY + 3, dodgeSize - 6, dodgeSize - 6);

        boolean inIframe = combat != null && smoothTick < combat.iframeEndTick();
        if (inIframe) {
            gui.outline(cursorX, dodgeY, dodgeSize, dodgeSize, 0xFF67E8F9);
        } else if (currentStamina < DEFAULT_DODGE_STAMINA_COST) {
            gui.fill(cursorX + 3, dodgeY + 3, cursorX + dodgeSize - 3, dodgeY + dodgeSize - 3, COLOR_NO_RESOURCE_VEIL);
        }
        double dodgeRem = combat != null ? (combat.dodgeCooldownEndTick() - smoothTick) : 0.0;
        if (dodgeRem > 0.0) {
            float frac = (float) Mth.clamp(dodgeRem / DEFAULT_DODGE_COOLDOWN_TICKS, 0.0, 1.0);
            int sweepH = Math.max(1, Math.round((dodgeSize - 6) * frac));
            gui.fill(cursorX + 3, dodgeY + 3 + (dodgeSize - 6 - sweepH), cursorX + dodgeSize - 3, dodgeY + dodgeSize - 3, COLOR_COOLDOWN_VEIL);
        }
        gui.text(font, RpgKeyMappings.shortKeyLabel(RpgKeyMappings.DODGE, "ALT"), cursorX + 1, dodgeY + dodgeSize - 9, COLOR_TEXT_CYAN);

        gui.pose().popMatrix();
    }

    private static void renderTopCenterBossBars(
        GuiGraphicsExtractor gui,
        Font font,
        int screenW,
        double smoothTick
    ) {
        Collection<S2C_BossBarSyncPacket> bosses = ClientRpgState.getActiveBossBars();
        if (bosses.isEmpty()) {
            return;
        }

        int barW = 224;
        int hpH = 16;
        int staggerW = 204;
        int staggerH = 8;
        int baseY = 8;
        int count = 0;

        for (S2C_BossBarSyncPacket boss : bosses) {
            if (!boss.active() || count >= 2) {
                continue;
            }
            int x = (screenW - barW) / 2;
            int y = baseY + count * 42;

            // Boss Name + Level + Phase Header
            String localizedName = I18n.exists(boss.nameKey()) ? I18n.get(boss.nameKey()) : boss.bossId();
            String header = String.format(Locale.ROOT, "%s  [Lv.%d · P%d]", localizedName, boss.level(), Math.max(1, boss.phase()));
            gui.centeredText(font, header, screenW / 2, y, COLOR_TEXT_GOLD);

            // Boss HP Bar (explicit crimson underlay + boss_hp_fill sprite for vivid readability at all percentages)
            int hpY = y + 10;
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BOSS_BAR_FRAME, x, hpY, barW, hpH);
            int innerW = barW - 8;
            float hpRatio = (float) Mth.clamp(boss.hp() / Math.max(1.0, boss.maxHp()), 0.0, 1.0);
            int fillW = Math.round(innerW * hpRatio);
            if (fillW > 0) {
                gui.fill(x + 4, hpY + 3, x + 4 + fillW, hpY + hpH - 3, 0xFF9F1D2E);
                gui.fill(x + 4, hpY + 3, x + 4 + fillW, hpY + 5, 0xFFD93848);
                gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BOSS_HP_FILL, x + 4, hpY + 3, fillW, hpH - 6);
            }

            // Phase Threshold Notches (60% & 30%)
            int notch1X = x + 4 + Math.round(innerW * 0.60F);
            int notch2X = x + 4 + Math.round(innerW * 0.30F);
            gui.verticalLine(notch1X, hpY + 2, hpY + hpH - 3, 0xCCDFB968);
            gui.verticalLine(notch2X, hpY + 2, hpY + hpH - 3, 0xCCDFB968);

            String hpTxt = String.format(Locale.ROOT, "%d / %d (%.0f%%)", Math.round(boss.hp()), Math.round(boss.maxHp()), hpRatio * 100.0F);
            gui.centeredText(font, hpTxt, screenW / 2, hpY + 4, COLOR_TEXT_WHITE);

            // Independent Yellow Toughness / Stagger Bar (switches to flashing boss_stagger_broken when broken!)
            int stX = (screenW - staggerW) / 2;
            int stY = hpY + hpH + 2;
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BOSS_STAGGER_FRAME, stX, stY, staggerW, staggerH);
            int stInnerW = staggerW - 4;
            if (boss.staggered()) {
                float pulse = 0.65F + 0.35F * Mth.sin((float) (smoothTick * 0.55));
                int tint = ARGB.color(Math.round(pulse * 255.0F), 255, 255, 255);
                gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BOSS_STAGGER_BROKEN, stX + 2, stY + 2, stInnerW, staggerH - 4, tint);

                String breakLabel = I18n.exists("realmbridge.hud.stagger_break")
                    ? I18n.get("realmbridge.hud.stagger_break")
                    : "STAGGER BREAK!";
                String countdown = String.format(Locale.ROOT, "%s %.1fs", breakLabel, Math.max(0, boss.staggerRemainingTicks()) / 20.0);
                gui.centeredText(font, countdown, screenW / 2, stY + staggerH + 1, COLOR_TEXT_STAGGER);
            } else {
                float stRatio = (float) Mth.clamp(boss.toughness() / Math.max(1.0, boss.maxToughness()), 0.0, 1.0);
                int stFillW = Math.round(stInnerW * stRatio);
                if (stFillW > 0) {
                    gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BOSS_STAGGER_FILL, stX + 2, stY + 2, stFillW, staggerH - 4);
                }
            }

            count++;
        }
    }

    private static void renderLeftPartyPanel(
        GuiGraphicsExtractor gui,
        Font font,
        int startY,
        double smoothTick
    ) {
        List<PartyMemberHudEntry> members = PartyMemberHudEntry.getActiveMembers();
        if (members.isEmpty()) {
            return;
        }
        int x = 8;
        int rowW = 132;
        int rowH = 26;
        int maxShown = Math.min(3, members.size());
        for (int i = 0; i < maxShown; i++) {
            PartyMemberHudEntry m = members.get(i);
            int y = startY + i * (rowH + 3);
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.PANEL_INSET, x, y, rowW, rowH);

            Identifier emblem = RpgHudSprites.classEmblemSprite(m.classId());
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, emblem, x + 3, y + 3, 20, 20);

            String name = m.displayName() != null && m.displayName().length() > 11
                ? m.displayName().substring(0, 11)
                : (m.displayName() == null ? "Ally" : m.displayName());
            gui.text(font, name + " Lv." + m.level(), x + 26, y + 3, m.downed() ? COLOR_TEXT_DANGER : COLOR_TEXT_WHITE);

            int barX = x + 26;
            int barY = y + 14;
            int barW = rowW - 30;
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BAR_FRAME, barX, barY, barW, 8);
            if (m.downed()) {
                float blink = 0.5F + 0.5F * Mth.sin((float) (smoothTick * 0.4));
                int alpha = Math.round(blink * 220.0F);
                gui.fill(barX + 2, barY + 2, barX + barW - 2, barY + 6, ARGB.color(alpha, 239, 68, 68));
            } else {
                float hpRatio = (float) Mth.clamp(m.hp() / Math.max(1.0, m.maxHp()), 0.0, 1.0);
                int fillW = Math.round((barW - 4) * hpRatio);
                if (fillW > 0) {
                    gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.BAR_HP_FILL, barX + 2, barY + 2, fillW, 4);
                }
            }
        }
    }

    private static void renderRightQuestTracker(
        GuiGraphicsExtractor gui,
        Font font,
        int screenW,
        PlayerRpgProfile profile
    ) {
        List<String> pinned = profile.questState().pinnedQuests();
        if (pinned.isEmpty()) {
            return;
        }
        int panelW = 148;
        int x = screenW - panelW - 8;
        int y = 48;
        int shown = Math.min(3, pinned.size());

        Map<String, Map<String, Integer>> activeObjectives = profile.questState().activeObjectives();
        int totalHeight = 20;
        for (int i = 0; i < shown; i++) {
            Map<String, Integer> objs = activeObjectives.getOrDefault(pinned.get(i), Map.of());
            totalHeight += 12 + Math.min(2, Math.max(1, objs.size())) * 10 + 4;
        }

        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.PANEL_INSET, x, y, panelW, totalHeight);
        gui.text(font, "Tracked Quests", x + 6, y + 4, COLOR_TEXT_GOLD);
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, RpgHudSprites.DIVIDER_GOLD, x + 6, y + 14, panelW - 12, 2);

        int cursorY = y + 19;
        for (int i = 0; i < shown; i++) {
            String questId = pinned.get(i);
            String titleKey = "realmbridge.quest." + questId + ".name";
            String title = I18n.exists(titleKey) ? I18n.get(titleKey) : questId;
            if (font.width(title) > panelW - 14) {
                title = font.plainSubstrByWidth(title, panelW - 20) + "...";
            }
            gui.text(font, "• " + title, x + 6, cursorY, COLOR_TEXT_WHITE);
            cursorY += 11;

            Map<String, Integer> objs = activeObjectives.getOrDefault(questId, Map.of());
            if (objs.isEmpty()) {
                gui.text(font, "  In progress", x + 8, cursorY, COLOR_TEXT_MUTED);
                cursorY += 10;
            } else {
                int objShown = 0;
                for (Map.Entry<String, Integer> entry : objs.entrySet()) {
                    if (objShown >= 2) {
                        break;
                    }
                    String line = "  " + entry.getKey() + ": " + entry.getValue();
                    if (font.width(line) > panelW - 16) {
                        line = font.plainSubstrByWidth(line, panelW - 22) + "...";
                    }
                    gui.text(font, line, x + 8, cursorY, COLOR_TEXT_CYAN);
                    cursorY += 10;
                    objShown++;
                }
            }
            cursorY += 3;
        }
    }

    private static void renderPerfectDodgeCornerFlash(
        GuiGraphicsExtractor gui,
        Font font,
        int screenW,
        int screenH,
        double smoothTick
    ) {
        if (perfectDodgeFlashStartTick == Long.MIN_VALUE) {
            return;
        }
        double age = smoothTick - perfectDodgeFlashStartTick;
        if (age < 0.0 || age >= PERFECT_DODGE_FLASH_DURATION_TICKS) {
            return;
        }
        // Corner edge flash during first 8 ticks (zero post-shader, Iris/Sodium compatible)
        if (age < 8.0) {
            float t = (float) (1.0 - age / 8.0);
            int edgeAlpha = Math.round(t * t * 115.0F);
            int edgeColor = ARGB.color(edgeAlpha, 103, 232, 249);
            int thickness = 6;
            gui.fill(0, 0, screenW, thickness, edgeColor);
            gui.fill(0, screenH - thickness, screenW, screenH, edgeColor);
            gui.fill(0, thickness, thickness, screenH - thickness, edgeColor);
            gui.fill(screenW - thickness, thickness, screenW, screenH - thickness, edgeColor);
        }
        float textAlpha = (float) Mth.clamp(1.0 - (age / PERFECT_DODGE_FLASH_DURATION_TICKS), 0.0, 1.0);
        int textArgb = ARGB.color(Math.max(4, Math.round(textAlpha * 255.0F)), 103, 232, 249);
        String label = I18n.exists("realmbridge.hud.perfect_dodge")
            ? I18n.get("realmbridge.hud.perfect_dodge")
            : "PERFECT DODGE!";
        gui.centeredText(font, label, screenW / 2, (screenH / 2) - 28, textArgb);
    }

    private static RpgSkillData resolveSlotSkill(RpgClassData branchData, RpgDataRegistry registry, int slotIndex) {
        if (branchData == null) {
            return null;
        }
        String skillId = branchData.skills().slotByIndex(slotIndex);
        return registry.findSkill(skillId).orElse(null);
    }

    private static String abbreviateBuffId(String buffId) {
        if (buffId == null || buffId.isBlank()) {
            return "BF";
        }
        String clean = buffId.replace("buff_", "").replace("debuff_", "");
        if (clean.length() <= 3) {
            return clean.toUpperCase(Locale.ROOT);
        }
        return clean.substring(0, 3).toUpperCase(Locale.ROOT);
    }

    private static String formatSecondsCompact(double seconds) {
        if (seconds >= 10.0) {
            return String.format(Locale.ROOT, "%d", (int) Math.ceil(seconds));
        }
        return String.format(Locale.ROOT, "%.1f", Math.max(0.1, seconds));
    }
}
