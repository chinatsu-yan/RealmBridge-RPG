package com.realmbridge.rpg.client.screen.forge;

import com.realmbridge.rpg.client.screen.character.M2ClientRegistrar;
import com.realmbridge.rpg.client.screen.character.RpgUiAssets;
import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.network.m2.C2S_ForgeActionPacket;
import com.realmbridge.rpg.common.network.m2.M2ClientState;
import com.realmbridge.rpg.common.network.m2.S2C_ForgeResultPacket;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.item.ForgeAlchemyService;
import com.realmbridge.rpg.server.item.RpgEquipmentGenerator;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Blacksmith / Alchemy Pavilion 4-Tab Progression Screen (docs/02 §4 &amp; docs/06 §3.3):
 * <ol>
 *   <li>Enhance (+0..+15 with Blessing Pity bar) &amp; Lossless Inherit (-1 level, zero break)</li>
 *   <li>Affix-Locked Reforge with Side-by-Side Keep / Replace Preview Confirmation</li>
 *   <li>Gem / Spirit Stone Socketing, Lossless Unsocketing &amp; 3-to-1 Synthesis (T1 -> T4)</li>
 *   <li>Batch Salvage by Rarity Threshold (unbound +0 equipment only)</li>
 * </ol>
 */
public class ForgeAlchemyScreen extends Screen {
    private static final int PANEL_W = 446;
    private static final int PANEL_H = 266;
    private static final int SLOT_SIZE = 22;

    private static final String[] TAB_LABELS = {
        "强化 / 继承", "锁词条重铸", "宝石 / 灵石", "批量分解"
    };
    private static final RpgRarity[] SALVAGE_THRESHOLDS = {
        RpgRarity.COMMON, RpgRarity.UNCOMMON, RpgRarity.RARE, RpgRarity.EPIC
    };

    private int left;
    private int top;
    private int activeTab = 0;

    // Selection state across tabs
    private int selectedGearSlot = -1;
    private int inheritTargetSlot = -1;
    private boolean pickingInheritTarget = false;
    private int lockedAffixIndex = -1;
    private int selectedSocketIndex = 0;
    private int selectedGemInvSlot = -1;
    private String selectedSynthGemId = "";
    private RpgRarity selectedSalvageRarity = RpgRarity.RARE;

    private record SlotHit(int x, int y, int w, int h, ItemStack stack, String kind, int index, String strId) {}

    private final List<SlotHit> hits = new ArrayList<>();

    // Dynamic action buttons
    private RpgUiAssets.NineSliceButton primaryActionBtn;
    private RpgUiAssets.NineSliceButton secondaryActionBtn;
    private RpgUiAssets.NineSliceButton tertiaryActionBtn;

    public ForgeAlchemyScreen() {
        super(Component.translatableWithFallback("realmbridge.gui.forge.title", "双界铁匠铺 / 炼器阁"));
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

        int btnY = this.top + PANEL_H - 36;
        this.primaryActionBtn = this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 178, btnY, 84, 18,
            Component.literal("执行"),
            this::onPrimaryAction
        ));
        this.secondaryActionBtn = this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 266, btnY, 82, 18,
            Component.literal("辅助"),
            this::onSecondaryAction
        ));
        this.tertiaryActionBtn = this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 352, btnY, 80, 18,
            Component.literal("切换"),
            this::onTertiaryAction
        ));

        autoSelectFirstGear();
    }

    private void autoSelectFirstGear() {
        Player player = this.minecraft.player;
        if (player == null) {
            return;
        }
        RpgDataRegistry reg = M2ClientState.getRegistry();
        if (this.selectedGearSlot >= 0 && isRpgGear(player.getInventory().getItem(this.selectedGearSlot), reg)) {
            return;
        }
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            if (isRpgGear(player.getInventory().getItem(i), reg)) {
                this.selectedGearSlot = i;
                return;
            }
        }
        this.selectedGearSlot = -1;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.extractTransparentBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.hits.clear();
        Player player = this.minecraft.player;
        PlayerRpgProfile profile = ClientRpgState.getProfile();
        RpgDataRegistry registry = M2ClientState.getRegistry();

        // Main Starlight panel
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_MAIN, this.left, this.top, PANEL_W, PANEL_H);

        // Live currency & key material counters right-aligned cleanly left of the Character button
        String matSummary = buildHeaderMaterialSummary(player, profile);
        int matW = this.font.width(matSummary);
        int rightBoundary = this.left + PANEL_W - 108;
        int matX = Math.max(this.left + 132, rightBoundary - matW);
        int maxTitleW = Math.max(60, matX - (this.left + 12) - 8);
        graphics.text(this.font, this.font.plainSubstrByWidth(this.title.getString(), maxTitleW), this.left + 12, this.top + 11, RpgUiAssets.COLOR_GOLD, true);
        graphics.text(this.font, matSummary, matX, this.top + 11, RpgUiAssets.COLOR_TEXT_SECONDARY, false);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.DIVIDER_GOLD, this.left + 10, this.top + 26, PANEL_W - 20, 5);

        // 4 Top Tabs
        int tabX = this.left + 10;
        int tabY = this.top + 33;
        int tabW = (PANEL_W - 20) / TAB_LABELS.length;
        for (int i = 0; i < TAB_LABELS.length; i++) {
            int tx = tabX + i * tabW;
            boolean hov = isInside(mouseX, mouseY, tx, tabY, tabW - 3, 18);
            RpgUiAssets.drawTab(graphics, this.font, tx, tabY, tabW - 3, 18, Component.literal(TAB_LABELS[i]), i == this.activeTab, hov);
        }

        // Left Inventory Picker Panel (used on Tabs 0..2) and Right Workbench Panel
        int contentY = this.top + 54;
        int contentH = PANEL_H - 72;
        if (this.activeTab < 3) {
            renderLeftInventoryPicker(graphics, player, registry, this.left + 10, contentY, 160, contentH, mouseX, mouseY);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, this.left + 174, contentY, PANEL_W - 184, contentH);
        } else {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, this.left + 10, contentY, PANEL_W - 20, contentH);
        }

        switch (this.activeTab) {
            case 0 -> renderEnhanceAndInheritTab(graphics, player, profile, registry, this.left + 178, contentY + 6, PANEL_W - 192, mouseX, mouseY);
            case 1 -> renderReforgeTab(graphics, player, profile, registry, this.left + 178, contentY + 6, PANEL_W - 192, mouseX, mouseY);
            case 2 -> renderGemTab(graphics, player, profile, registry, this.left + 178, contentY + 6, PANEL_W - 192, mouseX, mouseY);
            case 3 -> renderBatchSalvageTab(graphics, player, registry, this.left + 16, contentY + 6, PANEL_W - 32, mouseX, mouseY);
            default -> {}
        }

        updateTabButtons(player, profile, registry);
        super.extractRenderState(graphics, mouseX, mouseY, a);

        // Feedback toast bar along bottom
        S2C_ForgeResultPacket last = M2ClientState.getLastForgeResult();
        if (last != null && !last.actionType().startsWith("CLASS_") && !last.actionType().startsWith("ACCESSORY_")) {
            String msg = RpgUiAssets.translateForgeMessage(last.messageKey(), last.messageDetail());
            int col = last.success() ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_NEGATIVE;
            graphics.text(this.font, msg, this.left + 12, this.top + PANEL_H - 13, col, true);
        }

        // Hover RPG tooltip for any item slot
        for (SlotHit hit : this.hits) {
            if (!hit.stack().isEmpty() && isInside(mouseX, mouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                graphics.setTooltipForNextFrame(
                    this.font,
                    Screen.getTooltipFromItem(this.minecraft, hit.stack()),
                    hit.stack().getTooltipImage(),
                    hit.stack(),
                    mouseX,
                    mouseY
                );
                break;
            }
        }
    }

    private void renderLeftInventoryPicker(
        GuiGraphicsExtractor graphics,
        Player player,
        RpgDataRegistry registry,
        int x, int y, int w, int h,
        int mouseX, int mouseY
    ) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, x, y, w, h);
        String header = this.pickingInheritTarget ? "选择继承目标装备" : "背包装备列表";
        graphics.text(this.font, header, x + 6, y + 6,
            this.pickingInheritTarget ? RpgUiAssets.COLOR_INFO_CYAN : RpgUiAssets.COLOR_GOLD, true);

        if (player == null) {
            return;
        }
        Inventory inv = player.getInventory();
        List<Integer> gearSlots = new ArrayList<>();
        List<Integer> gemSlots = new ArrayList<>();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) {
                continue;
            }
            if (isRpgGear(st, registry)) {
                gearSlots.add(i);
            } else if (st.get(RpgDataComponents.GEM_DATA.get()) != null) {
                gemSlots.add(i);
            }
        }

        int cols = 6;
        int maxGearRows = (this.activeTab == 2) ? 3 : 6;
        int shown = Math.min(gearSlots.size(), cols * maxGearRows);
        for (int i = 0; i < shown; i++) {
            int invIdx = gearSlots.get(i);
            ItemStack st = inv.getItem(invIdx);
            int sx = x + 6 + (i % cols) * 25;
            int sy = y + 20 + (i / cols) * 25;
            boolean sel = (invIdx == this.selectedGearSlot) || (this.activeTab == 0 && invIdx == this.inheritTargetSlot);
            boolean hov = isInside(mouseX, mouseY, sx, sy, SLOT_SIZE, SLOT_SIZE);
            RpgUiAssets.drawRpgSlot(graphics, this.font, sx, sy, SLOT_SIZE, st, null, sel, hov);
            this.hits.add(new SlotHit(sx, sy, SLOT_SIZE, SLOT_SIZE, st, "gear_pick", invIdx, ""));
        }

        // On Gem tab, also show inventory Gems / Spirit Stones in bottom half of left panel
        if (this.activeTab == 2) {
            int gemY = y + 104;
            graphics.text(this.font, "背包宝石 / 灵石", x + 6, gemY, RpgUiAssets.COLOR_INFO_CYAN, true);
            int maxGems = Math.min(gemSlots.size(), cols * 3);
            for (int i = 0; i < maxGems; i++) {
                int invIdx = gemSlots.get(i);
                ItemStack st = inv.getItem(invIdx);
                int sx = x + 6 + (i % cols) * 25;
                int sy = gemY + 13 + (i / cols) * 25;
                boolean sel = (invIdx == this.selectedGemInvSlot);
                boolean hov = isInside(mouseX, mouseY, sx, sy, SLOT_SIZE, SLOT_SIZE);
                RpgUiAssets.drawRpgSlot(graphics, this.font, sx, sy, SLOT_SIZE, st, null, sel, hov);
                this.hits.add(new SlotHit(sx, sy, SLOT_SIZE, SLOT_SIZE, st, "gem_pick", invIdx, ""));
            }
        }
    }

    private void renderEnhanceAndInheritTab(
        GuiGraphicsExtractor graphics,
        Player player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int x, int y, int w,
        int mouseX, int mouseY
    ) {
        ItemStack stack = getSelectedGear(player);
        RpgEquipmentData eq = stack.isEmpty() ? null : stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (eq == null) {
            graphics.text(this.font, "请从左侧选择一件 RPG 装备进行强化或继承", x + 6, y + 20, RpgUiAssets.COLOR_TEXT_MUTED, false);
            return;
        }

        // Selected item showcase
        RpgUiAssets.drawRpgSlot(graphics, this.font, x + 6, y + 4, 26, stack, null, true, false);
        this.hits.add(new SlotHit(x + 6, y + 4, 26, 26, stack, "display", this.selectedGearSlot, ""));

        RpgRarity rarity = RpgRarity.fromId(eq.rarity());
        String itemName = stack.getHoverName().getString();
        graphics.text(this.font, itemName, x + 38, y + 5, RpgUiAssets.argb(rarity.colorRgb()), true);
        graphics.text(this.font, "当前强化: +" + eq.enhanceLevel() + " / +" + ForgeAlchemyService.MAX_ENHANCE_LEVEL
            + "  ·  主属性 +" + (eq.enhanceLevel() * 4) + "%", x + 38, y + 17, RpgUiAssets.COLOR_GOLD, false);

        // Enhance preview + Blessing Pity Bar
        if (eq.enhanceLevel() >= ForgeAlchemyService.MAX_ENHANCE_LEVEL) {
            graphics.text(this.font, "已满级 (+15)！可无损继承至更高装等同部位装备。", x + 6, y + 38, RpgUiAssets.COLOR_POSITIVE, true);
        } else {
            ForgeAlchemyService.EnhanceCost cost = ForgeAlchemyService.computeEnhanceCost(eq.enhanceLevel());
            boolean pity = eq.blessProgress() >= ForgeAlchemyService.BLESS_PITY_CAP;
            String rateStr = pity ? "100% (祝福保底必成!)" : String.format(Locale.ROOT, "%.0f%% (失败不碎不降)", cost.baseSuccessChance() * 100.0);
            graphics.text(this.font, "下一级: +" + (eq.enhanceLevel() + 1) + "  主属性 +" + ((eq.enhanceLevel() + 1) * 4) + "%",
                x + 6, y + 36, RpgUiAssets.COLOR_TEXT_PRIMARY, true);
            graphics.text(this.font, "成功率: " + rateStr, x + 6, y + 48,
                pity ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_INFO_CYAN, false);

            // Blessing Pity progress bar
            double blessRatio = eq.blessProgress() / (double) ForgeAlchemyService.BLESS_PITY_CAP;
            RpgUiAssets.drawProgressBar(
                graphics, this.font, x + 6, y + 62, w - 12, 14,
                blessRatio, pity ? 0xFF4ADE80 : 0xFFE6A832,
                "祝福保底进度: " + eq.blessProgress() + "% / 100%"
            );

            int ownedStones = countClientMaterial(player, cost.stoneTemplateId());
            String stoneName = Component.translatableWithFallback("realmbridge.item." + cost.stoneTemplateId() + ".name", cost.stoneTemplateId()).getString();
            int stoneCol = ownedStones >= cost.stoneCount() ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_NEGATIVE;
            int goldCol = profile.basics().gold() >= cost.goldCost() ? RpgUiAssets.COLOR_GOLD : RpgUiAssets.COLOR_NEGATIVE;
            graphics.text(this.font, "消耗材料: " + stoneName + " " + ownedStones + "/" + cost.stoneCount(), x + 6, y + 81, stoneCol, false);
            graphics.text(this.font, "消耗金币: " + cost.goldCost() + "G", x + 6, y + 93, goldCol, false);
        }

        // Lossless Inherit Section
        int inhY = y + 108;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.DIVIDER_GOLD, x + 4, inhY, w - 8, 4);
        graphics.text(this.font, "无损强化继承 (-1级 · 永不爆装)", x + 6, inhY + 7, RpgUiAssets.COLOR_GOLD, true);

        ItemStack targetStack = (this.inheritTargetSlot >= 0 && player != null)
            ? player.getInventory().getItem(this.inheritTargetSlot) : ItemStack.EMPTY;
        RpgUiAssets.drawRpgSlot(graphics, this.font, x + 6, inhY + 20, SLOT_SIZE, targetStack, null, this.pickingInheritTarget, false);
        this.hits.add(new SlotHit(x + 6, inhY + 20, SLOT_SIZE, SLOT_SIZE, targetStack, "inherit_slot", this.inheritTargetSlot, ""));

        if (targetStack.isEmpty()) {
            graphics.text(this.font, "点击下方[选目标]后在左侧点选同部位新装备", x + 34, inhY + 24, RpgUiAssets.COLOR_TEXT_MUTED, false);
        } else {
            int transferred = Math.max(0, eq.enhanceLevel() - 1);
            int scrolls = countClientMaterial(player, ForgeAlchemyService.MAT_INHERIT_SCROLL);
            graphics.text(this.font, "目标: " + targetStack.getHoverName().getString(), x + 34, inhY + 20, RpgUiAssets.COLOR_TEXT_PRIMARY, false);
            graphics.text(this.font, "继承后: +" + transferred + "  ·  继承卷轴 " + scrolls + "/1  ·  " + ForgeAlchemyService.computeInheritGoldCost(eq.enhanceLevel()) + "G",
                x + 34, inhY + 32, RpgUiAssets.COLOR_INFO_CYAN, false);
        }
    }

    private void renderReforgeTab(
        GuiGraphicsExtractor graphics,
        Player player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int x, int y, int w,
        int mouseX, int mouseY
    ) {
        ItemStack stack = getSelectedGear(player);
        RpgEquipmentData eq = stack.isEmpty() ? null : stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (eq == null) {
            graphics.text(this.font, "请从左侧选择装备进行锁词条重铸", x + 6, y + 20, RpgUiAssets.COLOR_TEXT_MUTED, false);
            return;
        }
        if (this.lockedAffixIndex >= eq.affixes().size()) {
            this.lockedAffixIndex = -1;
        }

        boolean hasPreview = M2ClientState.hasPendingReforgeForSlot(this.selectedGearSlot);
        graphics.text(this.font, "原词条 (点击可锁定 1 条)", x + 6, y + 4, RpgUiAssets.COLOR_GOLD, true);
        if (hasPreview) {
            graphics.text(this.font, "新词条预览", x + w / 2 + 4, y + 4, RpgUiAssets.COLOR_POSITIVE, true);
        }

        int halfW = hasPreview ? (w / 2 - 8) : (w - 12);
        for (int i = 0; i < eq.affixes().size(); i++) {
            int rowY = y + 18 + i * 20;
            boolean locked = (i == this.lockedAffixIndex);
            boolean hov = isInside(mouseX, mouseY, x + 4, rowY, halfW, 17);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, locked ? RpgUiAssets.TAB_ACTIVE : RpgUiAssets.SLOT_BG, x + 4, rowY, halfW, 17);
            if (locked) {
                graphics.outline(x + 4, rowY, halfW, 17, RpgUiAssets.COLOR_GOLD);
            } else if (hov) {
                graphics.outline(x + 4, rowY, halfW, 17, RpgUiAssets.COLOR_HOVER_RING);
            }
            String prefix = locked ? "🔒 " : "○ ";
            Component line = Component.literal(prefix).append(RpgUiAssets.formatAffixComponent(eq.affixes().get(i), registry));
            graphics.text(this.font, line, x + 8, rowY + 4, RpgUiAssets.COLOR_TEXT_PRIMARY, false);
            this.hits.add(new SlotHit(x + 4, rowY, halfW, 17, ItemStack.EMPTY, "lock_affix", i, ""));
        }

        if (hasPreview) {
            List<RpgEquipmentData.AffixInstance> preview = M2ClientState.getPendingReforgeAffixes();
            int px = x + w / 2 + 4;
            for (int i = 0; i < preview.size(); i++) {
                int rowY = y + 18 + i * 20;
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.SLOT_BG, px, rowY, halfW, 17);
                graphics.outline(px, rowY, halfW, 17, 0x8855EE77);
                graphics.text(this.font, RpgUiAssets.formatAffixComponent(preview.get(i), registry), px + 4, rowY + 4, RpgUiAssets.COLOR_TEXT_PRIMARY, false);
            }
        }

        // Cost breakdown
        boolean lock = this.lockedAffixIndex >= 0;
        long goldCost = ForgeAlchemyService.computeReforgeGoldCost(eq.itemLevel(), lock);
        int stones = countClientMaterial(player, ForgeAlchemyService.MAT_REFORGE_STONE);
        int seals = countClientMaterial(player, ForgeAlchemyService.MAT_AFFIX_LOCK_SEAL);
        int infoY = y + 112;
        graphics.text(this.font, "重铸石: " + stones + "/1  ·  金币: " + goldCost + "G"
            + (lock ? ("  ·  固元印: " + seals + "/1") : "  (未锁词条)"),
            x + 6, infoY, RpgUiAssets.COLOR_TEXT_SECONDARY, false);
        graphics.text(this.font, hasPreview ? "请对比左右词条后选择 [保留旧词条] 或 [替换新词条]" : "重铸前先生成预览，可安全反悔保留原词条！",
            x + 6, infoY + 14, hasPreview ? RpgUiAssets.COLOR_GOLD : RpgUiAssets.COLOR_INFO_CYAN, false);
    }

    private void renderGemTab(
        GuiGraphicsExtractor graphics,
        Player player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int x, int y, int w,
        int mouseX, int mouseY
    ) {
        // Upper section: Equipment Socket Management
        graphics.text(this.font, "装备宝石 / 灵石孔位 (无损拆卸)", x + 6, y + 4, RpgUiAssets.COLOR_GOLD, true);
        ItemStack gearStack = getSelectedGear(player);
        RpgEquipmentData eq = gearStack.isEmpty() ? null : gearStack.get(RpgDataComponents.EQUIPMENT_DATA.get());

        if (eq == null || eq.gemSockets().isEmpty()) {
            graphics.text(this.font, "选中带宝石孔的装备后可进行镶嵌 / 拆卸", x + 6, y + 18, RpgUiAssets.COLOR_TEXT_MUTED, false);
        } else {
            if (this.selectedSocketIndex >= eq.gemSockets().size()) {
                this.selectedSocketIndex = 0;
            }
            for (int i = 0; i < eq.gemSockets().size(); i++) {
                String gemId = eq.gemSockets().get(i);
                int sx = x + 6 + i * 82;
                int sy = y + 18;
                boolean sel = (i == this.selectedSocketIndex);
                boolean hov = isInside(mouseX, mouseY, sx, sy, 78, 28);
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sel ? RpgUiAssets.TAB_ACTIVE : RpgUiAssets.SLOT_BG, sx, sy, 78, 28);
                if (sel) {
                    graphics.outline(sx, sy, 78, 28, RpgUiAssets.COLOR_SELECTED_RING);
                } else if (hov) {
                    graphics.outline(sx, sy, 78, 28, RpgUiAssets.COLOR_HOVER_RING);
                }
                if (gemId == null || gemId.isBlank()) {
                    graphics.text(this.font, "孔位 #" + (i + 1), sx + 6, sy + 5, RpgUiAssets.COLOR_TEXT_SECONDARY, false);
                    graphics.text(this.font, "◇ 空孔", sx + 6, sy + 15, RpgUiAssets.COLOR_TEXT_MUTED, false);
                } else {
                    var defOpt = registry.findGem(gemId);
                    String gName = defOpt.map(g -> Component.translatableWithFallback(g.nameKey(), g.id()).getString()).orElse(gemId);
                    int col = defOpt.map(g -> RpgUiAssets.argb(g.rarity().colorRgb())).orElse(RpgUiAssets.COLOR_INFO_CYAN);
                    graphics.text(this.font, this.font.plainSubstrByWidth(gName, 68), sx + 5, sy + 5, col, true);
                    graphics.text(this.font, "T" + defOpt.map(RpgEquipmentModels.GemDataDef::tier).orElse(1) + " 已镶嵌",
                        sx + 5, sy + 15, RpgUiAssets.COLOR_POSITIVE, false);
                }
                this.hits.add(new SlotHit(sx, sy, 78, 28, ItemStack.EMPTY, "socket_pick", i, gemId == null ? "" : gemId));
            }
        }

        // Lower section: 3-to-1 Gem Synthesis (T1 -> T4)
        int synY = y + 58;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.DIVIDER_GOLD, x + 4, synY, w - 8, 4);
        graphics.text(this.font, "同阶宝石 / 灵石 3 合 1 升阶 (T1 → T4)", x + 6, synY + 8, RpgUiAssets.COLOR_GOLD, true);

        Map<String, Integer> ownedGems = countAllClientGems(player);
        List<String> upgradeable = new ArrayList<>();
        for (var e : ownedGems.entrySet()) {
            var defOpt = registry.findGem(e.getKey());
            if (defOpt.isPresent() && defOpt.get().tier() < 4 && !defOpt.get().upgradeResultId().isBlank()) {
                upgradeable.add(e.getKey());
            }
        }
        if (this.selectedSynthGemId.isBlank() && !upgradeable.isEmpty()) {
            this.selectedSynthGemId = upgradeable.get(0);
        }

        if (upgradeable.isEmpty()) {
            graphics.text(this.font, "背包中暂无可升阶的 T1~T3 宝石 / 灵石", x + 6, synY + 24, RpgUiAssets.COLOR_TEXT_MUTED, false);
        } else {
            for (int i = 0; i < Math.min(4, upgradeable.size()); i++) {
                String gid = upgradeable.get(i);
                RpgEquipmentModels.GemDataDef def = registry.findGem(gid).orElseThrow();
                int cnt = ownedGems.getOrDefault(gid, 0);
                int rx = x + 6;
                int ry = synY + 22 + i * 19;
                int rw = w - 12;
                boolean sel = gid.equals(this.selectedSynthGemId);
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sel ? RpgUiAssets.TAB_ACTIVE : RpgUiAssets.SLOT_BG, rx, ry, rw, 17);
                if (sel) {
                    graphics.outline(rx, ry, rw, 17, RpgUiAssets.COLOR_GOLD);
                }
                String gName = Component.translatableWithFallback(def.nameKey(), gid).getString();
                graphics.text(this.font, gName + " [T" + def.tier() + "→T" + (def.tier() + 1) + "]", rx + 5, ry + 4, RpgUiAssets.argb(def.rarity().colorRgb()), false);
                String qty = cnt + "/3  (" + def.upgradeCostGold() + "G)";
                graphics.text(this.font, qty, rx + rw - this.font.width(qty) - 5, ry + 4,
                    cnt >= 3 ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_NEGATIVE, false);
                this.hits.add(new SlotHit(rx, ry, rw, 17, ItemStack.EMPTY, "synth_pick", i, gid));
            }
        }
    }

    private void renderBatchSalvageTab(
        GuiGraphicsExtractor graphics,
        Player player,
        RpgDataRegistry registry,
        int x, int y, int w,
        int mouseX, int mouseY
    ) {
        graphics.text(this.font, "选择批量分解品质上限（仅分解背包未绑定且 +0 装备，自动跳过已强化/已绑定装）",
            x + 4, y + 4, RpgUiAssets.COLOR_GOLD, true);

        int pillW = (w - 20) / SALVAGE_THRESHOLDS.length;
        for (int i = 0; i < SALVAGE_THRESHOLDS.length; i++) {
            RpgRarity r = SALVAGE_THRESHOLDS[i];
            int px = x + 4 + i * (pillW + 4);
            int py = y + 20;
            boolean sel = (r == this.selectedSalvageRarity);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sel ? RpgUiAssets.TAB_ACTIVE : RpgUiAssets.SLOT_BG, px, py, pillW, 20);
            if (sel) {
                graphics.outline(px, py, pillW, 20, RpgUiAssets.argb(r.colorRgb()));
            }
            String label = RpgUiAssets.rarityName(r).getString() + "及以下";
            graphics.centeredText(this.font, label, px + pillW / 2, py + 6, RpgUiAssets.argb(r.colorRgb()));
            this.hits.add(new SlotHit(px, py, pillW, 20, ItemStack.EMPTY, "salvage_rarity", i, r.id()));
        }

        // Preview matching inventory items
        List<ItemStack> matches = new ArrayList<>();
        long estGold = 0L;
        if (player != null) {
            Inventory inv = player.getInventory();
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
                ItemStack st = inv.getItem(i);
                RpgEquipmentData eq = st.isEmpty() ? null : st.get(RpgDataComponents.EQUIPMENT_DATA.get());
                if (eq == null) {
                    continue;
                }
                var tpl = registry.findItemTemplate(eq.templateId()).orElse(null);
                if (ForgeAlchemyService.isEligibleForBatchSalvage(eq, tpl, this.selectedSalvageRarity)) {
                    matches.add(st);
                    estGold += Math.max(12L, tpl.sellPriceGold() / 2L);
                }
            }
        }

        graphics.text(this.font, "待分解装备 (" + matches.size() + " 件)  ·  预计返还金币: +" + estGold + "G + 强化石/重铸石",
            x + 4, y + 48, RpgUiAssets.COLOR_INFO_CYAN, true);

        int cols = Math.max(1, (w - 8) / 25);
        int maxShow = Math.min(matches.size(), cols * 3);
        for (int i = 0; i < maxShow; i++) {
            int sx = x + 4 + (i % cols) * 25;
            int sy = y + 64 + (i / cols) * 25;
            ItemStack st = matches.get(i);
            boolean hov = isInside(mouseX, mouseY, sx, sy, SLOT_SIZE, SLOT_SIZE);
            RpgUiAssets.drawRpgSlot(graphics, this.font, sx, sy, SLOT_SIZE, st, null, false, hov);
            this.hits.add(new SlotHit(sx, sy, SLOT_SIZE, SLOT_SIZE, st, "salvage_preview", i, ""));
        }
    }

    private void updateTabButtons(Player player, PlayerRpgProfile profile, RpgDataRegistry registry) {
        ItemStack gear = getSelectedGear(player);
        RpgEquipmentData eq = gear.isEmpty() ? null : gear.get(RpgDataComponents.EQUIPMENT_DATA.get());

        switch (this.activeTab) {
            case 0 -> { // Enhance & Inherit
                this.primaryActionBtn.visible = true;
                this.secondaryActionBtn.visible = true;
                this.tertiaryActionBtn.visible = true;
                this.primaryActionBtn.setMessage(Component.literal("强化装备"));
                this.primaryActionBtn.active = eq != null && eq.enhanceLevel() < ForgeAlchemyService.MAX_ENHANCE_LEVEL;
                this.secondaryActionBtn.setMessage(Component.literal("无损继承"));
                this.secondaryActionBtn.active = eq != null && eq.enhanceLevel() >= 2 && this.inheritTargetSlot >= 0;
                this.tertiaryActionBtn.setMessage(Component.literal(this.pickingInheritTarget ? "取消选目标" : "选继承目标"));
                this.tertiaryActionBtn.active = eq != null && eq.enhanceLevel() >= 2;
            }
            case 1 -> { // Reforge
                boolean hasPreview = M2ClientState.hasPendingReforgeForSlot(this.selectedGearSlot);
                this.primaryActionBtn.visible = true;
                this.secondaryActionBtn.visible = hasPreview;
                this.tertiaryActionBtn.visible = hasPreview;
                this.primaryActionBtn.setMessage(Component.literal("生成重铸预览"));
                this.primaryActionBtn.active = eq != null && !eq.affixes().isEmpty();
                this.secondaryActionBtn.setMessage(Component.literal("替换新词条"));
                this.secondaryActionBtn.active = hasPreview;
                this.tertiaryActionBtn.setMessage(Component.literal("保留旧词条"));
                this.tertiaryActionBtn.active = hasPreview;
            }
            case 2 -> { // Gems
                this.primaryActionBtn.visible = true;
                this.secondaryActionBtn.visible = true;
                this.tertiaryActionBtn.visible = true;
                this.primaryActionBtn.setMessage(Component.literal("镶嵌宝石"));
                this.primaryActionBtn.active = eq != null && !eq.gemSockets().isEmpty() && this.selectedGemInvSlot >= 0;
                this.secondaryActionBtn.setMessage(Component.literal("无损拆卸"));
                this.secondaryActionBtn.active = eq != null && this.selectedSocketIndex < eq.gemSockets().size()
                    && !eq.gemSockets().get(this.selectedSocketIndex).isBlank();
                this.tertiaryActionBtn.setMessage(Component.literal("3合1 升阶"));
                this.tertiaryActionBtn.active = !this.selectedSynthGemId.isBlank();
            }
            case 3 -> { // Batch Salvage
                this.primaryActionBtn.visible = true;
                this.secondaryActionBtn.visible = false;
                this.tertiaryActionBtn.visible = false;
                this.primaryActionBtn.setMessage(Component.literal("确认批量分解"));
                this.primaryActionBtn.active = true;
            }
            default -> {}
        }
    }

    private void onPrimaryAction() {
        switch (this.activeTab) {
            case 0 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.ENHANCE, this.selectedGearSlot, -1, -1, ""
            ));
            case 1 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.REFORGE_PREVIEW, this.selectedGearSlot, -1, this.lockedAffixIndex, ""
            ));
            case 2 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.SOCKET_GEM, this.selectedGearSlot, this.selectedGemInvSlot, this.selectedSocketIndex, ""
            ));
            case 3 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.BATCH_SALVAGE, -1, -1, -1, this.selectedSalvageRarity.id()
            ));
            default -> {}
        }
    }

    private void onSecondaryAction() {
        switch (this.activeTab) {
            case 0 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.INHERIT, this.selectedGearSlot, this.inheritTargetSlot, -1, ""
            ));
            case 1 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.REFORGE_CONFIRM_REPLACE, this.selectedGearSlot, -1, -1, ""
            ));
            case 2 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.UNSOCKET_GEM, this.selectedGearSlot, -1, this.selectedSocketIndex, ""
            ));
            default -> {}
        }
    }

    private void onTertiaryAction() {
        switch (this.activeTab) {
            case 0 -> this.pickingInheritTarget = !this.pickingInheritTarget;
            case 1 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.REFORGE_CONFIRM_KEEP, this.selectedGearSlot, -1, -1, ""
            ));
            case 2 -> ClientPacketDistributor.sendToServer(new C2S_ForgeActionPacket(
                C2S_ForgeActionPacket.Action.SYNTHESIZE_GEM, -1, -1, -1, this.selectedSynthGemId
            ));
            default -> {}
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();

        // Top 4 tab clicks
        int tabX = this.left + 10;
        int tabY = this.top + 33;
        int tabW = (PANEL_W - 20) / TAB_LABELS.length;
        for (int i = 0; i < TAB_LABELS.length; i++) {
            int tx = tabX + i * tabW;
            if (isInside(mx, my, tx, tabY, tabW - 3, 18)) {
                this.activeTab = i;
                this.pickingInheritTarget = false;
                RpgUiAssets.playClickSound();
                return true;
            }
        }

        for (SlotHit hit : this.hits) {
            if (!isInside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                continue;
            }
            RpgUiAssets.playClickSound();
            switch (hit.kind()) {
                case "gear_pick" -> {
                    if (this.activeTab == 0 && this.pickingInheritTarget) {
                        this.inheritTargetSlot = hit.index();
                        this.pickingInheritTarget = false;
                    } else {
                        this.selectedGearSlot = hit.index();
                        this.lockedAffixIndex = -1;
                        this.selectedSocketIndex = 0;
                    }
                }
                case "gem_pick" -> this.selectedGemInvSlot = hit.index();
                case "lock_affix" -> this.lockedAffixIndex = (this.lockedAffixIndex == hit.index()) ? -1 : hit.index();
                case "socket_pick" -> this.selectedSocketIndex = hit.index();
                case "synth_pick" -> this.selectedSynthGemId = hit.strId();
                case "salvage_rarity" -> this.selectedSalvageRarity = RpgRarity.fromId(hit.strId());
                default -> {}
            }
            return true;
        }
        return false;
    }

    private ItemStack getSelectedGear(Player player) {
        if (player == null || this.selectedGearSlot < 0 || this.selectedGearSlot >= Inventory.INVENTORY_SIZE) {
            return ItemStack.EMPTY;
        }
        return player.getInventory().getItem(this.selectedGearSlot);
    }

    private static boolean isRpgGear(ItemStack stack, RpgDataRegistry registry) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (eq == null || eq.templateId().isBlank()) {
            return false;
        }
        return registry.findItemTemplate(eq.templateId())
            .map(t -> RpgEquipmentGenerator.isGearCategory(t.category()))
            .orElse(true);
    }

    private static String buildHeaderMaterialSummary(Player player, PlayerRpgProfile profile) {
        int s1 = countClientMaterial(player, ForgeAlchemyService.MAT_ENHANCE_T1);
        int s2 = countClientMaterial(player, ForgeAlchemyService.MAT_ENHANCE_T2);
        int s3 = countClientMaterial(player, ForgeAlchemyService.MAT_ENHANCE_T3);
        int rf = countClientMaterial(player, ForgeAlchemyService.MAT_REFORGE_STONE);
        return profile.basics().gold() + "G · 石:" + s1 + "/" + s2 + "/" + s3 + " · 洗:" + rf;
    }

    private static int countClientMaterial(Player player, String templateId) {
        if (player == null) {
            return 0;
        }
        int total = 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) {
                continue;
            }
            RpgEquipmentData eq = st.get(RpgDataComponents.EQUIPMENT_DATA.get());
            if (eq != null && templateId.equals(eq.templateId())) {
                total += st.getCount();
            }
        }
        return total;
    }

    private static Map<String, Integer> countAllClientGems(Player player) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (player == null) {
            return counts;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) {
                continue;
            }
            RpgEquipmentData.GemData gd = st.get(RpgDataComponents.GEM_DATA.get());
            if (gd != null && !gd.gemId().isBlank()) {
                counts.merge(gd.gemId(), st.getCount(), Integer::sum);
            }
        }
        return counts;
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
