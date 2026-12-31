package com.realmbridge.rpg.client.screen.dungeon;

import com.realmbridge.rpg.common.network.m3.C2S_DungeonActionPacket;
import com.realmbridge.rpg.common.network.m3.S2C_DungeonResultPacket;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Post-boss Dungeon Clear / Challenge Summary modal displaying S / A / B / C rating,
 * clear time, deaths, boss staggers, rewards (gold/XP/pity tokens/first-clear/weekly),
 * per-member combat telemetry, and one-click Return to City.
 */
public class DungeonClearScreen extends Screen {
    private static final int PANEL_W = 356;
    private static final int PANEL_H = 228;

    private final S2C_DungeonResultPacket result;
    private int panelX;
    private int panelY;

    public DungeonClearScreen(S2C_DungeonResultPacket result) {
        super(Component.literal(result.cleared() ? "副本通关结算 / Dungeon Cleared" : "挑战失败 / Challenge Failed"));
        this.result = result;
    }

    @Override
    protected void init() {
        super.init();
        this.panelX = (this.width - PANEL_W) / 2;
        this.panelY = (this.height - PANEL_H) / 2;

        int btnY = this.panelY + PANEL_H - 32;
        if (!this.result.cleared()) {
            addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
                this.panelX + 24, btnY, 100, 22,
                Component.literal("检查点重开"),
                b -> {
                    ClientPacketDistributor.sendToServer(
                        C2S_DungeonActionPacket.simple(C2S_DungeonActionPacket.Action.RETRY_CHECKPOINT)
                    );
                    onClose();
                }
            ));
        }

        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            this.panelX + PANEL_W / 2 - 64, btnY, 128, 22,
            Component.literal("一键返回星澜城"),
            b -> {
                ClientPacketDistributor.sendToServer(
                    C2S_DungeonActionPacket.simple(C2S_DungeonActionPacket.Action.LEAVE_DUNGEON)
                );
                onClose();
            }
        ));

        addRenderableWidget(new StarwaveGuiHelper.StarwaveButton(
            this.panelX + PANEL_W - 88, btnY, 68, 22,
            Component.literal("关闭"),
            b -> onClose()
        ));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.extractTransparentBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        StarwaveGuiHelper.drawPanel(graphics, this.panelX, this.panelY, PANEL_W, PANEL_H);

        Component titleText = Component.translatable("realmbridge.dungeon." + this.result.dungeonId() + ".name")
            .append(" · " + ("hard".equalsIgnoreCase(this.result.difficulty()) ? "困难 Hard" : "普通 Normal"))
            .append(this.result.cleared() ? " · 通关!" : " · 失败");
        graphics.centeredText(
            this.font, titleText, this.panelX + PANEL_W / 2, this.panelY + 12,
            this.result.cleared() ? StarwaveGuiHelper.COLOR_GOLD : StarwaveGuiHelper.COLOR_CRIMSON
        );
        StarwaveGuiHelper.drawGoldDivider(graphics, this.panelX + 16, this.panelY + 26, PANEL_W - 32);

        // Left Grade Emblem Badge
        int badgeX = this.panelX + 20;
        int badgeY = this.panelY + 36;
        StarwaveGuiHelper.drawInset(graphics, badgeX, badgeY, 64, 66);
        Identifier gradeFrame = switch (this.result.grade()) {
            case "S" -> StarwaveGuiHelper.FRAME_LEGENDARY;
            case "A" -> StarwaveGuiHelper.FRAME_EPIC;
            case "B" -> StarwaveGuiHelper.FRAME_RARE;
            default -> StarwaveGuiHelper.FRAME_UNCOMMON;
        };
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, gradeFrame, badgeX + 10, badgeY + 8, 44, 44);
        int gradeColor = switch (this.result.grade()) {
            case "S" -> StarwaveGuiHelper.COLOR_GOLD;
            case "A" -> StarwaveGuiHelper.COLOR_EPIC;
            case "B" -> StarwaveGuiHelper.COLOR_CYAN;
            case "C" -> StarwaveGuiHelper.COLOR_TEXT;
            default -> StarwaveGuiHelper.COLOR_CRIMSON;
        };
        graphics.centeredText(this.font, "评级 " + this.result.grade(), badgeX + 32, badgeY + 26, gradeColor);
        graphics.centeredText(this.font, String.format("金币 ×%.2f", this.result.bonusGoldMult()),
            badgeX + 32, badgeY + 54, StarwaveGuiHelper.COLOR_MUTED);

        // Right Metrics & Rewards Inset
        int sumX = this.panelX + 92;
        StarwaveGuiHelper.drawInset(graphics, sumX, badgeY, PANEL_W - 112, 66);
        graphics.text(this.font,
            "耗时: " + StarwaveGuiHelper.formatTicksAsTime(this.result.clearTicks())
                + "   阵亡: " + this.result.totalDeaths()
                + "   破韧: " + this.result.bossStaggers(),
            sumX + 10, badgeY + 10, StarwaveGuiHelper.COLOR_TEXT);
        graphics.text(this.font,
            "获得金币: +" + this.result.goldAwarded() + "   获得经验: +" + this.result.xpAwarded(),
            sumX + 10, badgeY + 26, StarwaveGuiHelper.COLOR_GOLD);

        String tokenName = "token_taixu_token".equals(this.result.pityTokenId()) ? "太虚令" : "灰烬徽记";
        graphics.text(this.font,
            "保底徽记: " + tokenName + " ×" + this.result.pityTokensAwarded()
                + "  |  今日双倍余: " + this.result.dailyDoubleRemaining(),
            sumX + 10, badgeY + 40, StarwaveGuiHelper.COLOR_CYAN);

        StringBuilder badges = new StringBuilder();
        if (this.result.firstClearBonus()) {
            badges.append("[首通奖励] ");
        }
        if (this.result.weeklyBonus()) {
            badges.append("[周常加成] ");
        }
        if (!badges.isEmpty()) {
            graphics.text(this.font, badges.toString(), sumX + 10, badgeY + 53, StarwaveGuiHelper.COLOR_EMERALD);
        }

        // Team Combat Report Table
        int tableX = this.panelX + 20;
        int tableY = this.panelY + 110;
        StarwaveGuiHelper.drawInset(graphics, tableX, tableY, PANEL_W - 40, 80);
        graphics.text(this.font, "队员", tableX + 10, tableY + 6, StarwaveGuiHelper.COLOR_GOLD);
        graphics.text(this.font, "总输出", tableX + 108, tableY + 6, StarwaveGuiHelper.COLOR_GOLD);
        graphics.text(this.font, "承伤", tableX + 168, tableY + 6, StarwaveGuiHelper.COLOR_GOLD);
        graphics.text(this.font, "治疗", tableX + 220, tableY + 6, StarwaveGuiHelper.COLOR_GOLD);
        graphics.text(this.font, "极限闪避", tableX + 268, tableY + 6, StarwaveGuiHelper.COLOR_GOLD);

        int rowY = tableY + 20;
        int count = Math.min(4, this.result.memberReports().size());
        for (int i = 0; i < count; i++) {
            S2C_DungeonResultPacket.MemberReport r = this.result.memberReports().get(i);
            graphics.text(this.font, r.playerName(), tableX + 10, rowY, StarwaveGuiHelper.COLOR_TEXT);
            graphics.text(this.font, String.format("%.0f", r.damageDealt()), tableX + 108, rowY, StarwaveGuiHelper.COLOR_CYAN);
            graphics.text(this.font, String.format("%.0f", r.damageTaken()), tableX + 168, rowY, StarwaveGuiHelper.COLOR_MUTED);
            graphics.text(this.font, String.format("%.0f", r.healingDone()), tableX + 220, rowY, StarwaveGuiHelper.COLOR_EMERALD);
            graphics.text(this.font, String.valueOf(r.perfectDodges()), tableX + 282, rowY, StarwaveGuiHelper.COLOR_GOLD);
            rowY += 14;
        }

        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
