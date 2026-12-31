package com.realmbridge.rpg.client.screen.npc;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.network.m4.C2S_NpcDialogueChoicePacket;
import com.realmbridge.rpg.common.network.m4.C2S_ShopBuyPacket;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.DialogueOptionView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestPreviewView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.RewardItemView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.ShopOfferView;
import com.realmbridge.rpg.common.network.m4.S2C_OpenNpcDialoguePacket;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Starwave Dark Stone NPC Dialogue, Quest Preview, Gold Shop & Pity-Token Exchange Screen (MC 26.1.2).
 * Uses {@code @assets-pack} nine-slice GUI sprites and supports typewriter dialogue streaming.
 */
public class NpcDialogueShopScreen extends Screen {
    private static final Identifier SPRITE_PANEL_MAIN = sprite("widget/panel_main");
    private static final Identifier SPRITE_PANEL_INSET = sprite("widget/panel_inset");
    private static final Identifier SPRITE_BTN_NORMAL = sprite("widget/button_normal");
    private static final Identifier SPRITE_BTN_HOVER = sprite("widget/button_hover");
    private static final Identifier SPRITE_BTN_DISABLED = sprite("widget/button_disabled");
    private static final Identifier SPRITE_TAB_ACTIVE = sprite("widget/tab_active");
    private static final Identifier SPRITE_TAB_INACTIVE = sprite("widget/tab_inactive");
    private static final Identifier SPRITE_DIVIDER_GOLD = sprite("widget/divider_gold");
    private static final Identifier SPRITE_SLOT_BG = sprite("widget/slot_bg");

    private static final int PANEL_W = 420;
    private static final int PANEL_H = 264;
    private static final int OPTION_ROW_H = 24;
    private static final int SHOP_ROW_H = 34;

    private enum ModeTab { DIALOGUE, SHOP }
    private enum ShopFilter { ALL, GOLD, PITY_TOKENS }

    private S2C_OpenNpcDialoguePacket data;
    private ModeTab activeTab;
    private ShopFilter shopFilter = ShopFilter.ALL;

    private int left;
    private int top;
    private int optionScroll = 0;
    private int shopScroll = 0;
    private int hoveredOptionIdx = -1;

    // Typewriter state driven by client tick()
    private String fullDialogueString = "";
    private int revealedChars = 0;

    public NpcDialogueShopScreen(S2C_OpenNpcDialoguePacket packet) {
        super(Component.translatableWithFallback(packet.npcNameKey(), packet.npcId()));
        this.data = packet;
        this.activeTab = packet.openShopTab() && !packet.shopOffers().isEmpty() ? ModeTab.SHOP : ModeTab.DIALOGUE;
        resetTypewriter();
    }

    public String getNpcId() {
        return this.data.npcId();
    }

    public void applyPacketUpdate(S2C_OpenNpcDialoguePacket nextPacket) {
        boolean nodeChanged = !this.data.nodeId().equals(nextPacket.nodeId())
            || !this.data.textKey().equals(nextPacket.textKey());
        this.data = nextPacket;
        if (nextPacket.openShopTab() && !nextPacket.shopOffers().isEmpty()) {
            this.activeTab = ModeTab.SHOP;
        }
        this.optionScroll = 0;
        if (nodeChanged) {
            resetTypewriter();
        }
    }

    private void resetTypewriter() {
        String resolved = Component.translatableWithFallback(
            this.data.textKey(),
            this.data.fallbackText().isBlank() ? this.data.textKey() : this.data.fallbackText()
        ).getString();
        this.fullDialogueString = resolved;
        this.revealedChars = 0;
    }

    @Override
    protected void init() {
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.revealedChars < this.fullDialogueString.length()) {
            this.revealedChars = Math.min(this.fullDialogueString.length(), this.revealedChars + 3);
        }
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
        // 1. Main Starwave Dark Stone panel + gold trim header
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_MAIN, this.left, this.top, PANEL_W, PANEL_H);

        // Top Header: NPC Name, Title, Currency Balances, Close [X]
        int factionCol = factionColor(this.data.system());
        Component npcName = Component.translatableWithFallback(this.data.npcNameKey(), this.data.npcId());
        Component npcTitle = Component.translatableWithFallback(this.data.npcTitleKey(), this.data.role());
        graphics.text(this.font, npcName, this.left + 14, this.top + 11, factionCol);
        graphics.text(this.font, npcTitle, this.left + 14, this.top + 23, 0xFFAAB4C8);

        drawCurrencyStrip(graphics);
        drawCloseButton(graphics, mouseX, mouseY);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_DIVIDER_GOLD, this.left + 10, this.top + 36, PANEL_W - 20, 4);

        // 2. Mode Tabs (Dialogue vs Shop / Pity Exchange)
        drawModeTabs(graphics, mouseX, mouseY);

        // 3. Body Content
        if (this.activeTab == ModeTab.SHOP && !this.data.shopOffers().isEmpty()) {
            renderShopTab(graphics, mouseX, mouseY);
        } else {
            renderDialogueTab(graphics, mouseX, mouseY);
        }

        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    private void drawCurrencyStrip(GuiGraphicsExtractor graphics) {
        PlayerRpgProfile.Basics b = ClientRpgState.getProfile().basics();
        String cur = String.format("金币:%d  灰烬徽记:%d  太虚令:%d", b.gold(), b.ashenCrests(), b.taixuTokens());
        int w = this.font.width(cur);
        graphics.text(this.font, cur, this.left + PANEL_W - w - 34, this.top + 14, 0xFFF4D584);
    }

    private void drawCloseButton(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int bx = this.left + PANEL_W - 26;
        int by = this.top + 9;
        boolean hovered = inRect(mouseX, mouseY, bx, by, 18, 18);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, hovered ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL, bx, by, 18, 18);
        graphics.centeredText(this.font, "×", bx + 9, by + 5, 0xFFE8DCC4);
    }

    private void drawModeTabs(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int ty = this.top + 42;
        int tabW = 110;
        int tabH = 20;

        boolean dlgActive = this.activeTab == ModeTab.DIALOGUE;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, dlgActive ? SPRITE_TAB_ACTIVE : SPRITE_TAB_INACTIVE,
            this.left + 12, ty, tabW, tabH);
        graphics.centeredText(this.font, "对话与任务", this.left + 12 + tabW / 2, ty + 6,
            dlgActive ? 0xFFFFE599 : 0xFFB0B8C8);

        if (!this.data.shopOffers().isEmpty()) {
            boolean shopActive = this.activeTab == ModeTab.SHOP;
            boolean hasPity = this.data.shopOffers().stream().anyMatch(ShopOfferView::isPityTokenOffer);
            String label = hasPity ? "商店 / 保底兑换" : "补给商店";
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, shopActive ? SPRITE_TAB_ACTIVE : SPRITE_TAB_INACTIVE,
                this.left + 126, ty, 126, tabH);
            graphics.centeredText(this.font, label, this.left + 126 + 63, ty + 6,
                shopActive ? 0xFFFFE599 : 0xFFB0B8C8);
        }
    }

    private void renderDialogueTab(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int bodyX = this.left + 12;
        int bodyY = this.top + 66;
        int bodyW = PANEL_W - 24;

        // Typewriter Dialogue Box
        int textBoxH = 66;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_INSET, bodyX, bodyY, bodyW, textBoxH);
        String visibleText = this.fullDialogueString.substring(0, Math.min(this.revealedChars, this.fullDialogueString.length()));
        List<FormattedCharSequence> lines = this.font.split(Component.literal(visibleText), bodyW - 18);
        int ly = bodyY + 8;
        for (int i = 0; i < Math.min(4, lines.size()); i++) {
            graphics.text(this.font, lines.get(i), bodyX + 9, ly, 0xFFECEFF4);
            ly += 12;
        }
        if (this.revealedChars < this.fullDialogueString.length()) {
            graphics.text(this.font, "[点击或按空格跳过]", bodyX + bodyW - 96, bodyY + textBoxH - 12, 0xFF9AA4B8);
        }

        // Split bottom area: Left = Options List, Right = Quest Preview Card (if any quest option hovered/present)
        int listY = bodyY + textBoxH + 6;
        int listH = PANEL_H - (listY - this.top) - 10;
        boolean hasAnyPreview = this.data.options().stream().anyMatch(o -> o.questPreview() != null && o.questPreview().isPresent());
        int optListW = hasAnyPreview ? 236 : bodyW;

        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_INSET, bodyX, listY, optListW, listH);

        List<DialogueOptionView> opts = this.data.options();
        int visibleRows = Math.max(1, (listH - 8) / OPTION_ROW_H);
        int maxScroll = Math.max(0, opts.size() - visibleRows);
        this.optionScroll = Mth.clamp(this.optionScroll, 0, maxScroll);
        this.hoveredOptionIdx = -1;

        for (int row = 0; row < visibleRows; row++) {
            int idx = this.optionScroll + row;
            if (idx >= opts.size()) {
                break;
            }
            DialogueOptionView opt = opts.get(idx);
            int rx = bodyX + 4;
            int ry = listY + 4 + row * OPTION_ROW_H;
            int rw = optListW - 8;
            int rh = OPTION_ROW_H - 2;
            boolean hovered = inRect(mouseX, mouseY, rx, ry, rw, rh);
            if (hovered) {
                this.hoveredOptionIdx = idx;
            }
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, hovered ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL, rx, ry, rw, rh);

            String prefix = optionPrefix(opt);
            int color = optionColor(opt);
            String label = prefix + resolveOptionLabel(opt);
            String trimmed = this.font.plainSubstrByWidth(label, rw - 14);
            graphics.text(this.font, trimmed, rx + 7, ry + 7, color);
        }

        // Right Quest Preview Card
        if (hasAnyPreview) {
            int cardX = bodyX + optListW + 6;
            int cardW = bodyW - optListW - 6;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_INSET, cardX, listY, cardW, listH);

            QuestPreviewView preview = resolveActivePreview(opts);
            if (preview != null && preview.isPresent()) {
                renderQuestPreviewCard(graphics, preview, cardX + 7, listY + 7, cardW - 14);
            } else {
                graphics.text(this.font, "悬停任务选项查看奖励", cardX + 10, listY + 12, 0xFF8B95A8);
            }
        }
    }

    private QuestPreviewView resolveActivePreview(List<DialogueOptionView> opts) {
        if (this.hoveredOptionIdx >= 0 && this.hoveredOptionIdx < opts.size()) {
            QuestPreviewView p = opts.get(this.hoveredOptionIdx).questPreview();
            if (p != null && p.isPresent()) {
                return p;
            }
        }
        for (DialogueOptionView opt : opts) {
            if (opt.questPreview() != null && opt.questPreview().isPresent()) {
                return opt.questPreview();
            }
        }
        return null;
    }

    private void renderQuestPreviewCard(GuiGraphicsExtractor graphics, QuestPreviewView preview, int x, int y, int w) {
        String title = Component.translatableWithFallback(preview.nameKey(), preview.questId()).getString();
        graphics.text(this.font, this.font.plainSubstrByWidth(title, w), x, y, 0xFFFFD54F);
        int cy = y + 13;

        graphics.text(this.font, "目标：", x, cy, 0xFF9FB0C8);
        cy += 11;
        for (int i = 0; i < Math.min(3, preview.objectiveDescKeys().size()); i++) {
            String objText = "• " + Component.translatableWithFallback(preview.objectiveDescKeys().get(i), "任务目标").getString();
            graphics.text(this.font, this.font.plainSubstrByWidth(objText, w), x, cy, 0xFFDCE3EE);
            cy += 10;
        }

        cy += 4;
        graphics.text(this.font, String.format("奖励: +%d XP  +%d 金币", preview.xpReward(), preview.goldReward()), x, cy, 0xFF8BE28B);
        cy += 11;
        if (preview.unlockFlaskCharge()) {
            graphics.text(this.font, "★ 额外奖励：药瓶最大充能 +1", x, cy, 0xFFFFD54F);
            cy += 11;
        }
        for (int i = 0; i < Math.min(3, preview.rewardItems().size()); i++) {
            RewardItemView item = preview.rewardItems().get(i);
            String itemName = Component.translatableWithFallback(item.nameKey(), item.itemId()).getString();
            String line = "▪ " + itemName + " x" + item.count();
            graphics.text(this.font, this.font.plainSubstrByWidth(line, w), x, cy, rarityColor(item.rarity()));
            cy += 10;
        }
    }

    private void renderShopTab(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int bodyX = this.left + 12;
        int filterY = this.top + 66;
        int bodyW = PANEL_W - 24;

        // Filter pills: All / Gold / Pity Tokens
        drawFilterPill(graphics, bodyX, filterY, 64, "全部商品", this.shopFilter == ShopFilter.ALL, mouseX, mouseY);
        drawFilterPill(graphics, bodyX + 68, filterY, 76, "金币商店", this.shopFilter == ShopFilter.GOLD, mouseX, mouseY);
        drawFilterPill(graphics, bodyX + 148, filterY, 96, "徽记保底兑换", this.shopFilter == ShopFilter.PITY_TOKENS, mouseX, mouseY);

        int listY = filterY + 22;
        int listH = PANEL_H - (listY - this.top) - 10;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_PANEL_INSET, bodyX, listY, bodyW, listH);

        List<ShopOfferView> offers = getFilteredOffers();
        int visibleRows = Math.max(1, (listH - 8) / SHOP_ROW_H);
        int maxScroll = Math.max(0, offers.size() - visibleRows);
        this.shopScroll = Mth.clamp(this.shopScroll, 0, maxScroll);

        PlayerRpgProfile profile = ClientRpgState.getProfile();
        for (int row = 0; row < visibleRows; row++) {
            int idx = this.shopScroll + row;
            if (idx >= offers.size()) {
                break;
            }
            ShopOfferView offer = offers.get(idx);
            int rx = bodyX + 5;
            int ry = listY + 4 + row * SHOP_ROW_H;
            int rw = bodyW - 10;
            int rh = SHOP_ROW_H - 3;

            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE_SLOT_BG, rx, ry, rw, rh);
            // Rarity frame swatch on left
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, rarityFrameSprite(offer.rarity()), rx + 4, ry + 4, 22, 22);

            String itemName = Component.translatableWithFallback(offer.itemNameKey(), offer.itemId()).getString();
            String countTag = offer.count() > 1 ? (" x" + offer.count()) : "";
            graphics.text(this.font, itemName + countTag, rx + 32, ry + 5, rarityColor(offer.rarity()));

            String reqLine = "需求 Lv." + offer.requiredLevel()
                + (offer.dailyLimit() > 0 ? ("  今日剩余:" + offer.remainingToday() + "/" + offer.dailyLimit()) : "  不限购");
            graphics.text(this.font, reqLine, rx + 32, ry + 17, 0xFF9AA4B8);

            // Price & Buy button
            boolean canAfford = canAfford(profile, offer);
            boolean levelOk = profile.level() >= offer.requiredLevel();
            boolean stockOk = offer.dailyLimit() <= 0 || offer.remainingToday() > 0;
            boolean enabled = canAfford && levelOk && stockOk;

            String priceLabel = formatPrice(offer);
            int pw = this.font.width(priceLabel);
            graphics.text(this.font, priceLabel, rx + rw - 74 - pw, ry + 11, canAfford ? 0xFFF4D584 : 0xFFFF6B6B);

            int bx = rx + rw - 66;
            int by = ry + 6;
            boolean btnHover = enabled && inRect(mouseX, mouseY, bx, by, 60, 19);
            Identifier btnSprite = !enabled ? SPRITE_BTN_DISABLED : (btnHover ? SPRITE_BTN_HOVER : SPRITE_BTN_NORMAL);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, btnSprite, bx, by, 60, 19);
            graphics.centeredText(this.font, offer.isPityTokenOffer() ? "保底兑换" : "购买", bx + 30, by + 6,
                enabled ? 0xFFFFF3D1 : 0xFF7B8294);
        }
    }

    private void drawFilterPill(
        GuiGraphicsExtractor graphics, int x, int y, int w, String label, boolean selected, int mouseX, int mouseY
    ) {
        boolean hovered = inRect(mouseX, mouseY, x, y, w, 18);
        Identifier sp = selected ? SPRITE_TAB_ACTIVE : (hovered ? SPRITE_BTN_HOVER : SPRITE_TAB_INACTIVE);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sp, x, y, w, 18);
        graphics.centeredText(this.font, label, x + w / 2, y + 5, selected ? 0xFFFFE599 : 0xFFB8C0D0);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        // Close button
        if (inRect(mx, my, this.left + PANEL_W - 26, this.top + 9, 18, 18)) {
            this.onClose();
            return true;
        }

        // Mode Tabs
        int ty = this.top + 42;
        if (inRect(mx, my, this.left + 12, ty, 110, 20)) {
            this.activeTab = ModeTab.DIALOGUE;
            return true;
        }
        if (!this.data.shopOffers().isEmpty() && inRect(mx, my, this.left + 126, ty, 126, 20)) {
            this.activeTab = ModeTab.SHOP;
            return true;
        }

        if (this.activeTab == ModeTab.SHOP && !this.data.shopOffers().isEmpty()) {
            return handleShopClick(mx, my);
        }
        return handleDialogueClick(mx, my);
    }

    private boolean handleDialogueClick(double mx, double my) {
        int bodyX = this.left + 12;
        int bodyY = this.top + 66;
        int bodyW = PANEL_W - 24;
        int textBoxH = 66;

        // Clicking dialogue box skips typewriter immediately
        if (inRect(mx, my, bodyX, bodyY, bodyW, textBoxH)) {
            if (this.revealedChars < this.fullDialogueString.length()) {
                this.revealedChars = this.fullDialogueString.length();
                return true;
            }
        }

        int listY = bodyY + textBoxH + 6;
        int listH = PANEL_H - (listY - this.top) - 10;
        boolean hasAnyPreview = this.data.options().stream().anyMatch(o -> o.questPreview() != null && o.questPreview().isPresent());
        int optListW = hasAnyPreview ? 236 : bodyW;
        int visibleRows = Math.max(1, (listH - 8) / OPTION_ROW_H);

        List<DialogueOptionView> opts = this.data.options();
        for (int row = 0; row < visibleRows; row++) {
            int idx = this.optionScroll + row;
            if (idx >= opts.size()) {
                break;
            }
            int rx = bodyX + 4;
            int ry = listY + 4 + row * OPTION_ROW_H;
            int rw = optListW - 8;
            int rh = OPTION_ROW_H - 2;
            if (inRect(mx, my, rx, ry, rw, rh)) {
                DialogueOptionView chosen = opts.get(idx);
                if ("close".equals(chosen.actionType())) {
                    this.onClose();
                    return true;
                }
                ClientPacketDistributor.sendToServer(new C2S_NpcDialogueChoicePacket(
                    this.data.npcId(), this.data.nodeId(), chosen.optionId()
                ));
                return true;
            }
        }
        return false;
    }

    private boolean handleShopClick(double mx, double my) {
        int bodyX = this.left + 12;
        int filterY = this.top + 66;
        int bodyW = PANEL_W - 24;

        if (inRect(mx, my, bodyX, filterY, 64, 18)) {
            this.shopFilter = ShopFilter.ALL;
            this.shopScroll = 0;
            return true;
        }
        if (inRect(mx, my, bodyX + 68, filterY, 76, 18)) {
            this.shopFilter = ShopFilter.GOLD;
            this.shopScroll = 0;
            return true;
        }
        if (inRect(mx, my, bodyX + 148, filterY, 96, 18)) {
            this.shopFilter = ShopFilter.PITY_TOKENS;
            this.shopScroll = 0;
            return true;
        }

        int listY = filterY + 22;
        int listH = PANEL_H - (listY - this.top) - 10;
        List<ShopOfferView> offers = getFilteredOffers();
        int visibleRows = Math.max(1, (listH - 8) / SHOP_ROW_H);

        for (int row = 0; row < visibleRows; row++) {
            int idx = this.shopScroll + row;
            if (idx >= offers.size()) {
                break;
            }
            ShopOfferView offer = offers.get(idx);
            int rx = bodyX + 5;
            int ry = listY + 4 + row * SHOP_ROW_H;
            int rw = bodyW - 10;
            int bx = rx + rw - 66;
            int by = ry + 6;
            if (inRect(mx, my, bx, by, 60, 19)) {
                ClientPacketDistributor.sendToServer(new C2S_ShopBuyPacket(this.data.npcId(), offer.offerId()));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int dir = scrollY > 0 ? -1 : 1;
        if (this.activeTab == ModeTab.SHOP) {
            this.shopScroll = Math.max(0, this.shopScroll + dir);
        } else {
            this.optionScroll = Math.max(0, this.optionScroll + dir);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // Spacebar skips typewriter animation cleanly
        if (event.key() == 32 && this.revealedChars < this.fullDialogueString.length()) {
            this.revealedChars = this.fullDialogueString.length();
            return true;
        }
        return super.keyPressed(event);
    }

    private List<ShopOfferView> getFilteredOffers() {
        List<ShopOfferView> all = this.data.shopOffers();
        if (this.shopFilter == ShopFilter.ALL) {
            return all;
        }
        List<ShopOfferView> filtered = new ArrayList<>();
        for (ShopOfferView o : all) {
            if (this.shopFilter == ShopFilter.GOLD && "gold".equals(o.currencyType())) {
                filtered.add(o);
            } else if (this.shopFilter == ShopFilter.PITY_TOKENS && o.isPityTokenOffer()) {
                filtered.add(o);
            }
        }
        return filtered;
    }

    private static boolean canAfford(PlayerRpgProfile profile, ShopOfferView offer) {
        PlayerRpgProfile.Basics b = profile.basics();
        return switch (offer.currencyType()) {
            case "gold" -> b.gold() >= offer.price();
            case "token_ashen_crest" -> b.ashenCrests() >= offer.price();
            case "token_taixu_token" -> b.taixuTokens() >= offer.price();
            default -> false;
        };
    }

    private static String formatPrice(ShopOfferView offer) {
        return switch (offer.currencyType()) {
            case "token_ashen_crest" -> offer.price() + " 灰烬徽记";
            case "token_taixu_token" -> offer.price() + " 太虚令";
            default -> offer.price() + " 金币";
        };
    }

    private static String resolveOptionLabel(DialogueOptionView opt) {
        String fallback = (opt.fallbackLabel() != null && !opt.fallbackLabel().isBlank())
            ? opt.fallbackLabel() : opt.optionId();
        return Component.translatableWithFallback(opt.textKey(), fallback).getString();
    }

    private static String optionPrefix(DialogueOptionView opt) {
        return switch (opt.actionType()) {
            case "complete_quest" -> "[?] ";
            case "accept_quest" -> "[!] ";
            case "open_service", "rest_refresh_bounties" -> "[◆] ";
            case "close" -> "[×] ";
            default -> "[→] ";
        };
    }

    private static int optionColor(DialogueOptionView opt) {
        return switch (opt.actionType()) {
            case "complete_quest" -> 0xFFFFD54F;
            case "accept_quest" -> "main".equals(opt.optionType()) ? 0xFFFFD54F : 0xFF4FC3F7;
            case "open_service", "rest_refresh_bounties" -> 0xFF7DE2D1;
            case "close" -> 0xFFB0B8C8;
            default -> 0xFFECEFF4;
        };
    }

    private static int factionColor(String system) {
        if ("western".equalsIgnoreCase(system)) {
            return 0xFFF4D584;
        }
        if ("eastern".equalsIgnoreCase(system)) {
            return 0xFF7DE2D1;
        }
        return 0xFFD0C4FF;
    }

    private static int rarityColor(String rarity) {
        if (rarity == null) {
            return 0xFFE6E9F0;
        }
        return switch (rarity.toLowerCase()) {
            case "uncommon" -> 0xFF66E07A;
            case "rare" -> 0xFF56A8FF;
            case "epic" -> 0xFFC77DFF;
            case "legendary" -> 0xFFFFAE42;
            default -> 0xFFE6E9F0;
        };
    }

    private static Identifier rarityFrameSprite(String rarity) {
        String r = rarity == null ? "common" : rarity.toLowerCase();
        return switch (r) {
            case "uncommon", "rare", "epic", "legendary" -> sprite("rarity/frame_" + r);
            default -> sprite("rarity/frame_common");
        };
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static Identifier sprite(String path) {
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, path);
    }
}
