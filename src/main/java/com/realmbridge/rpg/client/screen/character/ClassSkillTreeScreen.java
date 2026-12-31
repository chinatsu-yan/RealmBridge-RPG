package com.realmbridge.rpg.client.screen.character;

import com.google.gson.JsonObject;
import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.network.m2.C2S_SelectClassPacket;
import com.realmbridge.rpg.common.network.m2.M2ClientState;
import com.realmbridge.rpg.common.network.m2.S2C_ForgeResultPacket;
import com.realmbridge.rpg.server.clazz.ClassProgressionService;
import com.realmbridge.rpg.server.clazz.SkillExecutionEngine;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * 3-Tier Class Evolution, Skill Loadout &amp; Specialization Talent Tree Screen (default key {@code K}, docs/01 §2-§3 &amp; docs/06 §3.3).
 */
public class ClassSkillTreeScreen extends Screen {
    private static final int PANEL_W = 446;
    private static final int PANEL_H = 264;

    private static final String[] ARCHETYPE_ORDER = {
        "warrior", "mage", "ranger", "sword_cultivator", "body_cultivator", "daoist"
    };
    private static final String[] SKILL_KEY_LABELS = {"普1", "普2", "普3", "Z", "X", "C", "V", "R"};

    private int left;
    private int top;

    private String inspectedArchetypeId = "warrior";
    private String inspectedBranchId = "paladin";
    private String inspectedSpecId = "paladin_bulwark";
    private int selectedSkillSlotIdx = 3; // default highlight slot Z

    private record HitRect(int x, int y, int w, int h, String kind, String id, int index) {}

    private final List<HitRect> clickRegions = new ArrayList<>();

    private RpgUiAssets.NineSliceButton confirmArchetypeBtn;
    private RpgUiAssets.NineSliceButton confirmBranchBtn;
    private RpgUiAssets.NineSliceButton confirmSpecBtn;

    public ClassSkillTreeScreen() {
        super(Component.translatableWithFallback("realmbridge.gui.class_tree.title", "三层职业进阶树"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        this.clearWidgets();

        // Sync initial inspected tree to player's active progression
        syncSelectionFromProfile();

        // Header nav
        this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + PANEL_W - 96, this.top + 7, 58, 16,
            Component.literal("角色装备"),
            () -> M2ClientRegistrar.openCharacterScreen()
        ));
        this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + PANEL_W - 32, this.top + 7, 22, 16,
            Component.literal("×"),
            this::onClose
        ));

        // Tier action confirm buttons
        this.confirmArchetypeBtn = this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 14, this.top + 114, 134, 16,
            Component.literal("选择大类 (Lv.1)"),
            () -> ClientPacketDistributor.sendToServer(new C2S_SelectClassPacket(
                C2S_SelectClassPacket.Action.SELECT_ARCHETYPE, this.inspectedArchetypeId
            ))
        ));
        this.confirmBranchBtn = this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 158, this.top + 114, 134, 16,
            Component.literal("分支转职 (Lv.10)"),
            () -> ClientPacketDistributor.sendToServer(new C2S_SelectClassPacket(
                C2S_SelectClassPacket.Action.SELECT_BRANCH, this.inspectedBranchId
            ))
        ));
        this.confirmSpecBtn = this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 302, this.top + 114, 130, 16,
            Component.literal("解锁专精 (Lv.20)"),
            () -> ClientPacketDistributor.sendToServer(new C2S_SelectClassPacket(
                C2S_SelectClassPacket.Action.SELECT_SPECIALIZATION, this.inspectedSpecId
            ))
        ));

        // Bottom-right respec controls
        int respecY = this.top + PANEL_H - 27;
        this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 230, respecY, 68, 16,
            Component.literal("洗天赋 0G"),
            () -> ClientPacketDistributor.sendToServer(new C2S_SelectClassPacket(
                C2S_SelectClassPacket.Action.RESPEC_TALENTS, ""
            ))
        ));
        this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 301, respecY, 66, 16,
            Component.literal("洗专精 100G"),
            () -> ClientPacketDistributor.sendToServer(new C2S_SelectClassPacket(
                C2S_SelectClassPacket.Action.RESPEC_SPECIALIZATION, ""
            ))
        ));
        this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 370, respecY, 64, 16,
            Component.literal("洗分支 500G"),
            () -> ClientPacketDistributor.sendToServer(new C2S_SelectClassPacket(
                C2S_SelectClassPacket.Action.RESPEC_BRANCH, ""
            ))
        ));
    }

    private void syncSelectionFromProfile() {
        PlayerRpgProfile profile = ClientRpgState.getProfile();
        RpgDataRegistry registry = M2ClientState.getRegistry();
        if (!profile.classProgress().archetypeId().isBlank()) {
            this.inspectedArchetypeId = profile.classProgress().archetypeId();
        }
        RpgClassData arch = registry.findClass(this.inspectedArchetypeId).orElse(null);
        if (!profile.classProgress().branchId().isBlank()) {
            this.inspectedBranchId = profile.classProgress().branchId();
        } else if (arch != null && !arch.branchIds().isEmpty()) {
            this.inspectedBranchId = arch.branchIds().get(0);
        }
        RpgClassData branch = registry.findClass(this.inspectedBranchId).orElse(null);
        if (!profile.classProgress().specializationId().isBlank()) {
            this.inspectedSpecId = profile.classProgress().specializationId();
        } else if (branch != null && !branch.specializationIds().isEmpty()) {
            this.inspectedSpecId = branch.specializationIds().get(0);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.extractTransparentBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.clickRegions.clear();
        PlayerRpgProfile profile = ClientRpgState.getProfile();
        RpgDataRegistry registry = M2ClientState.getRegistry();

        // Main panel & header (right-align statusStr left of Character button so English titles never collide)
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_MAIN, this.left, this.top, PANEL_W, PANEL_H);

        long nextXp = ClassProgressionService.xpRequiredForNextLevel(profile.level());
        String statusStr = "Lv." + profile.level() + (nextXp > 0 ? (" XP " + profile.basics().xp() + "/" + nextXp) : " [满级]")
            + " · " + profile.basics().gold() + "G";
        int statusW = this.font.width(statusStr);
        int statusRightBound = this.left + PANEL_W - 108;
        int statusX = Math.max(this.left + 128, statusRightBound - statusW);
        int maxTitleW = Math.max(60, statusX - (this.left + 12) - 8);
        graphics.text(this.font, this.font.plainSubstrByWidth(this.title.getString(), maxTitleW), this.left + 12, this.top + 11, RpgUiAssets.COLOR_GOLD, true);
        graphics.text(this.font, statusStr, statusX, this.top + 11, RpgUiAssets.COLOR_TEXT_SECONDARY, true);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.DIVIDER_GOLD, this.left + 10, this.top + 26, PANEL_W - 20, 5);

        // Top 3 Evolution Columns
        renderArchetypeColumn(graphics, profile, registry, this.left + 10, this.top + 33, 142, 100, mouseX, mouseY);
        renderBranchColumn(graphics, profile, registry, this.left + 154, this.top + 33, 142, 100, mouseX, mouseY);
        renderSpecColumn(graphics, profile, registry, this.left + 298, this.top + 33, 138, 100, mouseX, mouseY);

        // Bottom Left: Skill Showcase (Basic 1-3 + Z/X/C/V + R)
        renderSkillPanel(graphics, profile, registry, this.left + 10, this.top + 136, 214, PANEL_H - 148, mouseX, mouseY);

        // Bottom Right: Specialization Talents & Respec
        renderTalentPanel(graphics, profile, registry, this.left + 226, this.top + 136, PANEL_W - 236, PANEL_H - 148, mouseX, mouseY);

        updateConfirmButtonStates(profile, registry);
        super.extractRenderState(graphics, mouseX, mouseY, a);

        // Feedback toast
        S2C_ForgeResultPacket last = M2ClientState.getLastForgeResult();
        if (last != null && last.actionType().startsWith("CLASS_")) {
            String msg = RpgUiAssets.translateForgeMessage(last.messageKey(), last.messageDetail());
            int col = last.success() ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_NEGATIVE;
            graphics.text(this.font, msg, this.left + 12, this.top + PANEL_H - 10, col, true);
        }
    }

    private void renderArchetypeColumn(
        GuiGraphicsExtractor graphics,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int x, int y, int w, int h,
        int mouseX, int mouseY
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, x, y, w, h);
        graphics.text(this.font, "① Lv.1 职业大类", x + 6, y + 5, RpgUiAssets.COLOR_GOLD, true);

        int cardW = 63;
        int cardH = 20;
        for (int i = 0; i < ARCHETYPE_ORDER.length; i++) {
            String id = ARCHETYPE_ORDER[i];
            int cx = x + 6 + (i % 2) * (cardW + 4);
            int cy = y + 17 + (i / 2) * (cardH + 3);
            RpgClassData cls = registry.findClass(id).orElse(null);

            boolean isCurrent = id.equals(profile.classProgress().archetypeId());
            boolean isInspected = id.equals(this.inspectedArchetypeId);
            boolean hov = isInside(mouseX, mouseY, cx, cy, cardW, cardH);

            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, isInspected ? RpgUiAssets.TAB_ACTIVE : RpgUiAssets.SLOT_BG, cx, cy, cardW, cardH);
            if (isCurrent) {
                graphics.outline(cx, cy, cardW, cardH, RpgUiAssets.COLOR_POSITIVE);
            } else if (hov) {
                graphics.outline(cx, cy, cardW, cardH, RpgUiAssets.COLOR_HOVER_RING);
            }

            String icon = cls != null ? cls.icon() : ("class_" + id);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.classIcon(icon), cx + 2, cy + 2, 16, 16);
            String label = Component.translatableWithFallback("realmbridge.class." + id + ".name", id).getString();
            int nameCol = (cls != null && "eastern".equalsIgnoreCase(cls.system())) ? RpgUiAssets.COLOR_EASTERN : RpgUiAssets.COLOR_WESTERN;
            int maxLblW = cardW - 22;
            String clipped = this.font.width(label) > maxLblW
                ? this.font.plainSubstrByWidth(label, Math.max(8, maxLblW - 6)) + ".."
                : label;
            graphics.text(this.font, clipped, cx + 20, cy + 6, nameCol, false);

            this.clickRegions.add(new HitRect(cx, cy, cardW, cardH, "archetype", id, i));
        }
    }

    private void renderBranchColumn(
        GuiGraphicsExtractor graphics,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int x, int y, int w, int h,
        int mouseX, int mouseY
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, x, y, w, h);
        graphics.text(this.font, "② Lv.10 分支职业", x + 6, y + 5, RpgUiAssets.COLOR_GOLD, true);

        RpgClassData arch = registry.findClass(this.inspectedArchetypeId).orElse(null);
        List<String> branches = arch != null ? arch.branchIds() : List.of();
        for (int i = 0; i < Math.min(2, branches.size()); i++) {
            String bid = branches.get(i);
            RpgClassData branch = registry.findClass(bid).orElse(null);
            int cx = x + 6;
            int cy = y + 18 + i * 31;
            int cw = w - 12;
            int ch = 28;

            boolean enabled = branch != null && branch.enabledInV1();
            boolean isCurrent = bid.equals(profile.classProgress().branchId());
            boolean isInspected = bid.equals(this.inspectedBranchId);
            boolean hov = isInside(mouseX, mouseY, cx, cy, cw, ch);

            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, isInspected ? RpgUiAssets.TAB_ACTIVE : RpgUiAssets.SLOT_BG, cx, cy, cw, ch);
            if (isCurrent) {
                graphics.outline(cx, cy, cw, ch, RpgUiAssets.COLOR_POSITIVE);
            } else if (hov) {
                graphics.outline(cx, cy, cw, ch, RpgUiAssets.COLOR_HOVER_RING);
            }

            String icon = branch != null ? branch.icon() : ("class_" + bid);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.classIcon(icon), cx + 4, cy + 4, 20, 20, enabled ? 1.0F : 0.45F);

            String name = Component.translatableWithFallback("realmbridge.class." + bid + ".name", bid).getString();
            graphics.text(this.font, name, cx + 28, cy + 4, enabled ? RpgUiAssets.COLOR_TEXT_PRIMARY : RpgUiAssets.COLOR_TEXT_MUTED, true);

            String sub = enabled
                ? Component.translatableWithFallback("realmbridge.role." + branch.role(), branch.role()).getString()
                : "V1.1 敬请期待";
            graphics.text(this.font, sub, cx + 28, cy + 15, enabled ? RpgUiAssets.COLOR_INFO_CYAN : 0xFFFF8866, false);

            this.clickRegions.add(new HitRect(cx, cy, cw, ch, "branch", bid, i));
        }
    }

    private void renderSpecColumn(
        GuiGraphicsExtractor graphics,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int x, int y, int w, int h,
        int mouseX, int mouseY
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, x, y, w, h);
        graphics.text(this.font, "③ Lv.20 职业专精", x + 6, y + 5, RpgUiAssets.COLOR_GOLD, true);

        RpgClassData branch = registry.findClass(this.inspectedBranchId).orElse(null);
        List<String> specs = branch != null ? branch.specializationIds() : List.of();
        for (int i = 0; i < Math.min(2, specs.size()); i++) {
            String sid = specs.get(i);
            RpgClassData spec = registry.findClass(sid).orElse(null);
            int cx = x + 6;
            int cy = y + 18 + i * 31;
            int cw = w - 12;
            int ch = 28;

            boolean enabled = spec != null && spec.enabledInV1();
            boolean isCurrent = sid.equals(profile.classProgress().specializationId());
            boolean isInspected = sid.equals(this.inspectedSpecId);
            boolean hov = isInside(mouseX, mouseY, cx, cy, cw, ch);

            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, isInspected ? RpgUiAssets.TAB_ACTIVE : RpgUiAssets.SLOT_BG, cx, cy, cw, ch);
            if (isCurrent) {
                graphics.outline(cx, cy, cw, ch, RpgUiAssets.COLOR_POSITIVE);
            } else if (hov) {
                graphics.outline(cx, cy, cw, ch, RpgUiAssets.COLOR_HOVER_RING);
            }

            String icon = spec != null ? spec.icon() : ("class_" + sid);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.classIcon(icon), cx + 4, cy + 4, 20, 20, enabled ? 1.0F : 0.45F);

            String name = Component.translatableWithFallback("realmbridge.class." + sid + ".name", sid).getString();
            graphics.text(this.font, this.font.plainSubstrByWidth(name, cw - 32), cx + 28, cy + 4,
                enabled ? RpgUiAssets.COLOR_TEXT_PRIMARY : RpgUiAssets.COLOR_TEXT_MUTED, true);

            String mechName = extractMechanicName(spec);
            graphics.text(this.font, this.font.plainSubstrByWidth(mechName, cw - 32), cx + 28, cy + 15, RpgUiAssets.COLOR_GOLD_DIM, false);

            this.clickRegions.add(new HitRect(cx, cy, cw, ch, "spec", sid, i));
        }
    }

    private void renderSkillPanel(
        GuiGraphicsExtractor graphics,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int x, int y, int w, int h,
        int mouseX, int mouseY
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, x, y, w, h);
        graphics.text(this.font, "技能详情与倍率预览", x + 6, y + 5, RpgUiAssets.COLOR_GOLD, true);

        RpgClassData branch = registry.findClass(this.inspectedBranchId).orElse(null);
        List<RpgSkillData> loadout = collectBranchSkills(branch, registry);

        for (int i = 0; i < Math.min(8, loadout.size()); i++) {
            int sx = x + 6 + i * 25;
            int sy = y + 18;
            RpgSkillData sk = loadout.get(i);
            boolean sel = (i == this.selectedSkillSlotIdx);
            boolean hov = isInside(mouseX, mouseY, sx, sy, 22, 22);

            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.SLOT_BG, sx, sy, 22, 22);
            if (sk != null) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.skillIcon(sk.icon()), sx + 2, sy + 2, 18, 18);
            }
            if (sel) {
                graphics.outline(sx - 1, sy - 1, 24, 24, RpgUiAssets.COLOR_SELECTED_RING);
            } else if (hov) {
                graphics.outline(sx, sy, 22, 22, RpgUiAssets.COLOR_HOVER_RING);
            }
            graphics.text(this.font, SKILL_KEY_LABELS[i], sx + 2, sy + 13, RpgUiAssets.COLOR_GOLD, true);
            this.clickRegions.add(new HitRect(sx, sy, 22, 22, "skill", sk != null ? sk.id() : "", i));
        }

        // Detailed breakdown of the selected skill
        RpgSkillData activeSkill = (this.selectedSkillSlotIdx >= 0 && this.selectedSkillSlotIdx < loadout.size())
            ? loadout.get(this.selectedSkillSlotIdx) : null;
        int detailY = y + 45;
        if (activeSkill == null) {
            graphics.text(this.font, "选择可用分支以查看招式详情", x + 8, detailY, RpgUiAssets.COLOR_TEXT_MUTED, false);
            return;
        }

        // Apply preview specialization override if inspecting a specialization
        PlayerRpgProfile previewProfile = profile.withClassSelection(this.inspectedArchetypeId, this.inspectedBranchId, this.inspectedSpecId);
        SkillExecutionEngine.EffectiveSkillSpec eff = SkillExecutionEngine.resolveEffectiveSkill(activeSkill, previewProfile, registry);

        String skillName = Component.translatableWithFallback(activeSkill.nameKey(), activeSkill.id()).getString();
        graphics.text(this.font, skillName + "  [Lv." + activeSkill.unlockLevel() + "]", x + 8, detailY,
            RpgUiAssets.argb(RpgUiAssets.elementColorRgb(activeSkill.element())), true);

        double cdr = ClientRpgState.getComputedStats().getOrDefault(RpgStatKey.CDR.key(), 0.0);
        int cdTicks = RpgDamageFormula.effectiveCooldownTicks(eff.effectiveCooldownTicks(), cdr);
        String statLine = String.format(Locale.ROOT, "倍率 %.0f%%  ·  冷却 %.1fs  ·  破韧 %.0f",
            eff.effectiveDamageMult() * 100.0, cdTicks / 20.0, eff.effectiveStaggerDamage());
        graphics.text(this.font, statLine, x + 8, detailY + 13, RpgUiAssets.COLOR_TEXT_PRIMARY, false);

        String costLine = String.format(Locale.ROOT, "消耗 资源%.0f / 耐力%.0f  ·  段数 %d",
            activeSkill.resourceCost(), activeSkill.staminaCost(), activeSkill.hitCount());
        graphics.text(this.font, costLine, x + 8, detailY + 24, RpgUiAssets.COLOR_TEXT_SECONDARY, false);

        Component desc = Component.translatableWithFallback(activeSkill.descKey(), "");
        graphics.textWithWordWrap(this.font, desc, x + 8, detailY + 37, w - 16, RpgUiAssets.COLOR_TEXT_SECONDARY, false);
    }

    private void renderTalentPanel(
        GuiGraphicsExtractor graphics,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int x, int y, int w, int h,
        int mouseX, int mouseY
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, x, y, w, h);
        int pts = profile.classProgress().availableTalentPoints();
        graphics.text(this.font, "专精天赋节点", x + 6, y + 5, RpgUiAssets.COLOR_GOLD, true);
        String ptStr = "可用天赋点: " + pts;
        graphics.text(this.font, ptStr, x + w - this.font.width(ptStr) - 8, y + 5,
            pts > 0 ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_TEXT_MUTED, true);

        RpgClassData spec = registry.findClass(this.inspectedSpecId).orElse(null);
        List<ClassProgressionService.TalentDef> talents = ClassProgressionService.parseTalents(spec);
        boolean viewingOwnedSpec = this.inspectedSpecId.equals(profile.classProgress().specializationId());

        if (talents.isEmpty()) {
            graphics.text(this.font, "当前专精暂无可点天赋", x + 8, y + 24, RpgUiAssets.COLOR_TEXT_MUTED, false);
            return;
        }

        for (int i = 0; i < Math.min(3, talents.size()); i++) {
            ClassProgressionService.TalentDef t = talents.get(i);
            int nx = x + 6;
            int ny = y + 19 + i * 25;
            int nw = w - 12;
            int nh = 22;

            boolean unlocked = viewingOwnedSpec && profile.classProgress().unlockedTalents().contains(t.id());
            boolean canUnlock = viewingOwnedSpec && !unlocked && pts > 0 && profile.level() >= t.unlockLevel();
            boolean hov = isInside(mouseX, mouseY, nx, ny, nw, nh);

            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, unlocked ? RpgUiAssets.TAB_ACTIVE : RpgUiAssets.SLOT_BG, nx, ny, nw, nh);
            if (unlocked) {
                graphics.outline(nx, ny, nw, nh, RpgUiAssets.COLOR_POSITIVE);
            } else if (canUnlock) {
                graphics.outline(nx, ny, nw, nh, hov ? RpgUiAssets.COLOR_GOLD : RpgUiAssets.COLOR_HOVER_RING);
            }

            String tName = Component.translatableWithFallback(t.nameKey(), t.id()).getString();
            String badge = unlocked ? "[已激活]" : (canUnlock ? "[点击激活]" : "[Lv." + t.unlockLevel() + "]");
            int badgeCol = unlocked ? RpgUiAssets.COLOR_POSITIVE : (canUnlock ? RpgUiAssets.COLOR_GOLD : RpgUiAssets.COLOR_TEXT_MUTED);
            int badgeW = this.font.width(badge);
            int maxNameW = Math.max(32, nw - badgeW - 14);
            String clippedName = this.font.width(tName) > maxNameW
                ? this.font.plainSubstrByWidth(tName, Math.max(16, maxNameW - 6)) + ".."
                : tName;
            graphics.text(this.font, clippedName, nx + 5, ny + 3, RpgUiAssets.COLOR_TEXT_PRIMARY, true);
            graphics.text(this.font, badge, nx + nw - badgeW - 5, ny + 3, badgeCol, true);

            String statSummary = formatTalentStats(t);
            graphics.text(this.font, this.font.plainSubstrByWidth(statSummary, nw - 10), nx + 5, ny + 12, RpgUiAssets.COLOR_INFO_CYAN, false);

            if (canUnlock) {
                this.clickRegions.add(new HitRect(nx, ny, nw, nh, "talent", t.id(), i));
            }
        }
    }

    private void updateConfirmButtonStates(PlayerRpgProfile profile, RpgDataRegistry registry) {
        if (this.confirmArchetypeBtn != null) {
            boolean already = this.inspectedArchetypeId.equals(profile.classProgress().archetypeId());
            boolean lockedOther = !profile.classProgress().archetypeId().isBlank() && !already;
            this.confirmArchetypeBtn.active = !already && !lockedOther;
            this.confirmArchetypeBtn.setMessage(Component.literal(already ? "已选当前大类" : (lockedOther ? "大类已锁定" : "确立大类 (Lv.1)")));
        }
        if (this.confirmBranchBtn != null) {
            RpgClassData br = registry.findClass(this.inspectedBranchId).orElse(null);
            boolean enabled = br != null && br.enabledInV1();
            boolean already = this.inspectedBranchId.equals(profile.classProgress().branchId());
            boolean lvOk = br != null && profile.level() >= br.unlockLevel();
            this.confirmBranchBtn.active = enabled && !already && lvOk;
            this.confirmBranchBtn.setMessage(Component.literal(
                already ? "当前激活分支" : (!enabled ? "V1.1 敬请期待" : (lvOk ? "转职此分支" : "需 Lv.10 解锁"))
            ));
        }
        if (this.confirmSpecBtn != null) {
            RpgClassData sp = registry.findClass(this.inspectedSpecId).orElse(null);
            boolean enabled = sp != null && sp.enabledInV1();
            boolean already = this.inspectedSpecId.equals(profile.classProgress().specializationId());
            boolean branchOk = sp != null && sp.parentId().equals(profile.classProgress().branchId());
            boolean lvOk = sp != null && profile.level() >= sp.unlockLevel();
            this.confirmSpecBtn.active = enabled && !already && branchOk && lvOk;
            this.confirmSpecBtn.setMessage(Component.literal(
                already ? "当前激活专精" : (!enabled ? "V1.1 敬请期待" : (!branchOk ? "需先转对应分支" : (lvOk ? "激活此专精" : "需 Lv.20 解锁")))
            ));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();
        RpgDataRegistry registry = M2ClientState.getRegistry();

        for (HitRect rect : this.clickRegions) {
            if (!isInside(mx, my, rect.x(), rect.y(), rect.w(), rect.h())) {
                continue;
            }
            RpgUiAssets.playClickSound();
            switch (rect.kind()) {
                case "archetype" -> {
                    this.inspectedArchetypeId = rect.id();
                    RpgClassData arch = registry.findClass(rect.id()).orElse(null);
                    if (arch != null && !arch.branchIds().isEmpty()) {
                        this.inspectedBranchId = arch.branchIds().get(0);
                        RpgClassData br = registry.findClass(this.inspectedBranchId).orElse(null);
                        if (br != null && !br.specializationIds().isEmpty()) {
                            this.inspectedSpecId = br.specializationIds().get(0);
                        }
                    }
                }
                case "branch" -> {
                    this.inspectedBranchId = rect.id();
                    RpgClassData br = registry.findClass(rect.id()).orElse(null);
                    if (br != null && !br.specializationIds().isEmpty()) {
                        this.inspectedSpecId = br.specializationIds().get(0);
                    }
                }
                case "spec" -> this.inspectedSpecId = rect.id();
                case "skill" -> this.selectedSkillSlotIdx = rect.index();
                case "talent" -> ClientPacketDistributor.sendToServer(new C2S_SelectClassPacket(
                    C2S_SelectClassPacket.Action.UNLOCK_TALENT, rect.id()
                ));
                default -> {}
            }
            return true;
        }
        return false;
    }

    private static List<RpgSkillData> collectBranchSkills(RpgClassData branch, RpgDataRegistry registry) {
        List<RpgSkillData> out = new ArrayList<>(8);
        if (branch == null) {
            return out;
        }
        RpgClassData.SkillLoadout lo = branch.skills();
        for (int i = 0; i < 3; i++) {
            String sid = i < lo.basicCombo().size() ? lo.basicCombo().get(i) : "";
            out.add(registry.findSkill(sid).orElse(null));
        }
        for (int slot = 0; slot < 5; slot++) {
            out.add(registry.findSkill(lo.slotByIndex(slot)).orElse(null));
        }
        return out;
    }

    private static String extractMechanicName(RpgClassData spec) {
        if (spec == null || spec.rawJson() == null || !spec.rawJson().has("core_mechanic")
            || !spec.rawJson().get("core_mechanic").isJsonObject()) {
            return "专精核心机制";
        }
        JsonObject mech = spec.rawJson().getAsJsonObject("core_mechanic");
        String key = mech.has("name_key") && mech.get("name_key").isJsonPrimitive()
            ? mech.get("name_key").getAsString() : "";
        return key.isBlank() ? "专精核心机制" : Component.translatableWithFallback(key, key).getString();
    }

    private static String formatTalentStats(ClassProgressionService.TalentDef talent) {
        StringBuilder sb = new StringBuilder();
        for (var e : talent.stats().entrySet()) {
            if (!sb.isEmpty()) {
                sb.append("  ");
            }
            sb.append("+").append(RpgUiAssets.formatStatValue(e.getKey(), e.getValue()))
                .append(" ").append(RpgUiAssets.statName(e.getKey()).getString());
        }
        return sb.toString();
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
