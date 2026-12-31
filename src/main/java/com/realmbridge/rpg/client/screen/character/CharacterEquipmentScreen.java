package com.realmbridge.rpg.client.screen.character;

import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.network.m2.C2S_EquipAccessoryPacket;
import com.realmbridge.rpg.common.network.m2.M2ClientState;
import com.realmbridge.rpg.common.network.m2.S2C_ForgeResultPacket;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.item.AccessorySlotService;
import com.realmbridge.rpg.server.item.RpgEquipmentGenerator;
import com.realmbridge.rpg.server.item.SetBonusEvaluator;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Character &amp; 10-Slot RPG Equipment Screen (default key {@code I}, docs/06 §3.3).
 *
 * <p>Left column: live 3D player model, 6 read-only vanilla equipment slots, 4 interactive RPG
 * accessory/relic slots with inline compatible bag picker, and total Gear Score.
 * Right column: tabbed view of all 36 RPG stats (Survival/Offense, Crit/Action, Elemental, Sets &amp; Overflow)
 * with active 2pc/4pc set progress and one-click Loot Overflow claim.
 */
public class CharacterEquipmentScreen extends Screen {
    private static final int PANEL_W = 428;
    private static final int PANEL_H = 252;
    private static final int SLOT_SIZE = 22;

    private static final RpgStatKey[] TAB0_STATS = {
        RpgStatKey.MAX_HP, RpgStatKey.PHYS_ATK, RpgStatKey.MAGIC_ATK,
        RpgStatKey.PHYS_DEF, RpgStatKey.MAGIC_DEF, RpgStatKey.DMG_REDUCTION,
        RpgStatKey.HEAL_POWER, RpgStatKey.HEAL_RECEIVED, RpgStatKey.SHIELD_POWER,
        RpgStatKey.LIFESTEAL
    };

    private static final RpgStatKey[] TAB1_STATS = {
        RpgStatKey.CRIT_RATE, RpgStatKey.CRIT_DMG, RpgStatKey.HASTE,
        RpgStatKey.CDR, RpgStatKey.PHYS_PEN, RpgStatKey.MAGIC_PEN,
        RpgStatKey.STAGGER_POWER, RpgStatKey.MOVE_SPEED, RpgStatKey.MAX_STAMINA,
        RpgStatKey.STAMINA_REGEN
    };

    private static final RpgStatKey[] TAB2_DMG_STATS = {
        RpgStatKey.FIRE_DMG, RpgStatKey.ICE_DMG, RpgStatKey.LIGHTNING_DMG, RpgStatKey.NATURE_DMG,
        RpgStatKey.LIGHT_DMG, RpgStatKey.DARK_DMG, RpgStatKey.PHYSICAL_DMG, RpgStatKey.ALL_ELEM_DMG
    };

    private static final RpgStatKey[] TAB2_RES_STATS = {
        RpgStatKey.FIRE_RES, RpgStatKey.ICE_RES, RpgStatKey.LIGHTNING_RES, RpgStatKey.NATURE_RES,
        RpgStatKey.LIGHT_RES, RpgStatKey.DARK_RES, RpgStatKey.PHYSICAL_RES, RpgStatKey.ALL_ELEM_RES
    };

    private static final String[] RIGHT_TAB_NAMES = {
        "基础攻防", "暴击动作", "元素增抗", "套装暂存"
    };

    private int left;
    private int top;
    private int activeRightTab = 0;
    private int selectedAccessorySlot = AccessorySlotService.SLOT_NECKLACE;

    private RpgUiAssets.NineSliceButton unequipBtn;
    private RpgUiAssets.NineSliceButton claimAllBtn;

    private record SlotBox(int x, int y, int size, ItemStack stack, Identifier watermark, int accSlotIndex, int invSlotIndex, int overflowIndex) {}

    private final List<SlotBox> renderedSlots = new ArrayList<>();

    public CharacterEquipmentScreen() {
        super(Component.translatableWithFallback("realmbridge.gui.character.title", "角色面板 · 10 槽装备"));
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

        // Top-right quick navigation buttons
        this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + PANEL_W - 154, this.top + 7, 56, 16,
            Component.literal("职业技能"),
            () -> M2ClientRegistrar.openClassSkillTreeScreen()
        ));
        this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + PANEL_W - 94, this.top + 7, 56, 16,
            Component.literal("锻造炼器"),
            () -> M2ClientRegistrar.openForgeAlchemyScreen()
        ));
        this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + PANEL_W - 32, this.top + 7, 22, 16,
            Component.literal("×"),
            this::onClose
        ));

        // Unequip selected accessory button
        this.unequipBtn = this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + 120, this.top + 183, 66, 16,
            Component.literal("卸下饰品"),
            () -> ClientPacketDistributor.sendToServer(new C2S_EquipAccessoryPacket(
                C2S_EquipAccessoryPacket.Action.UNEQUIP_TO_INVENTORY, this.selectedAccessorySlot, -1
            ))
        ));

        // One-click Claim All Overflow button (shown on Tab 3)
        this.claimAllBtn = this.addRenderableWidget(new RpgUiAssets.NineSliceButton(
            this.left + PANEL_W - 96, this.top + PANEL_H - 30, 82, 18,
            Component.literal("一键领取全部"),
            () -> ClientPacketDistributor.sendToServer(new C2S_EquipAccessoryPacket(
                C2S_EquipAccessoryPacket.Action.CLAIM_OVERFLOW_ALL, -1, -1
            ))
        ));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.extractTransparentBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.renderedSlots.clear();
        Player player = this.minecraft.player;
        PlayerRpgProfile profile = ClientRpgState.getProfile();
        RpgDataRegistry registry = M2ClientState.getRegistry();

        // Main outer nine-slice dark-stone panel
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_MAIN, this.left, this.top, PANEL_W, PANEL_H);

        // Header title & gold divider
        graphics.text(this.font, this.title, this.left + 12, this.top + 11, RpgUiAssets.COLOR_GOLD, true);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.DIVIDER_GOLD, this.left + 10, this.top + 26, PANEL_W - 20, 5);

        // Left & Right inset containers
        int leftBoxX = this.left + 10;
        int leftBoxY = this.top + 34;
        int leftBoxW = 186;
        int leftBoxH = PANEL_H - 44;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, leftBoxX, leftBoxY, leftBoxW, leftBoxH);

        int rightBoxX = this.left + 202;
        int rightBoxY = this.top + 52;
        int rightBoxW = PANEL_W - 212;
        int rightBoxH = PANEL_H - 62;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.PANEL_INSET, rightBoxX, rightBoxY, rightBoxW, rightBoxH);

        // Collect 10 slots & total gear score
        List<ItemStack> tenSlots = collectTenSlots(player, profile);
        int totalGearScore = computeTotalGearScore(tenSlots, registry);

        // Render Left Paperdoll + 10 Slots + Compatible Bag Picker
        renderLeftPaperdoll(graphics, player, profile, registry, totalGearScore, leftBoxX, leftBoxY, leftBoxW, mouseX, mouseY);

        // Render Right Tabs & Selected Tab Content
        renderRightTabs(graphics, rightBoxX, this.top + 34, rightBoxW, mouseX, mouseY);
        renderRightTabContent(graphics, profile, registry, tenSlots, rightBoxX, rightBoxY, rightBoxW, rightBoxH, mouseX, mouseY);

        // Toggle contextual widget visibility
        ItemStack selectedAcc = profile.equipmentExtras().getAccessory(this.selectedAccessorySlot);
        if (this.unequipBtn != null) {
            this.unequipBtn.active = !selectedAcc.isEmpty();
        }
        if (this.claimAllBtn != null) {
            this.claimAllBtn.visible = (this.activeRightTab == 3);
            this.claimAllBtn.active = !profile.equipmentExtras().lootOverflow().isEmpty();
        }

        // Render widgets (buttons)
        super.extractRenderState(graphics, mouseX, mouseY, a);

        // Status banner from last accessory/overflow packet
        S2C_ForgeResultPacket last = M2ClientState.getLastForgeResult();
        if (last != null && last.actionType().startsWith("ACCESSORY_")) {
            String msg = RpgUiAssets.translateForgeMessage(last.messageKey(), last.messageDetail());
            int col = last.success() ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_NEGATIVE;
            graphics.text(this.font, msg, this.left + 12, this.top + PANEL_H - 12, col, true);
        }

        // Hover tooltip for any rendered slot
        for (SlotBox box : this.renderedSlots) {
            if (!box.stack().isEmpty() && isInside(mouseX, mouseY, box.x(), box.y(), box.size(), box.size())) {
                graphics.setTooltipForNextFrame(
                    this.font,
                    Screen.getTooltipFromItem(this.minecraft, box.stack()),
                    box.stack().getTooltipImage(),
                    box.stack(),
                    mouseX,
                    mouseY
                );
                break;
            }
        }
    }

    private void renderLeftPaperdoll(
        GuiGraphicsExtractor graphics,
        Player player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int totalGearScore,
        int bx, int by, int bw,
        int mouseX, int mouseY
    ) {
        // Player identity, class & Gear Score header
        String playerName = player != null ? player.getName().getString() : "冒险者";
        String classLabel = resolveDisplayClassName(profile, registry);
        graphics.text(this.font, playerName + "  Lv." + profile.level(), bx + 8, by + 6, RpgUiAssets.COLOR_TEXT_PRIMARY, true);
        graphics.text(this.font, classLabel, bx + 8, by + 17, RpgUiAssets.COLOR_INFO_CYAN, true);
        String gsText = "评分 " + totalGearScore;
        graphics.text(this.font, gsText, bx + bw - this.font.width(gsText) - 8, by + 6, RpgUiAssets.COLOR_GOLD, true);
        String goldText = profile.basics().gold() + "G";
        graphics.text(this.font, goldText, bx + bw - this.font.width(goldText) - 8, by + 17, 0xFFF4D584, true);

        // Live 3D Player Model in paperdoll center
        int modelX0 = bx + 44;
        int modelY0 = by + 30;
        int modelX1 = bx + 142;
        int modelY1 = by + 118;
        if (player != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(
                graphics, modelX0, modelY0, modelX1, modelY1, 34, 0.0625F, mouseX, mouseY, player
            );
        }

        // Left column: 4 Vanilla Armor slots (read-only)
        EquipmentSlot[] armorSlots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        Identifier[] armorWms = {RpgUiAssets.WM_HELMET, RpgUiAssets.WM_CHESTPLATE, RpgUiAssets.WM_LEGGINGS, RpgUiAssets.WM_BOOTS};
        for (int i = 0; i < 4; i++) {
            int sx = bx + 10;
            int sy = by + 32 + i * 25;
            ItemStack st = player != null ? player.getItemBySlot(armorSlots[i]) : ItemStack.EMPTY;
            boolean hov = isInside(mouseX, mouseY, sx, sy, SLOT_SIZE, SLOT_SIZE);
            RpgUiAssets.drawRpgSlot(graphics, this.font, sx, sy, SLOT_SIZE, st, armorWms[i], false, hov);
            this.renderedSlots.add(new SlotBox(sx, sy, SLOT_SIZE, st, armorWms[i], -1, -1, -1));
        }

        // Right column: 4 Interactive RPG Accessory/Relic slots
        Identifier[] accWms = {RpgUiAssets.WM_NECKLACE, RpgUiAssets.WM_RING, RpgUiAssets.WM_RING, RpgUiAssets.WM_RELIC};
        for (int i = 0; i < PlayerRpgProfile.ACCESSORY_SLOT_COUNT; i++) {
            int sx = bx + bw - SLOT_SIZE - 10;
            int sy = by + 32 + i * 25;
            ItemStack st = profile.equipmentExtras().getAccessory(i);
            boolean sel = (this.selectedAccessorySlot == i);
            boolean hov = isInside(mouseX, mouseY, sx, sy, SLOT_SIZE, SLOT_SIZE);
            RpgUiAssets.drawRpgSlot(graphics, this.font, sx, sy, SLOT_SIZE, st, accWms[i], sel, hov);
            this.renderedSlots.add(new SlotBox(sx, sy, SLOT_SIZE, st, accWms[i], i, -1, -1));
        }

        // Bottom center under model: Mainhand & Offhand (read-only)
        int mhX = bx + 65;
        int ohX = bx + 99;
        int handY = by + 122;
        ItemStack mh = player != null ? player.getItemBySlot(EquipmentSlot.MAINHAND) : ItemStack.EMPTY;
        ItemStack oh = player != null ? player.getItemBySlot(EquipmentSlot.OFFHAND) : ItemStack.EMPTY;
        RpgUiAssets.drawRpgSlot(graphics, this.font, mhX, handY, SLOT_SIZE, mh, RpgUiAssets.WM_WEAPON, false, isInside(mouseX, mouseY, mhX, handY, SLOT_SIZE, SLOT_SIZE));
        RpgUiAssets.drawRpgSlot(graphics, this.font, ohX, handY, SLOT_SIZE, oh, RpgUiAssets.WM_OFFHAND, false, isInside(mouseX, mouseY, ohX, handY, SLOT_SIZE, SLOT_SIZE));
        this.renderedSlots.add(new SlotBox(mhX, handY, SLOT_SIZE, mh, RpgUiAssets.WM_WEAPON, -1, -1, -1));
        this.renderedSlots.add(new SlotBox(ohX, handY, SLOT_SIZE, oh, RpgUiAssets.WM_OFFHAND, -1, -1, -1));

        // Inline compatible accessory picker for the currently selected accessory slot
        String slotLabel = RpgUiAssets.slotName(AccessorySlotService.expectedSlotKey(this.selectedAccessorySlot)).getString();
        graphics.text(this.font, "可穿戴[" + slotLabel + "]:", bx + 8, by + 153, RpgUiAssets.COLOR_GOLD, true);

        List<Integer> compatibleBagSlots = findCompatibleInventoryAccessories(player, this.selectedAccessorySlot, registry);
        int pickerY = by + 168;
        if (compatibleBagSlots.isEmpty()) {
            graphics.text(this.font, "背包中暂无可穿戴件", bx + 8, pickerY + 5, RpgUiAssets.COLOR_TEXT_MUTED, false);
        } else {
            int maxShow = Math.min(7, compatibleBagSlots.size());
            for (int i = 0; i < maxShow; i++) {
                int invIdx = compatibleBagSlots.get(i);
                ItemStack st = player.getInventory().getItem(invIdx);
                int sx = bx + 8 + i * 24;
                boolean hov = isInside(mouseX, mouseY, sx, pickerY, SLOT_SIZE, SLOT_SIZE);
                RpgUiAssets.drawRpgSlot(graphics, this.font, sx, pickerY, SLOT_SIZE, st, null, false, hov);
                this.renderedSlots.add(new SlotBox(sx, pickerY, SLOT_SIZE, st, null, -1, invIdx, -1));
            }
        }
    }

    private void renderRightTabs(GuiGraphicsExtractor graphics, int rx, int ry, int rw, int mouseX, int mouseY) {
        int tabW = rw / RIGHT_TAB_NAMES.length;
        for (int i = 0; i < RIGHT_TAB_NAMES.length; i++) {
            int tx = rx + i * tabW;
            boolean hov = isInside(mouseX, mouseY, tx, ry, tabW - 2, 18);
            RpgUiAssets.drawTab(graphics, this.font, tx, ry, tabW - 2, 18, Component.literal(RIGHT_TAB_NAMES[i]), i == this.activeRightTab, hov);
        }
    }

    private void renderRightTabContent(
        GuiGraphicsExtractor graphics,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        List<ItemStack> tenSlots,
        int rx, int ry, int rw, int rh,
        int mouseX, int mouseY
    ) {
        Map<String, Double> stats = ClientRpgState.getComputedStats();
        int padX = rx + 8;
        int curY = ry + 8;

        switch (this.activeRightTab) {
            case 0 -> renderStatList(graphics, TAB0_STATS, stats, padX, curY, rw - 16);
            case 1 -> renderStatList(graphics, TAB1_STATS, stats, padX, curY, rw - 16);
            case 2 -> {
                graphics.text(this.font, "元素增伤", padX, curY, RpgUiAssets.COLOR_GOLD, true);
                graphics.text(this.font, "元素抗性", padX + (rw - 16) / 2 + 4, curY, RpgUiAssets.COLOR_INFO_CYAN, true);
                curY += 13;
                int halfW = (rw - 24) / 2;
                for (int i = 0; i < TAB2_DMG_STATS.length; i++) {
                    drawCompactStatRow(graphics, TAB2_DMG_STATS[i], stats, padX, curY + i * 19, halfW);
                    drawCompactStatRow(graphics, TAB2_RES_STATS[i], stats, padX + halfW + 8, curY + i * 19, halfW);
                }
            }
            case 3 -> renderSetsAndOverflow(graphics, profile, registry, tenSlots, padX, curY, rw - 16, rh - 16, mouseX, mouseY);
            default -> {}
        }
    }

    private void renderStatList(GuiGraphicsExtractor graphics, RpgStatKey[] keys, Map<String, Double> stats, int x, int y, int width) {
        for (int i = 0; i < keys.length; i++) {
            RpgStatKey key = keys[i];
            int rowY = y + i * 17;
            if (i % 2 == 0) {
                graphics.fill(x - 2, rowY - 2, x + width + 2, rowY + 12, 0x22FFFFFF);
            }
            double val = stats.getOrDefault(key.key(), key.defaultBase());
            graphics.text(this.font, RpgUiAssets.statName(key), x + 2, rowY, RpgUiAssets.COLOR_TEXT_SECONDARY, false);
            String valStr = RpgUiAssets.formatStatValue(key, val);
            graphics.text(this.font, valStr, x + width - this.font.width(valStr) - 2, rowY, RpgUiAssets.COLOR_TEXT_PRIMARY, true);
        }
    }

    private void drawCompactStatRow(GuiGraphicsExtractor graphics, RpgStatKey key, Map<String, Double> stats, int x, int y, int width) {
        double val = stats.getOrDefault(key.key(), key.defaultBase());
        String shortLabel = RpgUiAssets.statName(key).getString();
        if (this.font.width(shortLabel) > width - 34) {
            shortLabel = this.font.plainSubstrByWidth(shortLabel, width - 38) + "…";
        }
        String valStr = RpgUiAssets.formatStatValue(key, val);
        graphics.text(this.font, shortLabel, x, y, RpgUiAssets.COLOR_TEXT_SECONDARY, false);
        int valCol = val > 0.0001 ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_TEXT_MUTED;
        graphics.text(this.font, valStr, x + width - this.font.width(valStr), y, valCol, false);
    }

    private void renderSetsAndOverflow(
        GuiGraphicsExtractor graphics,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        List<ItemStack> tenSlots,
        int x, int y, int width, int height,
        int mouseX, int mouseY
    ) {
        graphics.text(this.font, "套装激活进度", x, y, RpgUiAssets.COLOR_GOLD, true);
        int curY = y + 12;

        SetBonusEvaluator.EvaluationResult eval = SetBonusEvaluator.evaluateStacks(tenSlots, registry);
        if (eval.sets().isEmpty()) {
            graphics.text(this.font, "尚未穿戴套装装备（支持 2/4 件套与裂界散搭）", x, curY, RpgUiAssets.COLOR_TEXT_MUTED, false);
            curY += 16;
        } else {
            for (SetBonusEvaluator.ActiveSetSummary set : eval.sets()) {
                if (curY > y + 92) {
                    break;
                }
                String name = Component.translatableWithFallback(set.nameKey(), set.setId()).getString();
                graphics.text(this.font, name + " (" + set.equippedPieces() + "/" + set.maxPieces() + ")", x, curY, 0xFFF4D584, true);
                curY += 11;
                for (SetBonusEvaluator.SetBonusStatus status : set.bonusStatuses()) {
                    String desc = Component.translatableWithFallback(status.descKey(), status.requiredPieces() + "件效果").getString();
                    if (this.font.width(desc) > width - 28) {
                        desc = this.font.plainSubstrByWidth(desc, width - 32) + "…";
                    }
                    int col = status.active() ? RpgUiAssets.COLOR_POSITIVE : RpgUiAssets.COLOR_TEXT_MUTED;
                    graphics.text(this.font, (status.active() ? "✔" : "·") + status.requiredPieces() + "件 " + desc, x + 4, curY, col, false);
                    curY += 10;
                }
                curY += 3;
            }
        }

        // Loot Overflow inbox section
        int ovY = y + 106;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.DIVIDER_GOLD, x, ovY, width, 4);
        List<ItemStack> overflow = profile.equipmentExtras().lootOverflow();
        graphics.text(this.font, "溢出战利品暂存栏 (" + overflow.size() + ")", x, ovY + 7, RpgUiAssets.COLOR_GOLD, true);

        if (overflow.isEmpty()) {
            graphics.text(this.font, "暂无溢出物品", x, ovY + 22, RpgUiAssets.COLOR_TEXT_MUTED, false);
        } else {
            int cols = Math.max(1, width / 24);
            int maxItems = Math.min(overflow.size(), cols * 2);
            for (int i = 0; i < maxItems; i++) {
                int sx = x + (i % cols) * 24;
                int sy = ovY + 20 + (i / cols) * 24;
                ItemStack st = overflow.get(i);
                boolean hov = isInside(mouseX, mouseY, sx, sy, SLOT_SIZE, SLOT_SIZE);
                RpgUiAssets.drawRpgSlot(graphics, this.font, sx, sy, SLOT_SIZE, st, null, false, hov);
                this.renderedSlots.add(new SlotBox(sx, sy, SLOT_SIZE, st, null, -1, -1, i));
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();

        // Check right panel tab clicks
        int rightBoxX = this.left + 202;
        int rightBoxW = PANEL_W - 212;
        int tabW = rightBoxW / RIGHT_TAB_NAMES.length;
        for (int i = 0; i < RIGHT_TAB_NAMES.length; i++) {
            int tx = rightBoxX + i * tabW;
            if (isInside(mx, my, tx, this.top + 34, tabW - 2, 18)) {
                this.activeRightTab = i;
                RpgUiAssets.playClickSound();
                return true;
            }
        }

        // Check interactive slot clicks
        for (SlotBox box : this.renderedSlots) {
            if (!isInside(mx, my, box.x(), box.y(), box.size(), box.size())) {
                continue;
            }
            if (box.accSlotIndex() >= 0) {
                this.selectedAccessorySlot = box.accSlotIndex();
                RpgUiAssets.playClickSound();
                // Right-click or double-click immediately unequips
                if ((event.button() == 1 || doubleClick) && !box.stack().isEmpty()) {
                    ClientPacketDistributor.sendToServer(new C2S_EquipAccessoryPacket(
                        C2S_EquipAccessoryPacket.Action.UNEQUIP_TO_INVENTORY, box.accSlotIndex(), -1
                    ));
                }
                return true;
            }
            if (box.invSlotIndex() >= 0) {
                RpgUiAssets.playClickSound();
                ClientPacketDistributor.sendToServer(new C2S_EquipAccessoryPacket(
                    C2S_EquipAccessoryPacket.Action.EQUIP_FROM_INVENTORY, this.selectedAccessorySlot, box.invSlotIndex()
                ));
                return true;
            }
            if (box.overflowIndex() >= 0) {
                RpgUiAssets.playClickSound();
                ClientPacketDistributor.sendToServer(new C2S_EquipAccessoryPacket(
                    C2S_EquipAccessoryPacket.Action.CLAIM_OVERFLOW_ONE, -1, box.overflowIndex()
                ));
                return true;
            }
        }
        return false;
    }

    private static List<ItemStack> collectTenSlots(Player player, PlayerRpgProfile profile) {
        List<ItemStack> items = new ArrayList<>(10);
        if (player != null) {
            items.add(player.getItemBySlot(EquipmentSlot.HEAD));
            items.add(player.getItemBySlot(EquipmentSlot.CHEST));
            items.add(player.getItemBySlot(EquipmentSlot.LEGS));
            items.add(player.getItemBySlot(EquipmentSlot.FEET));
            items.add(player.getItemBySlot(EquipmentSlot.MAINHAND));
            items.add(player.getItemBySlot(EquipmentSlot.OFFHAND));
        }
        items.addAll(profile.equipmentExtras().accessorySlots());
        return items;
    }

    private static int computeTotalGearScore(List<ItemStack> items, RpgDataRegistry registry) {
        int sum = 0;
        for (ItemStack st : items) {
            if (st == null || st.isEmpty()) {
                continue;
            }
            RpgEquipmentData eq = st.get(RpgDataComponents.EQUIPMENT_DATA.get());
            if (eq != null && !eq.templateId().isBlank()) {
                sum += RpgEquipmentGenerator.computeGearScore(eq, registry);
            }
        }
        return sum;
    }

    private static List<Integer> findCompatibleInventoryAccessories(
        Player player,
        int accessorySlot,
        RpgDataRegistry registry
    ) {
        List<Integer> matched = new ArrayList<>();
        if (player == null) {
            return matched;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) {
                continue;
            }
            RpgEquipmentData eq = st.get(RpgDataComponents.EQUIPMENT_DATA.get());
            if (eq == null || eq.templateId().isBlank()) {
                continue;
            }
            var tplOpt = registry.findItemTemplate(eq.templateId());
            if (tplOpt.isPresent() && AccessorySlotService.matchesAccessorySlot(accessorySlot, tplOpt.get().slot())) {
                matched.add(i);
            }
        }
        return matched;
    }

    private static String resolveDisplayClassName(PlayerRpgProfile profile, RpgDataRegistry registry) {
        var cp = profile.classProgress();
        if (!cp.specializationId().isBlank()) {
            return Component.translatableWithFallback("realmbridge.class." + cp.specializationId() + ".name", cp.specializationId()).getString();
        }
        if (!cp.branchId().isBlank()) {
            return Component.translatableWithFallback("realmbridge.class." + cp.branchId() + ".name", cp.branchId()).getString();
        }
        if (!cp.archetypeId().isBlank()) {
            return Component.translatableWithFallback("realmbridge.class." + cp.archetypeId() + ".name", cp.archetypeId()).getString();
        }
        return "未选职业 (按 K 开启进阶)";
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
