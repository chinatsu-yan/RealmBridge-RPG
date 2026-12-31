package com.realmbridge.rpg.client.screen.quest;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.network.m4.C2S_QuestActionPacket;
import com.realmbridge.rpg.common.network.m4.C2S_WaystoneTeleportPacket;
import com.realmbridge.rpg.common.network.m4.ClientM4State;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestObjectiveView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.RewardItemView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.WaystoneView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Quest Journal & Waystone Fast-Travel Screen (Default hotkey: {@code J}, MC 26.1.2).
 * 3 Quest Tabs (Main Story / Side Quests / Daily Bounties) + Waystone Fast-Travel Tab,
 * styled with {@code @assets-pack} Starwave Dark Stone nine-slice sprites.
 */
public class QuestLogScreen extends Screen {
    public enum Tab {
        MAIN("主线任务", "main"),
        SIDE("区域支线", "side"),
        DAILY("每日悬赏", "daily_bounty"),
        WAYSTONES("传送碑网络", "waystones");

        final String label;
        final String questTypeKey;

        Tab(String label, String questTypeKey) {
            this.label = label;
            this.questTypeKey = questTypeKey;
        }
    }

    private static final Identifier SPRITE_PANEL_MAIN = sprite("widget/panel_main");
    private static final Identifier SPRITE_PANEL_INSET = sprite("widget/panel_inset");
    private static final Identifier SPRITE_BTN_NORMAL = sprite("widget/button_normal");
    private static final Identifier SPRITE_BTN_HOVER = sprite("widget/button_hover");
    private static final Identifier SPRITE_BTN_DISABLED = sprite("widget/button_disabled");
    private static final Identifier SPRITE_TAB_ACTIVE = sprite("widget/tab_active");
    private static final Identifier SPRITE_TAB_INACTIVE = sprite("widget/tab_inactive");
    private static final Identifier SPRITE_DIVIDER_GOLD = sprite("widget/divider_gold");
    private static final Identifier SPRITE_BAR_FRAME = sprite("hud/bar_frame");
    private static final Identifier SPRITE_BAR_FILL_GOLD = sprite("hud/bar_res_holy_power");
    private static final Identifier SPRITE_BAR_FILL_JADE = sprite("hud/bar_res_qi");

    private static final int PANEL_W = 436;
    private static final int PANEL_H = 268;
    private static final int LIST_W = 166;
    private static final int QUEST_ROW_H = 26;
    private static final int WAYSTONE_ROW_H = 30;

    private Tab activeTab;
    private String selectedQuestId = "";
    private int listScroll = 0;
    private int left;
    private int top;

    public QuestLogScreen() {
        this(Tab.MAIN);
    }

    public QuestLogScreen(Tab initialTab) {
        super(Component.literal("冒险日志 · 任务与传送碑"));
        this.activeTab = initialTab == null ? Tab.MAIN : initialTab;
    }

    @Override
    protected void init() {
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        ensureSelectionValid();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        ensureSelectionValid();

        // Main Starwave panel
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_MAIN, this.left, this.top, PANEL_W, PANEL_H);

        // Header
        graphics.text(this.font, "✦ 交汇边界 · 冒险日志", this.left + 14, this.top + 11, 0xFFF4D584);
        String regionKey = ClientM4State.getCurrentRegionNameKey();
        if (!regionKey.isBlank()) {
            String regText = "当前区域: " + Component.translatableWithFallback(regionKey, ClientM4State.getCurrentRegionId()).getString();
            int rw = this.font.width(regText);
            graphics.text(this.font, regText, this.left + PANEL_W - rw - 34, this.top + 11, 0xFF7DE2D1);
        }

        // Close button
        int closeX = this.left + PANEL_W - 26;
        int closeY = this.top + 8;
        boolean closeHover = inRect(mouseX, mouseY, closeX, closeY, 18, 18);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, closeHover ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL, closeX, closeY, 18, 18);
        graphics.centeredText(this.font, "×", closeX + 9, closeY + 5, 0xFFE8DCC4);

        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_DIVIDER_GOLD, this.left + 10, this.top + 28, PANEL_W - 20, 4);

        // Tabs row
        drawTabs(graphics);

        if (this.activeTab == Tab.WAYSTONES) {
            renderWaystonesTab(graphics, mouseX, mouseY);
        } else {
            renderQuestsTab(graphics, mouseX, mouseY);
        }

        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    private void drawTabs(GuiGraphicsExtractor graphics) {
        int ty = this.top + 35;
        int tabW = 98;
        int tx = this.left + 12;
        for (Tab tab : Tab.values()) {
            boolean active = tab == this.activeTab;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, active ? SPRITE_TAB_ACTIVE : SPRITE_TAB_INACTIVE,
                tx, ty, tabW, 20);
            graphics.centeredText(this.font, tab.label, tx + tabW / 2, ty + 6,
                active ? 0xFFFFE599 : 0xFFAAB4C8);
            tx += tabW + 4;
        }
    }

    private void renderQuestsTab(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int bodyY = this.top + 59;
        int bodyH = PANEL_H - 70;
        int listX = this.left + 12;
        int detailX = listX + LIST_W + 6;
        int detailW = PANEL_W - 24 - LIST_W - 6;

        // Left Quest List Pane
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_INSET, listX, bodyY, LIST_W, bodyH);
        List<QuestView> quests = getQuestsForActiveTab();
        int visibleRows = Math.max(1, (bodyH - 8) / QUEST_ROW_H);
        int maxScroll = Math.max(0, quests.size() - visibleRows);
        this.listScroll = Mth.clamp(this.listScroll, 0, maxScroll);

        if (quests.isEmpty()) {
            graphics.text(this.font, "暂无任务记录", listX + 12, bodyY + 14, 0xFF8B95A8);
        } else {
            for (int row = 0; row < visibleRows; row++) {
                int idx = this.listScroll + row;
                if (idx >= quests.size()) {
                    break;
                }
                QuestView q = quests.get(idx);
                int rx = listX + 4;
                int ry = bodyY + 4 + row * QUEST_ROW_H;
                int rw = LIST_W - 8;
                int rh = QUEST_ROW_H - 2;

                boolean selected = q.questId().equals(this.selectedQuestId);
                boolean hovered = inRect(mouseX, mouseY, rx, ry, rw, rh);
                Identifier sp = selected ? SPRITE_TAB_ACTIVE : (hovered ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL);
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sp, rx, ry, rw, rh);

                String pinPrefix = q.pinned() ? "★ " : "";
                String name = pinPrefix + Component.translatableWithFallback(q.nameKey(), q.questId()).getString();
                graphics.text(this.font, this.font.plainSubstrByWidth(name, rw - 10), rx + 5, ry + 4, statusColor(q.status()));

                String sub = statusBadge(q.status()) + "  Lv." + q.requiredLevel()
                    + (q.chapter() > 0 ? (" · 第" + q.chapter() + "章") : "");
                graphics.text(this.font, sub, rx + 5, ry + 14, 0xFF9AA4B8);
            }
        }

        // Right Quest Detail Pane
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_INSET, detailX, bodyY, detailW, bodyH);
        QuestView selected = findSelectedQuest(quests);
        if (selected == null) {
            graphics.text(this.font, "选择左侧任务查看详情与寻路坐标。", detailX + 12, bodyY + 14, 0xFF8B95A8);
            return;
        }

        int dx = detailX + 10;
        int dy = bodyY + 9;
        int dw = detailW - 20;

        // Title & Meta
        String title = Component.translatableWithFallback(selected.nameKey(), selected.questId()).getString();
        graphics.text(this.font, this.font.plainSubstrByWidth(title, dw), dx, dy, 0xFFFFD54F);
        dy += 12;

        String regionLabel = selected.regionNameKey().isBlank()
            ? selected.regionId()
            : Component.translatableWithFallback(selected.regionNameKey(), selected.regionId()).getString();
        String turnInLabel = selected.turnInNpcNameKey().isBlank()
            ? selected.turnInNpcId()
            : Component.translatableWithFallback(selected.turnInNpcNameKey(), selected.turnInNpcId()).getString();
        String metaLine = "区域: " + regionLabel + " | 交付: " + turnInLabel;
        if (this.font.width(metaLine) <= dw) {
            graphics.text(this.font, metaLine, dx, dy, 0xFF7DE2D1);
            dy += 12;
        } else {
            graphics.text(this.font, this.font.plainSubstrByWidth("区域: " + regionLabel, dw), dx, dy, 0xFF7DE2D1);
            dy += 10;
            graphics.text(this.font, this.font.plainSubstrByWidth("交付: " + turnInLabel, dw), dx, dy, 0xFF7DE2D1);
            dy += 11;
        }

        // Description word-wrapped (max 3 lines)
        String desc = Component.translatableWithFallback(selected.descKey(), selected.summaryKey()).getString();
        List<FormattedCharSequence> descLines = this.font.split(Component.literal(desc), dw);
        for (int i = 0; i < Math.min(3, descLines.size()); i++) {
            graphics.text(this.font, descLines.get(i), dx, dy, 0xFFD2DAE8);
            dy += 10;
        }
        dy += 4;

        // Objectives with progress bars & waypoint coordinates / distance
        graphics.text(this.font, "任务目标与寻路：", dx, dy, 0xFFF4D584);
        dy += 11;

        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < Math.min(3, selected.objectives().size()); i++) {
            QuestObjectiveView obj = selected.objectives().get(i);
            String objLabel = Component.translatableWithFallback(obj.descKey(), obj.targetId()).getString();
            String countStr = obj.currentCount() + "/" + obj.requiredCount();
            int maxTitleW = dw - this.font.width(countStr) - 8;
            graphics.text(this.font, this.font.plainSubstrByWidth(objLabel, maxTitleW), dx, dy,
                obj.isCompleted() ? 0xFF7BE88C : 0xFFECEFF4);
            graphics.text(this.font, countStr, dx + dw - this.font.width(countStr), dy,
                obj.isCompleted() ? 0xFF7BE88C : 0xFFFFD54F);
            dy += 10;

            // Progress bar
            int barW = dw;
            int barH = 6;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_BAR_FRAME, dx, dy, barW, barH);
            float ratio = Mth.clamp((float) obj.currentCount() / Math.max(1, obj.requiredCount()), 0.0F, 1.0F);
            int fillW = Math.round((barW - 2) * ratio);
            if (fillW > 0) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED,
                    obj.isCompleted() ? SPRITE_BAR_FILL_JADE : SPRITE_BAR_FILL_GOLD,
                    dx + 1, dy + 1, fillW, barH - 2);
            }
            dy += 8;

            // Waypoint guidance coordinates + live distance from player
            if (obj.hasWaypoint()) {
                String distText = "";
                if (mc.player != null) {
                    int dist = (int) Math.round(Math.hypot(
                        obj.waypointX() + 0.5 - mc.player.getX(),
                        obj.waypointZ() + 0.5 - mc.player.getZ()
                    ));
                    distText = " · 距你 " + dist + "m";
                }
                String wpStr = String.format("  ↳ 导航坐标: [%d, %d, %d]%s",
                    obj.waypointX(), obj.waypointY(), obj.waypointZ(), distText);
                graphics.text(this.font, wpStr, dx, dy, 0xFF8ECAE6);
                dy += 10;
            }
        }

        // Rewards Summary
        int rewY = bodyY + bodyH - 48;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_DIVIDER_GOLD, dx, rewY - 4, dw, 3);
        StringBuilder rewLine = new StringBuilder();
        rewLine.append("奖励: +").append(selected.xpReward()).append(" XP, +").append(selected.goldReward()).append(" 金币");
        if (selected.unlockFlaskCharge()) {
            rewLine.append(" ★药瓶+1");
        }
        graphics.text(this.font, this.font.plainSubstrByWidth(rewLine.toString(), dw), dx, rewY + 2, 0xFF8BE28B);

        if (!selected.rewardItems().isEmpty()) {
            StringBuilder itemsStr = new StringBuilder("物品: ");
            for (int i = 0; i < selected.rewardItems().size(); i++) {
                RewardItemView item = selected.rewardItems().get(i);
                if (i > 0) {
                    itemsStr.append(", ");
                }
                itemsStr.append(Component.translatableWithFallback(item.nameKey(), item.itemId()).getString())
                    .append("x").append(item.count());
            }
            graphics.text(this.font, this.font.plainSubstrByWidth(itemsStr.toString(), dw), dx, rewY + 13, 0xFFD0C4FF);
        }

        // Bottom Action Buttons: Pin/Unpin (active quests), Abandon (side/daily), Refresh Daily (SP)
        int btnY = bodyY + bodyH - 23;
        boolean isActive = "active".equals(selected.status()) || "ready".equals(selected.status());
        int pinX = dx;
        int pinW = 86;
        boolean pinHover = isActive && inRect(mouseX, mouseY, pinX, btnY, pinW, 18);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED,
            !isActive ? SPRITE_BTN_DISABLED : (pinHover ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL),
            pinX, btnY, pinW, 18);
        graphics.centeredText(this.font, selected.pinned() ? "取消追踪" : "置顶追踪", pinX + pinW / 2, btnY + 5,
            isActive ? 0xFFFFE599 : 0xFF7B8294);

        if (selected.abandonable()) {
            int abX = pinX + pinW + 6;
            int abW = 68;
            boolean abHover = inRect(mouseX, mouseY, abX, btnY, abW, 18);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, abHover ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL,
                abX, btnY, abW, 18);
            graphics.centeredText(this.font, "放弃任务", abX + abW / 2, btnY + 5, 0xFFFF8A8A);
        }

        if (this.activeTab == Tab.DAILY && ClientM4State.isSingleplayerWorld()) {
            int refW = 84;
            int refX = dx + dw - refW;
            boolean refHover = inRect(mouseX, mouseY, refX, btnY, refW, 18);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, refHover ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL,
                refX, btnY, refW, 18);
            graphics.centeredText(this.font, "单机刷新悬赏", refX + refW / 2, btnY + 5, 0xFF7DE2D1);
        }
    }

    private void renderWaystonesTab(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int bodyX = this.left + 12;
        int bodyY = this.top + 59;
        int bodyW = PANEL_W - 24;
        int bodyH = PANEL_H - 70;

        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_INSET, bodyX, bodyY, bodyW, bodyH);

        // Quick city recall button in top right of panel
        int recallW = 106;
        int recallX = bodyX + bodyW - recallW - 8;
        int recallY = bodyY + 6;
        boolean recallHover = inRect(mouseX, mouseY, recallX, recallY, recallW, 18);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, recallHover ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL,
            recallX, recallY, recallW, 18);
        graphics.centeredText(this.font, "免费返回星澜主城", recallX + recallW / 2, recallY + 5, 0xFFFFE599);

        graphics.text(this.font, "已解锁的区域传送碑支持免费跨区域瞬移：", bodyX + 10, bodyY + 11, 0xFFB8C4D4);

        List<WaystoneView> waystones = ClientM4State.getWaystones();
        int rowStartY = bodyY + 30;
        int visibleRows = Math.max(1, (bodyH - 36) / WAYSTONE_ROW_H);
        int maxScroll = Math.max(0, waystones.size() - visibleRows);
        this.listScroll = Mth.clamp(this.listScroll, 0, maxScroll);

        for (int row = 0; row < visibleRows; row++) {
            int idx = this.listScroll + row;
            if (idx >= waystones.size()) {
                break;
            }
            WaystoneView ws = waystones.get(idx);
            int rx = bodyX + 8;
            int ry = rowStartY + row * WAYSTONE_ROW_H;
            int rw = bodyW - 16;
            int rh = WAYSTONE_ROW_H - 3;

            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_BTN_NORMAL, rx, ry, rw, rh);
            String wsName = Component.translatableWithFallback(ws.nameKey(), ws.waystoneId()).getString();
            String regName = Component.translatableWithFallback(ws.regionNameKey(), ws.regionId()).getString();

            graphics.text(this.font, (ws.unlocked() ? "✦ " : "🔒 ") + wsName, rx + 8, ry + 5,
                ws.unlocked() ? 0xFFFFE599 : 0xFF7B8294);
            graphics.text(this.font, String.format("%s  [%d, %d, %d]", regName, ws.x(), ws.y(), ws.z()),
                rx + 8, ry + 15, 0xFF9AA4B8);

            int bx = rx + rw - 68;
            int by = ry + 4;
            boolean hovered = ws.unlocked() && inRect(mouseX, mouseY, bx, by, 60, 19);
            Identifier bSp = !ws.unlocked() ? SPRITE_BTN_DISABLED : (hovered ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, bSp, bx, by, 60, 19);
            graphics.centeredText(this.font, ws.unlocked() ? "传送" : "未激活", bx + 30, by + 6,
                ws.unlocked() ? 0xFF7DE2D1 : 0xFF7B8294);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        // Close button
        if (inRect(mx, my, this.left + PANEL_W - 26, this.top + 8, 18, 18)) {
            this.onClose();
            return true;
        }

        // Tabs row
        int ty = this.top + 35;
        int tx = this.left + 12;
        for (Tab tab : Tab.values()) {
            if (inRect(mx, my, tx, ty, 98, 20)) {
                this.activeTab = tab;
                this.listScroll = 0;
                ensureSelectionValid();
                return true;
            }
            tx += 102;
        }

        if (this.activeTab == Tab.WAYSTONES) {
            return handleWaystoneClick(mx, my);
        }
        return handleQuestTabClick(mx, my);
    }

    private boolean handleQuestTabClick(double mx, double my) {
        int bodyY = this.top + 59;
        int bodyH = PANEL_H - 70;
        int listX = this.left + 12;
        int detailX = listX + LIST_W + 6;
        int detailW = PANEL_W - 24 - LIST_W - 6;

        List<QuestView> quests = getQuestsForActiveTab();
        int visibleRows = Math.max(1, (bodyH - 8) / QUEST_ROW_H);

        for (int row = 0; row < visibleRows; row++) {
            int idx = this.listScroll + row;
            if (idx >= quests.size()) {
                break;
            }
            int rx = listX + 4;
            int ry = bodyY + 4 + row * QUEST_ROW_H;
            if (inRect(mx, my, rx, ry, LIST_W - 8, QUEST_ROW_H - 2)) {
                this.selectedQuestId = quests.get(idx).questId();
                return true;
            }
        }

        QuestView selected = findSelectedQuest(quests);
        int dx = detailX + 10;
        int dw = detailW - 20;
        int btnY = bodyY + bodyH - 23;

        if (selected != null) {
            boolean isActive = "active".equals(selected.status()) || "ready".equals(selected.status());
            if (isActive && inRect(mx, my, dx, btnY, 86, 18)) {
                ClientPacketDistributor.sendToServer(new C2S_QuestActionPacket(
                    C2S_QuestActionPacket.Action.TOGGLE_PIN, selected.questId()
                ));
                return true;
            }
            if (selected.abandonable() && inRect(mx, my, dx + 92, btnY, 68, 18)) {
                ClientPacketDistributor.sendToServer(new C2S_QuestActionPacket(
                    C2S_QuestActionPacket.Action.ABANDON, selected.questId()
                ));
                return true;
            }
        }

        if (this.activeTab == Tab.DAILY && ClientM4State.isSingleplayerWorld()) {
            int refX = dx + dw - 84;
            if (inRect(mx, my, refX, btnY, 84, 18)) {
                ClientPacketDistributor.sendToServer(new C2S_QuestActionPacket(
                    C2S_QuestActionPacket.Action.REFRESH_BOUNTIES, ""
                ));
                return true;
            }
        }
        return false;
    }

    private boolean handleWaystoneClick(double mx, double my) {
        int bodyX = this.left + 12;
        int bodyY = this.top + 59;
        int bodyW = PANEL_W - 24;
        int bodyH = PANEL_H - 70;

        int recallX = bodyX + bodyW - 114;
        if (inRect(mx, my, recallX, bodyY + 6, 106, 18)) {
            ClientPacketDistributor.sendToServer(new C2S_WaystoneTeleportPacket("", true));
            this.onClose();
            return true;
        }

        List<WaystoneView> waystones = ClientM4State.getWaystones();
        int rowStartY = bodyY + 30;
        int visibleRows = Math.max(1, (bodyH - 36) / WAYSTONE_ROW_H);

        for (int row = 0; row < visibleRows; row++) {
            int idx = this.listScroll + row;
            if (idx >= waystones.size()) {
                break;
            }
            WaystoneView ws = waystones.get(idx);
            if (!ws.unlocked()) {
                continue;
            }
            int rx = bodyX + 8;
            int ry = rowStartY + row * WAYSTONE_ROW_H;
            int rw = bodyW - 16;
            if (inRect(mx, my, rx + rw - 68, ry + 4, 60, 19)) {
                ClientPacketDistributor.sendToServer(new C2S_WaystoneTeleportPacket(ws.waystoneId(), false));
                this.onClose();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int dir = scrollY > 0 ? -1 : 1;
        this.listScroll = Math.max(0, this.listScroll + dir);
        return true;
    }

    private List<QuestView> getQuestsForActiveTab() {
        List<QuestView> out = new ArrayList<>();
        for (QuestView q : ClientM4State.getQuests()) {
            if (this.activeTab.questTypeKey.equalsIgnoreCase(q.questType())) {
                out.add(q);
            }
        }
        return out;
    }

    private void ensureSelectionValid() {
        if (this.activeTab == Tab.WAYSTONES) {
            return;
        }
        List<QuestView> list = getQuestsForActiveTab();
        if (list.isEmpty()) {
            this.selectedQuestId = "";
            return;
        }
        for (QuestView q : list) {
            if (q.questId().equals(this.selectedQuestId)) {
                return;
            }
        }
        // Prefer first ready/active quest, otherwise first entry
        for (QuestView q : list) {
            if ("ready".equals(q.status()) || "active".equals(q.status())) {
                this.selectedQuestId = q.questId();
                return;
            }
        }
        this.selectedQuestId = list.get(0).questId();
    }

    private QuestView findSelectedQuest(List<QuestView> list) {
        for (QuestView q : list) {
            if (q.questId().equals(this.selectedQuestId)) {
                return q;
            }
        }
        return list.isEmpty() ? null : list.get(0);
    }

    private static String statusBadge(String status) {
        return switch (status) {
            case "ready" -> "[可交付]";
            case "active" -> "[进行中]";
            case "available" -> "[可接取]";
            case "completed" -> "[已完成]";
            default -> "[未解锁]";
        };
    }

    private static int statusColor(String status) {
        return switch (status) {
            case "ready" -> 0xFFFFD54F;
            case "active" -> 0xFF7DE2D1;
            case "available" -> 0xFF56C6FF;
            case "completed" -> 0xFF7BE88C;
            default -> 0xFF8B95A8;
        };
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static Identifier sprite(String path) {
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, path);
    }
}
