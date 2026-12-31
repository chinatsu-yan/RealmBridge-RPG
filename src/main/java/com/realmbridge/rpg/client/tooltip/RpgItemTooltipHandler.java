package com.realmbridge.rpg.client.tooltip;

import com.google.gson.JsonObject;
import com.realmbridge.rpg.client.screen.character.RpgUiAssets;
import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgElement;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.network.m2.M2ClientState;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.item.AccessorySlotService;
import com.realmbridge.rpg.server.item.RpgEquipmentGenerator;
import com.realmbridge.rpg.server.item.SetBonusEvaluator;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.joml.Vector2ic;

/**
 * Custom RPG Tooltip pipeline for equipment and gems (docs/02 §2-§4 &amp; docs/06 §3.3):
 * <ul>
 *   <li>Formats rarity-colored header, {@code +N} enhancement level, iLvl, level/branch requirements,
 *       scaled primary stats, color-coded T1-T5 affixes, unique legendary effects, gem socket states,
 *       2pc/4pc set bonus activation highlights, and live green/red equipped slot comparison deltas.</li>
 *   <li>Renders Starlight Dark-Stone {@code widget/tooltip_bg} nine-slice background with a crisp
 *       rarity-tinted border frame via {@link RenderTooltipEvent.Pre}.</li>
 * </ul>
 */
public final class RpgItemTooltipHandler {
    private static final int TOOLTIP_PAD_X = 6;
    private static final int TOOLTIP_PAD_Y = 5;

    @SubscribeEvent
    public void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        RpgEquipmentData.GemData gemData = stack.get(RpgDataComponents.GEM_DATA.get());
        RpgDataRegistry registry = M2ClientState.getRegistry();

        if (gemData != null && !gemData.gemId().isBlank()) {
            buildGemTooltip(event.getToolTip(), gemData, registry);
            return;
        }
        if (eq == null || eq.templateId().isBlank()) {
            return;
        }
        buildEquipmentOrMaterialTooltip(event.getToolTip(), stack, eq, event.getEntity(), registry);
    }

    @SubscribeEvent
    public void onRenderTooltipPre(RenderTooltipEvent.Pre event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        RpgRarity rarity = RpgUiAssets.resolveStackRarity(stack);
        if (rarity == null) {
            return;
        }
        List<ClientTooltipComponent> components = event.getComponents();
        if (components.isEmpty()) {
            return;
        }

        // Cancel vanilla purple box and render Starlight Dark-Stone nine-slice tooltip_bg + rarity border
        event.setCanceled(true);

        GuiGraphicsExtractor graphics = event.getGraphics();
        Font font = event.getFont();
        int width = 0;
        int height = components.size() == 1 ? -2 : 0;
        for (ClientTooltipComponent line : components) {
            width = Math.max(width, line.getWidth(font));
            height += line.getHeight(font);
        }

        Vector2ic pos = event.getTooltipPositioner().positionTooltip(
            event.getScreenWidth(), event.getScreenHeight(),
            event.getX(), event.getY(), width, height
        );
        int x = pos.x();
        int y = pos.y();
        int bx = x - TOOLTIP_PAD_X;
        int by = y - TOOLTIP_PAD_Y;
        int bw = width + TOOLTIP_PAD_X * 2;
        int bh = height + TOOLTIP_PAD_Y * 2;

        graphics.pose().pushMatrix();
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgUiAssets.TOOLTIP_BG, bx, by, bw, bh);
        int borderColor = RpgUiAssets.argb(rarity.colorRgb());
        graphics.outline(bx, by, bw, bh, borderColor);
        // Subtle top gold/rarity header accent line beneath title
        if (components.size() > 1) {
            int headerLineY = y + components.get(0).getHeight(font) + 1;
            graphics.horizontalLine(bx + 4, bx + bw - 5, headerLineY, (borderColor & 0x00FFFFFF) | 0x66000000);
        }

        int curY = y;
        for (int i = 0; i < components.size(); i++) {
            ClientTooltipComponent line = components.get(i);
            line.extractText(graphics, font, x, curY);
            curY += line.getHeight(font) + (i == 0 ? 2 : 0);
        }
        curY = y;
        for (int i = 0; i < components.size(); i++) {
            ClientTooltipComponent line = components.get(i);
            line.extractImage(font, x, curY, width, height, graphics);
            curY += line.getHeight(font) + (i == 0 ? 2 : 0);
        }
        graphics.pose().popMatrix();
    }

    // -------------------------------------------------------------------------
    // Equipment / Material Tooltip Builder
    // -------------------------------------------------------------------------

    private static void buildEquipmentOrMaterialTooltip(
        List<Component> lines,
        ItemStack stack,
        RpgEquipmentData eq,
        Player player,
        RpgDataRegistry registry
    ) {
        var tplOpt = registry.findItemTemplate(eq.templateId());
        RpgEquipmentModels.ItemTemplateData tpl = tplOpt.orElse(null);
        RpgRarity rarity = RpgRarity.fromId(eq.rarity());

        lines.clear();

        // 1. Title line: Name + [+N] + [Rarity]
        MutableComponent title = (tpl != null
            ? Component.translatableWithFallback(tpl.nameKey(), eq.templateId())
            : stack.getHoverName().copy())
            .withStyle(s -> s.withColor(rarity.colorRgb()).withBold(true));
        if (eq.enhanceLevel() > 0) {
            title.append(Component.literal(" +" + eq.enhanceLevel()).withStyle(s -> s.withColor(0xF4D584).withBold(true)));
        }
        title.append(Component.literal(" [").withStyle(s -> s.withColor(0x777E92).withBold(false)))
            .append(RpgUiAssets.rarityName(rarity).copy().withStyle(s -> s.withColor(rarity.colorRgb()).withBold(false)))
            .append(Component.literal("]").withStyle(s -> s.withColor(0x777E92).withBold(false)));
        lines.add(title);

        if (tpl == null || !RpgEquipmentGenerator.isGearCategory(tpl.category())) {
            // Material / consumable / token clean tooltip
            if (tpl != null && !tpl.descKey().isBlank()) {
                lines.add(Component.translatableWithFallback(tpl.descKey(), "").withStyle(s -> s.withColor(0xB0B6C8)));
            }
            if (tpl != null && tpl.sellPriceGold() > 0) {
                lines.add(Component.literal("售价: " + tpl.sellPriceGold() + " 金币").withStyle(s -> s.withColor(0xE6C882)));
            }
            return;
        }

        // 2. Metadata: Slot | iLvl | GearScore | System | Bound
        int gearScore = RpgEquipmentGenerator.computeGearScore(eq, registry);
        MutableComponent meta = Component.empty()
            .append(RpgUiAssets.slotName(tpl.slot()).copy().withStyle(s -> s.withColor(0xD8DFEE)))
            .append(Component.literal("  ·  装等 " + eq.itemLevel()).withStyle(s -> s.withColor(0xE6C882)))
            .append(Component.literal("  ·  评分 " + gearScore).withStyle(s -> s.withColor(0x67E8F9)));
        if (eq.bound()) {
            meta.append(Component.literal("  [已绑定]").withStyle(s -> s.withColor(0x94A3B8)));
        }
        lines.add(meta);

        // 3. Level & Branch requirements
        PlayerRpgProfile profile = ClientRpgState.getProfile();
        boolean levelOk = profile.level() >= tpl.requiredLevel();
        MutableComponent req = Component.literal("需求等级: Lv." + tpl.requiredLevel())
            .withStyle(s -> s.withColor(levelOk ? 0x94A3B8 : 0xFF6060));
        if (!tpl.requiredBranch().isBlank()) {
            String curBranch = profile.classProgress().branchId();
            String curArchetype = profile.classProgress().archetypeId();
            boolean branchOk = tpl.requiredBranch().equals(curBranch);
            // Before Lv.10 branch advancement, starter gear matching the player's parent archetype is usable (green)
            if (!branchOk && curBranch.isBlank() && !curArchetype.isBlank() && tpl.requiredLevel() < 10) {
                branchOk = registry.findClass(tpl.requiredBranch())
                    .map(c -> curArchetype.equals(c.parentId()))
                    .orElse(false);
            }
            final boolean branchMet = branchOk;
            Component branchName = Component.translatableWithFallback("realmbridge.class." + tpl.requiredBranch() + ".name", tpl.requiredBranch());
            req.append(Component.literal("  ·  限定职业: ").withStyle(s -> s.withColor(0x94A3B8)))
                .append(branchName.copy().withStyle(s -> s.withColor(branchMet ? 0x55EE77 : 0xFF6060)));
        }
        lines.add(req);

        // 4. Primary Stats (scaled by rarity * enhance)
        double primaryMult = rarity.primaryStatMultiplier() * RpgDamageFormula.enhancementMultiplier(eq.enhanceLevel());
        if (!tpl.baseStats().isEmpty()) {
            lines.add(Component.literal("— 基础主属性 —").withStyle(s -> s.withColor(0xC8A86B)));
            for (var entry : tpl.baseStats().entrySet()) {
                double scaled = entry.getValue() * primaryMult;
                MutableComponent statLine = Component.literal("  +" + RpgUiAssets.formatStatValue(entry.getKey(), scaled) + " ")
                    .withStyle(s -> s.withColor(0xF5F7FA))
                    .append(RpgUiAssets.statName(entry.getKey()).copy().withStyle(s -> s.withColor(0xCBD5E1)));
                if (eq.enhanceLevel() > 0) {
                    int pct = eq.enhanceLevel() * 4;
                    statLine.append(Component.literal(" (+" + pct + "%)").withStyle(s -> s.withColor(0xF4D584)));
                }
                lines.add(statLine);
            }
        }

        // 5. Random Affixes (T1-T5)
        if (!eq.affixes().isEmpty()) {
            lines.add(Component.literal("— 随机词条 —").withStyle(s -> s.withColor(0xC8A86B)));
            for (RpgEquipmentData.AffixInstance affix : eq.affixes()) {
                lines.add(Component.literal("  ").append(RpgUiAssets.formatAffixComponent(affix, registry)));
            }
        }

        // 6. Unique Relic / Legendary Effect
        if (tpl.rawJson() != null && tpl.rawJson().has("unique_effect") && tpl.rawJson().get("unique_effect").isJsonObject()) {
            JsonObject ue = tpl.rawJson().getAsJsonObject("unique_effect");
            String ueNameKey = ue.has("name_key") && ue.get("name_key").isJsonPrimitive() ? ue.get("name_key").getAsString() : "";
            String ueDescKey = ue.has("desc_key") && ue.get("desc_key").isJsonPrimitive() ? ue.get("desc_key").getAsString() : "";
            if (!ueNameKey.isBlank()) {
                lines.add(Component.literal("★ 专属特效: ").withStyle(s -> s.withColor(0xFFAA22))
                    .append(Component.translatableWithFallback(ueNameKey, ueNameKey).withStyle(s -> s.withColor(0xFFD27D))));
                if (!ueDescKey.isBlank()) {
                    lines.add(Component.literal("  ").append(Component.translatableWithFallback(ueDescKey, "").withStyle(s -> s.withColor(0xE2C799))));
                }
            }
        }

        // 7. Gem Sockets
        if (!eq.gemSockets().isEmpty()) {
            lines.add(Component.literal("— 宝石 / 灵石孔位 —").withStyle(s -> s.withColor(0xC8A86B)));
            for (String gemId : eq.gemSockets()) {
                if (gemId == null || gemId.isBlank()) {
                    lines.add(Component.literal("  ◇ 空孔位 (可镶嵌)").withStyle(s -> s.withColor(0x777E92)));
                } else {
                    var gemOpt = registry.findGem(gemId);
                    if (gemOpt.isPresent()) {
                        RpgEquipmentModels.GemDataDef gem = gemOpt.get();
                        MutableComponent gLine = Component.literal("  ◆ ").withStyle(s -> s.withColor(RpgUiAssets.elementColorRgb(gem.element())))
                            .append(Component.translatableWithFallback(gem.nameKey(), gem.id()).withStyle(s -> s.withColor(gem.rarity().colorRgb())))
                            .append(Component.literal(" [T" + gem.tier() + "]").withStyle(s -> s.withColor(0x94A3B8)));
                        StringBuilder statSummary = new StringBuilder();
                        for (var se : gem.stats().entrySet()) {
                            if (!statSummary.isEmpty()) {
                                statSummary.append(", ");
                            }
                            statSummary.append("+").append(RpgUiAssets.formatStatValue(se.getKey(), se.getValue()))
                                .append(" ").append(RpgUiAssets.statName(se.getKey()).getString());
                        }
                        if (!statSummary.isEmpty()) {
                            gLine.append(Component.literal(" (" + statSummary + ")").withStyle(s -> s.withColor(0xA5F3FC)));
                        }
                        lines.add(gLine);
                    } else {
                        lines.add(Component.literal("  ◆ " + gemId).withStyle(s -> s.withColor(0x67E8F9)));
                    }
                }
            }
        }

        // 8. Set Bonus Highlights (2pc / 4pc)
        String effectiveSetId = !eq.setId().isBlank() ? eq.setId() : tpl.setId();
        List<ItemStack> equippedAll = collectClientEquippedTenSlots(player, profile);
        if (!effectiveSetId.isBlank()) {
            registry.findSet(effectiveSetId).ifPresent(setData -> {
                SetBonusEvaluator.EvaluationResult eval = SetBonusEvaluator.evaluateStacks(equippedAll, registry);
                int equippedCount = eval.equippedPiecesOf(setData.id());
                int maxPieces = Math.max(2, setData.pieceTemplateIds().size());
                lines.add(Component.literal("— 套装: ").withStyle(s -> s.withColor(0xC8A86B))
                    .append(Component.translatableWithFallback(setData.nameKey(), setData.id()).withStyle(s -> s.withColor(0xF4D584)))
                    .append(Component.literal(" (" + equippedCount + "/" + maxPieces + ") —").withStyle(s -> s.withColor(0xC8A86B))));
                for (RpgEquipmentModels.SetBonus bonus : setData.bonuses()) {
                    boolean active = equippedCount >= bonus.requiredPieces();
                    int col = active ? 0x55EE77 : 0x6E768A;
                    String prefix = active ? "  [✔ " + bonus.requiredPieces() + "件] " : "  [" + bonus.requiredPieces() + "件] ";
                    lines.add(Component.literal(prefix).withStyle(s -> s.withColor(col))
                        .append(Component.translatableWithFallback(bonus.descKey(), bonus.descKey()).withStyle(s -> s.withColor(col))));
                }
            });
        }

        // 9. Equipped Item Comparison Delta (green increase / red decrease)
        ItemStack equippedInSameSlot = findEquippedComparisonTarget(player, profile, tpl.slot(), stack);
        if (equippedInSameSlot != null && !equippedInSameSlot.isEmpty()) {
            RpgEquipmentData eqEquipped = equippedInSameSlot.get(RpgDataComponents.EQUIPMENT_DATA.get());
            if (eqEquipped != null && !eqEquipped.equals(eq)) {
                appendComparisonBlock(lines, eq, eqEquipped, registry);
            }
        }
    }

    private static void buildGemTooltip(
        List<Component> lines,
        RpgEquipmentData.GemData gemData,
        RpgDataRegistry registry
    ) {
        var defOpt = registry.findGem(gemData.gemId());
        RpgRarity rarity = defOpt.map(RpgEquipmentModels.GemDataDef::rarity).orElse(RpgRarity.COMMON);
        RpgElement element = RpgElement.fromId(gemData.element());
        lines.clear();

        MutableComponent title = Component.translatableWithFallback(
            defOpt.map(RpgEquipmentModels.GemDataDef::nameKey).orElse("realmbridge.gem." + gemData.gemId() + ".name"),
            gemData.gemId()
        ).withStyle(s -> s.withColor(rarity.colorRgb()).withBold(true))
            .append(Component.literal(" [T" + gemData.tier() + "]").withStyle(s -> s.withColor(RpgUiAssets.tierColorRgb(gemData.tier()))));
        lines.add(title);

        String flavor = "eastern".equalsIgnoreCase(gemData.system()) ? "eastern" : "western";
        Component elemLabel = Component.translatableWithFallback("realmbridge.element." + element.id() + "." + flavor, element.id());
        lines.add(Component.literal("属性系别: ").withStyle(s -> s.withColor(0x94A3B8))
            .append(elemLabel.copy().withStyle(s -> s.withColor(RpgUiAssets.elementColorRgb(element))))
            .append(Component.literal("  ·  " + ("eastern".equals(flavor) ? "东方灵石" : "西幻魔晶")).withStyle(s -> s.withColor(0xB0B6C8))));

        if (defOpt.isPresent()) {
            for (var se : defOpt.get().stats().entrySet()) {
                lines.add(Component.literal("  +" + RpgUiAssets.formatStatValue(se.getKey(), se.getValue()) + " ")
                    .withStyle(s -> s.withColor(0x55EE77))
                    .append(RpgUiAssets.statName(se.getKey()).copy().withStyle(s -> s.withColor(0xE2E8F0))));
            }
            if (defOpt.get().tier() < 4 && !defOpt.get().upgradeResultId().isBlank()) {
                lines.add(Component.literal("3 颗同阶可于炼器阁 / 铁匠铺 3 合 1 升阶 (消耗 " + defOpt.get().upgradeCostGold() + " 金币)")
                    .withStyle(s -> s.withColor(0xE6C882)));
            }
        }
        lines.add(Component.literal("支持无损拆卸与自由换装").withStyle(s -> s.withColor(0x777E92)));
    }

    private static void appendComparisonBlock(
        List<Component> lines,
        RpgEquipmentData hovered,
        RpgEquipmentData equipped,
        RpgDataRegistry registry
    ) {
        Map<RpgStatKey, Double> hoveredTotals = aggregateItemFlatStats(hovered, registry);
        Map<RpgStatKey, Double> equippedTotals = aggregateItemFlatStats(equipped, registry);
        int gsDelta = RpgEquipmentGenerator.computeGearScore(hovered, registry)
            - RpgEquipmentGenerator.computeGearScore(equipped, registry);

        List<Component> diffLines = new ArrayList<>();
        if (gsDelta != 0) {
            int col = gsDelta > 0 ? 0x55EE77 : 0xFF6060;
            String arrow = gsDelta > 0 ? "▲ +" : "▼ ";
            diffLines.add(Component.literal("  " + arrow + gsDelta + " 装备评分").withStyle(s -> s.withColor(col)));
        }
        for (RpgStatKey key : RpgStatKey.values()) {
            double hv = hoveredTotals.getOrDefault(key, 0.0);
            double ev = equippedTotals.getOrDefault(key, 0.0);
            double delta = hv - ev;
            if (Math.abs(delta) < 0.0005) {
                continue;
            }
            int col = delta > 0.0 ? 0x55EE77 : 0xFF6060;
            String arrow = delta > 0.0 ? "▲ " : "▼ ";
            diffLines.add(Component.literal("  " + arrow + RpgUiAssets.formatSignedStatDelta(key, delta, false) + " ")
                .withStyle(s -> s.withColor(col))
                .append(RpgUiAssets.statName(key).copy().withStyle(s -> s.withColor(col))));
        }

        if (!diffLines.isEmpty()) {
            lines.add(Component.literal("— 与当前已穿戴对比 —").withStyle(s -> s.withColor(0xC8A86B)));
            lines.addAll(diffLines);
        }
    }

    private static Map<RpgStatKey, Double> aggregateItemFlatStats(RpgEquipmentData eq, RpgDataRegistry registry) {
        Map<RpgStatKey, Double> map = new EnumMap<>(RpgStatKey.class);
        if (eq == null || registry == null) {
            return map;
        }
        RpgRarity rarity = RpgRarity.fromId(eq.rarity());
        double primaryMult = rarity.primaryStatMultiplier() * RpgDamageFormula.enhancementMultiplier(eq.enhanceLevel());
        registry.findItemTemplate(eq.templateId()).ifPresent(tpl -> {
            for (var e : tpl.baseStats().entrySet()) {
                map.merge(e.getKey(), e.getValue() * primaryMult, Double::sum);
            }
        });
        for (RpgEquipmentData.AffixInstance af : eq.affixes()) {
            RpgStatKey.fromKey(af.statKey()).ifPresent(k -> map.merge(k, af.value(), Double::sum));
        }
        for (String gemId : eq.gemSockets()) {
            registry.findGem(gemId).ifPresent(gem -> {
                for (var e : gem.stats().entrySet()) {
                    map.merge(e.getKey(), e.getValue(), Double::sum);
                }
            });
        }
        return map;
    }

    private static List<ItemStack> collectClientEquippedTenSlots(Player player, PlayerRpgProfile profile) {
        Player p = player != null ? player : Minecraft.getInstance().player;
        List<ItemStack> items = new ArrayList<>(10);
        if (p != null) {
            items.add(p.getItemBySlot(EquipmentSlot.HEAD));
            items.add(p.getItemBySlot(EquipmentSlot.CHEST));
            items.add(p.getItemBySlot(EquipmentSlot.LEGS));
            items.add(p.getItemBySlot(EquipmentSlot.FEET));
            items.add(p.getItemBySlot(EquipmentSlot.MAINHAND));
            items.add(p.getItemBySlot(EquipmentSlot.OFFHAND));
        }
        items.addAll(profile.equipmentExtras().accessorySlots());
        return items;
    }

    private static ItemStack findEquippedComparisonTarget(
        Player player,
        PlayerRpgProfile profile,
        String slot,
        ItemStack hovered
    ) {
        Player p = player != null ? player : Minecraft.getInstance().player;
        if (slot == null) {
            return ItemStack.EMPTY;
        }
        ItemStack candidate = switch (slot.toLowerCase(Locale.ROOT)) {
            case "helmet" -> p != null ? p.getItemBySlot(EquipmentSlot.HEAD) : ItemStack.EMPTY;
            case "chestplate" -> p != null ? p.getItemBySlot(EquipmentSlot.CHEST) : ItemStack.EMPTY;
            case "leggings" -> p != null ? p.getItemBySlot(EquipmentSlot.LEGS) : ItemStack.EMPTY;
            case "boots" -> p != null ? p.getItemBySlot(EquipmentSlot.FEET) : ItemStack.EMPTY;
            case "mainhand" -> p != null ? p.getItemBySlot(EquipmentSlot.MAINHAND) : ItemStack.EMPTY;
            case "offhand" -> p != null ? p.getItemBySlot(EquipmentSlot.OFFHAND) : ItemStack.EMPTY;
            case "necklace" -> profile.equipmentExtras().getAccessory(AccessorySlotService.SLOT_NECKLACE);
            case "ring", "ring_left" -> profile.equipmentExtras().getAccessory(AccessorySlotService.SLOT_RING_LEFT);
            case "ring_right" -> profile.equipmentExtras().getAccessory(AccessorySlotService.SLOT_RING_RIGHT);
            case "relic" -> profile.equipmentExtras().getAccessory(AccessorySlotService.SLOT_RELIC);
            default -> ItemStack.EMPTY;
        };
        return candidate == hovered ? ItemStack.EMPTY : candidate;
    }
}
