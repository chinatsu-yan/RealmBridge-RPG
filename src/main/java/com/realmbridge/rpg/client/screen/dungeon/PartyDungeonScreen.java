package com.realmbridge.rpg.client.screen.dungeon;

import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.network.m3.C2S_DungeonActionPacket;
import com.realmbridge.rpg.common.network.m3.C2S_PartyActionPacket;
import com.realmbridge.rpg.common.network.m3.ClientM3State;
import com.realmbridge.rpg.common.network.m3.S2C_PartySyncPacket;
import com.realmbridge.rpg.server.mob.PersonalLootManager;
import com.realmbridge.rpg.server.party.PartyModels;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Party & Instanced Dungeon Finder Screen (default key {@code O}, docs/06 §3.3).
 * Styled with {@code @assets-pack} Starwave Darkstone nine-slice sprites.
 * In pure singleplayer (Integrated Server not published to LAN), automatically folds the
 * multiplayer Recruitment tab and highlights one-click Solo Challenge entry.
 */
public class PartyDungeonScreen extends Screen {
    private static final int TAB_DUNGEONS = 0;
    private static final int TAB_PARTY = 1;
    private static final int TAB_RECRUIT = 2;

    private static final int PANEL_W = 368;
    private static final int PANEL_H = 238;

    private int panelX;
    private int panelY;
    private int activeTab = TAB_DUNGEONS;
    private String selectedDungeonId = "ashen_sanctum";
    private String selectedDifficulty = "normal";
    private boolean pureSingleplayer = false;
    private EditBox inviteNameBox;
    private EditBox recruitNoteBox;

    public PartyDungeonScreen() {
        super(Component.translatable("realmbridge.gui.dungeon.title"));
    }

    @Override
    protected void init() {
        super.init();
        this.panelX = (this.width - PANEL_W) / 2;
        this.panelY = (this.height - PANEL_H) / 2;
        this.pureSingleplayer = isPureSingleplayer();
        if (this.pureSingleplayer && this.activeTab == TAB_RECRUIT) {
            this.activeTab = TAB_DUNGEONS;
        }
        ClientPacketDistributor.sendToServer(C2S_PartyActionPacket.simple(C2S_PartyActionPacket.Action.REQUEST_SYNC));
        buildWidgets();
    }

    private boolean isPureSingleplayer() {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.hasSingleplayerServer()) {
            return false;
        }
        var integrated = mc.getSingleplayerServer();
        return integrated != null && !integrated.isPublished();
    }

    private void switchTab(int tab) {
        this.activeTab = tab;
        this.clearWidgets();
        buildWidgets();
    }

    private void buildWidgets() {
        int tabY = this.panelY + 28;
        int tabW = this.pureSingleplayer ? 110 : 96;
        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            this.panelX + 14, tabY, tabW, 20,
            Component.literal("副本挑战 / Dungeons"),
            b -> switchTab(TAB_DUNGEONS), true, this.activeTab == TAB_DUNGEONS
        ));
        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            this.panelX + 18 + tabW, tabY, tabW, 20,
            Component.literal("我的小队 / Party"),
            b -> switchTab(TAB_PARTY), true, this.activeTab == TAB_PARTY
        ));
        if (!this.pureSingleplayer) {
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                this.panelX + 22 + tabW * 2, tabY, tabW, 20,
                Component.literal("招募板 / Recruit"),
                b -> switchTab(TAB_RECRUIT), true, this.activeTab == TAB_RECRUIT
            ));
        }

        // Top-right close button
        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            this.panelX + PANEL_W - 26, this.panelY + 6, 18, 18,
            Component.literal("X"),
            b -> onClose()
        ));

        switch (this.activeTab) {
            case TAB_DUNGEONS -> buildDungeonTabWidgets();
            case TAB_PARTY -> buildPartyTabWidgets();
            case TAB_RECRUIT -> buildRecruitTabWidgets();
            default -> {
            }
        }
    }

    private void buildDungeonTabWidgets() {
        int leftX = this.panelX + 16;
        int listY = this.panelY + 58;

        // Dungeon selector cards (Ashen Sanctum & Taixu Sword Tomb)
        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            leftX, listY, 134, 34,
            Component.translatable("realmbridge.dungeon.ashen_sanctum.name"),
            b -> {
                this.selectedDungeonId = "ashen_sanctum";
                this.clearWidgets();
                buildWidgets();
            }, false, "ashen_sanctum".equals(this.selectedDungeonId)
        ));
        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            leftX, listY + 40, 134, 34,
            Component.translatable("realmbridge.dungeon.taixu_sword_tomb.name"),
            b -> {
                this.selectedDungeonId = "taixu_sword_tomb";
                this.clearWidgets();
                buildWidgets();
            }, false, "taixu_sword_tomb".equals(this.selectedDungeonId)
        ));

        // Difficulty toggle (Normal / Hard)
        int rightX = this.panelX + 162;
        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            rightX, listY, 90, 20,
            Component.literal("普通 Normal"),
            b -> {
                this.selectedDifficulty = "normal";
                this.clearWidgets();
                buildWidgets();
            }, false, "normal".equals(this.selectedDifficulty)
        ));
        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            rightX + 96, listY, 90, 20,
            Component.literal("困难 Hard"),
            b -> {
                this.selectedDifficulty = "hard";
                this.clearWidgets();
                buildWidgets();
            }, false, "hard".equals(this.selectedDifficulty)
        ));

        // Bottom CTA buttons
        S2C_PartySyncPacket sync = ClientM3State.getPartySync();
        int btnY = this.panelY + PANEL_H - 34;
        if (sync.inDungeon()) {
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                rightX, btnY, 90, 22,
                Component.literal("检查点重开"),
                b -> {
                    ClientPacketDistributor.sendToServer(C2S_DungeonActionPacket.simple(C2S_DungeonActionPacket.Action.RETRY_CHECKPOINT));
                    onClose();
                }
            ));
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                rightX + 96, btnY, 90, 22,
                Component.literal("离开副本"),
                b -> {
                    ClientPacketDistributor.sendToServer(C2S_DungeonActionPacket.simple(C2S_DungeonActionPacket.Action.LEAVE_DUNGEON));
                    onClose();
                }
            ));
        } else {
            boolean inParty = sync.party().isPresent() && sync.party().members().size() > 1;
            Component enterLabel = inParty
                ? Component.literal("全队进入副本 / Enter Party")
                : Component.literal("单人直入挑战 / Solo Enter");
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                rightX, btnY, 186, 22,
                enterLabel,
                b -> {
                    ClientPacketDistributor.sendToServer(
                        C2S_DungeonActionPacket.enter(this.selectedDungeonId, this.selectedDifficulty)
                    );
                    onClose();
                }
            ));
        }
    }

    private void buildPartyTabWidgets() {
        S2C_PartySyncPacket sync = ClientM3State.getPartySync();
        PartyModels.PartySnapshot party = sync.party();
        UUID selfUuid = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getUUID() : new UUID(0L, 0L);
        boolean isLeader = party.isPresent() && selfUuid.equals(party.leaderUuid());

        int leftX = this.panelX + 16;
        int topY = this.panelY + 58;

        if (!party.isPresent()) {
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                leftX, topY, 130, 22,
                Component.literal("创建小队 / Create Party"),
                b -> ClientPacketDistributor.sendToServer(C2S_PartyActionPacket.simple(C2S_PartyActionPacket.Action.CREATE))
            ));
        } else {
            // Leave party button
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                this.panelX + PANEL_W - 106, topY, 90, 20,
                Component.literal("离开小队"),
                b -> ClientPacketDistributor.sendToServer(C2S_PartyActionPacket.simple(C2S_PartyActionPacket.Action.LEAVE))
            ));

            if (isLeader) {
                this.inviteNameBox = new EditBox(this.font, leftX, topY, 128, 18, Component.literal("Player Name"));
                this.inviteNameBox.setMaxLength(24);
                this.inviteNameBox.setHint(Component.literal("输入玩家ID邀请..."));
                addRenderableWidget(this.inviteNameBox);

                addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                    leftX + 134, topY - 1, 64, 20,
                    Component.literal("邀请"),
                    b -> {
                        String name = this.inviteNameBox != null ? this.inviteNameBox.getValue().trim() : "";
                        if (!name.isEmpty()) {
                            ClientPacketDistributor.sendToServer(C2S_PartyActionPacket.inviteByName(name));
                            this.inviteNameBox.setValue("");
                        }
                    }
                ));

                // Per-member kick / transfer buttons for non-leader members
                int rowY = this.panelY + 90;
                for (PartyModels.PartyMemberSnapshot m : party.members()) {
                    if (!m.playerUuid().equals(selfUuid)) {
                        String targetId = m.playerUuid().toString();
                        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                            this.panelX + PANEL_W - 122, rowY + 4, 52, 16,
                            Component.literal("移交"),
                            b -> ClientPacketDistributor.sendToServer(
                                C2S_PartyActionPacket.withTargetUuid(C2S_PartyActionPacket.Action.TRANSFER_LEADER, targetId))
                        ));
                        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                            this.panelX + PANEL_W - 66, rowY + 4, 48, 16,
                            Component.literal("踢出"),
                            b -> ClientPacketDistributor.sendToServer(
                                C2S_PartyActionPacket.withTargetUuid(C2S_PartyActionPacket.Action.KICK, targetId))
                        ));
                    }
                    rowY += 28;
                }
            }
        }

        // Pending invites accept / decline buttons at bottom
        int invY = this.panelY + PANEL_H - 34;
        List<PartyModels.PendingInviteSnapshot> invites = sync.pendingInvites();
        if (!invites.isEmpty()) {
            PartyModels.PendingInviteSnapshot first = invites.get(0);
            String pid = first.partyId().toString();
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                this.panelX + PANEL_W - 144, invY, 62, 20,
                Component.literal("接受邀请"),
                b -> ClientPacketDistributor.sendToServer(
                    C2S_PartyActionPacket.withTargetUuid(C2S_PartyActionPacket.Action.ACCEPT_INVITE, pid))
            ));
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                this.panelX + PANEL_W - 78, invY, 62, 20,
                Component.literal("拒绝"),
                b -> ClientPacketDistributor.sendToServer(
                    C2S_PartyActionPacket.withTargetUuid(C2S_PartyActionPacket.Action.DECLINE_INVITE, pid))
            ));
        }
    }

    private void buildRecruitTabWidgets() {
        S2C_PartySyncPacket sync = ClientM3State.getPartySync();
        int leftX = this.panelX + 16;
        int topY = this.panelY + 58;

        this.recruitNoteBox = new EditBox(this.font, leftX, topY, 178, 18, Component.literal("Recruit Note"));
        this.recruitNoteBox.setMaxLength(40);
        this.recruitNoteBox.setHint(Component.literal("招募备注 (如: 来奶/输出)..."));
        addRenderableWidget(this.recruitNoteBox);

        boolean recruiting = sync.party().isPresent() && sync.party().recruiting();
        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            leftX + 184, topY - 1, 86, 20,
            Component.literal(recruiting ? "取消招募" : "发布招募"),
            b -> {
                if (recruiting) {
                    ClientPacketDistributor.sendToServer(C2S_PartyActionPacket.simple(C2S_PartyActionPacket.Action.CANCEL_RECRUIT));
                } else {
                    String note = this.recruitNoteBox != null ? this.recruitNoteBox.getValue().trim() : "";
                    ClientPacketDistributor.sendToServer(
                        C2S_PartyActionPacket.publishRecruit(this.selectedDungeonId, this.selectedDifficulty, note)
                    );
                }
            }
        ));

        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            leftX + 276, topY - 1, 60, 20,
            Component.literal("刷新"),
            b -> ClientPacketDistributor.sendToServer(C2S_PartyActionPacket.simple(C2S_PartyActionPacket.Action.REQUEST_SYNC))
        ));

        // Join buttons for top 4 recruitment entries
        List<PartyModels.RecruitmentEntry> board = sync.recruitmentBoard();
        int rowY = this.panelY + 88;
        int maxRows = Math.min(4, board.size());
        for (int i = 0; i < maxRows; i++) {
            PartyModels.RecruitmentEntry entry = board.get(i);
            String pid = entry.partyId().toString();
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                this.panelX + PANEL_W - 74, rowY + 4, 56, 18,
                Component.literal("加入"),
                b -> ClientPacketDistributor.sendToServer(
                    C2S_PartyActionPacket.withTargetUuid(C2S_PartyActionPacket.Action.JOIN_RECRUIT, pid))
            ));
            rowY += 32;
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.extractTransparentBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // Main Starwave Darkstone nine-slice frame
        StarwaveGuiHelper.drawPanel(graphics, this.panelX, this.panelY, PANEL_W, PANEL_H);
        graphics.centeredText(this.font, this.title, this.panelX + PANEL_W / 2, this.panelY + 11, StarwaveGuiHelper.COLOR_GOLD);
        StarwaveGuiHelper.drawGoldDivider(graphics, this.panelX + 14, this.panelY + 51, PANEL_W - 28);

        switch (this.activeTab) {
            case TAB_DUNGEONS -> drawDungeonTab(graphics);
            case TAB_PARTY -> drawPartyTab(graphics);
            case TAB_RECRUIT -> drawRecruitTab(graphics);
            default -> {
            }
        }

        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    private void drawDungeonTab(GuiGraphicsExtractor graphics) {
        boolean isTaixu = "taixu_sword_tomb".equals(this.selectedDungeonId);
        boolean isHard = "hard".equals(this.selectedDifficulty);
        int reqLv = isTaixu ? (isHard ? 30 : 25) : (isHard ? 22 : 15);
        int revives = isHard ? 3 : 5;
        String bossKey = isTaixu ? "realmbridge.boss.boss_xuanxiao.name" : "realmbridge.boss.boss_alkas.name";
        String tokenLabel = isTaixu ? "太虚令 (Taixu Token)" : "灰烬徽记 (Ashen Crest)";

        int leftX = this.panelX + 16;
        int infoY = this.panelY + 138;
        StarwaveGuiHelper.drawInset(graphics, leftX, infoY, 134, 86);
        int dailyUsed = ClientRpgState.getProfile().basics().dailyDoubleUsed();
        int dailyRem = Math.max(0, PersonalLootManager.MAX_DAILY_DOUBLE_RUNS - dailyUsed);
        graphics.text(this.font, "每日双倍次数", leftX + 8, infoY + 8, StarwaveGuiHelper.COLOR_GOLD);
        graphics.text(this.font, dailyRem + " / " + PersonalLootManager.MAX_DAILY_DOUBLE_RUNS + " 剩余",
            leftX + 8, infoY + 22, dailyRem > 0 ? StarwaveGuiHelper.COLOR_EMERALD : StarwaveGuiHelper.COLOR_MUTED);
        graphics.text(this.font, "人数缩放 (1~4人)", leftX + 8, infoY + 42, StarwaveGuiHelper.COLOR_GOLD);
        graphics.text(this.font, "1P 1.0x | 2P 1.65x", leftX + 8, infoY + 56, StarwaveGuiHelper.COLOR_TEXT);
        graphics.text(this.font, "3P 2.3x | 4P 2.9x", leftX + 8, infoY + 69, StarwaveGuiHelper.COLOR_TEXT);

        // Right detail inset card
        int rightX = this.panelX + 162;
        int cardY = this.panelY + 84;
        StarwaveGuiHelper.drawInset(graphics, rightX, cardY, 188, 114);

        Component dName = Component.translatable("realmbridge.dungeon." + this.selectedDungeonId + ".name");
        graphics.text(this.font, dName, rightX + 10, cardY + 10, StarwaveGuiHelper.COLOR_GOLD);
        graphics.text(this.font, "推荐等级: Lv." + reqLv + "  |  复活次数: " + revives,
            rightX + 10, cardY + 26, StarwaveGuiHelper.COLOR_TEXT);
        graphics.text(this.font, Component.literal("关底 Boss: ").append(Component.translatable(bossKey)),
            rightX + 10, cardY + 42, StarwaveGuiHelper.COLOR_CYAN);
        graphics.text(this.font, "必掉保底: " + tokenLabel,
            rightX + 10, cardY + 58, StarwaveGuiHelper.COLOR_EPIC);
        graphics.text(this.font, "单人可完整通关 · 个人独立掉落",
            rightX + 10, cardY + 76, StarwaveGuiHelper.COLOR_EMERALD);

        S2C_PartySyncPacket sync = ClientM3State.getPartySync();
        if (sync.inDungeon()) {
            graphics.text(this.font,
                "当前副本中 · 剩余复活: " + sync.remainingRevives() + " · " + StarwaveGuiHelper.formatTicksAsTime(sync.dungeonElapsedTicks()),
                rightX + 10, cardY + 94, StarwaveGuiHelper.COLOR_CRIMSON);
        } else if (this.pureSingleplayer) {
            graphics.text(this.font, "单机独行模式 · 跳过倒地快速复活",
                rightX + 10, cardY + 94, StarwaveGuiHelper.COLOR_MUTED);
        }
    }

    private void drawPartyTab(GuiGraphicsExtractor graphics) {
        S2C_PartySyncPacket sync = ClientM3State.getPartySync();
        PartyModels.PartySnapshot party = sync.party();

        int boxX = this.panelX + 16;
        int boxY = this.panelY + 84;
        StarwaveGuiHelper.drawInset(graphics, boxX, boxY, PANEL_W - 32, 114);

        if (!party.isPresent()) {
            graphics.centeredText(this.font, "当前未加入任何小队 (最多 4 人，支持单人直入副本)",
                this.panelX + PANEL_W / 2, boxY + 48, StarwaveGuiHelper.COLOR_MUTED);
        } else {
            int rowY = boxY + 6;
            for (PartyModels.PartyMemberSnapshot m : party.members()) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, StarwaveGuiHelper.SLOT_BG, boxX + 8, rowY, 22, 22);
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, StarwaveGuiHelper.classIcon(m.branchId()), boxX + 11, rowY + 3, 16, 16);

                String prefix = (m.leader() ? "[队长] " : "") + "[" + m.role() + "] ";
                graphics.text(this.font, prefix + m.playerName() + " Lv." + m.level(),
                    boxX + 36, rowY + 2, m.leader() ? StarwaveGuiHelper.COLOR_GOLD : StarwaveGuiHelper.COLOR_TEXT);
                StarwaveGuiHelper.drawHpBar(graphics, boxX + 36, rowY + 13, 140, 8, m.hp(), m.maxHp(), m.shield());

                if (m.downed()) {
                    int remSec = Math.max(1, m.downedRemainingTicks() / 20);
                    graphics.text(this.font, "倒地 " + remSec + "s", boxX + 182, rowY + 12, StarwaveGuiHelper.COLOR_CRIMSON);
                }
                rowY += 28;
            }
        }

        List<PartyModels.PendingInviteSnapshot> invites = sync.pendingInvites();
        if (!invites.isEmpty()) {
            PartyModels.PendingInviteSnapshot first = invites.get(0);
            graphics.text(this.font, "收到来自 " + first.inviterName() + " 的组队邀请!",
                this.panelX + 18, this.panelY + PANEL_H - 28, StarwaveGuiHelper.COLOR_GOLD);
        }
    }

    private void drawRecruitTab(GuiGraphicsExtractor graphics) {
        int boxX = this.panelX + 16;
        int boxY = this.panelY + 84;
        StarwaveGuiHelper.drawInset(graphics, boxX, boxY, PANEL_W - 32, 138);

        List<PartyModels.RecruitmentEntry> board = ClientM3State.getRecruitmentBoard();
        if (board.isEmpty()) {
            graphics.centeredText(this.font, "暂无公开招募队伍 — 点击上方「发布招募」召集队友！",
                this.panelX + PANEL_W / 2, boxY + 58, StarwaveGuiHelper.COLOR_MUTED);
            return;
        }
        int rowY = boxY + 6;
        int maxRows = Math.min(4, board.size());
        for (int i = 0; i < maxRows; i++) {
            PartyModels.RecruitmentEntry e = board.get(i);
            Component dName = Component.translatable("realmbridge.dungeon." + e.targetDungeonId() + ".name");
            String diffTag = "hard".equalsIgnoreCase(e.targetDifficulty()) ? "[困难]" : "[普通]";
            graphics.text(this.font,
                Component.literal(e.leaderName() + " · ").append(dName).append(" " + diffTag + " (" + e.memberCount() + "/" + e.maxMembers() + ")"),
                boxX + 10, rowY + 3, StarwaveGuiHelper.COLOR_GOLD);
            String rolesStr = String.join("/", e.rolesPresent());
            graphics.text(this.font, "职责: " + rolesStr + (e.note().isBlank() ? "" : " | " + e.note()),
                boxX + 10, rowY + 15, StarwaveGuiHelper.COLOR_MUTED);
            rowY += 32;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
