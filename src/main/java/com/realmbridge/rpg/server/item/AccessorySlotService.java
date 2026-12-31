package com.realmbridge.rpg.server.item;

import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.storage.PlayerProfileRepository;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Server-authoritative manager for the 4 RPG extended accessory/relic slots
 * (0=necklace, 1=ring_left, 2=ring_right, 3=relic) and the loot overflow inbox (docs/02 §2 & docs/06 §5.1).
 * Every mutation immediately triggers {@link RpgCombatManager#rebuildAndSyncProfile(ServerPlayer)}.
 */
public final class AccessorySlotService {
    public static final int SLOT_NECKLACE = 0;
    public static final int SLOT_RING_LEFT = 1;
    public static final int SLOT_RING_RIGHT = 2;
    public static final int SLOT_RELIC = 3;

    private static final AccessorySlotService INSTANCE = new AccessorySlotService();

    private AccessorySlotService() {}

    public static AccessorySlotService getInstance() {
        return INSTANCE;
    }

    public record SlotActionResult(boolean success, String messageKey, int countMoved) {}

    /**
     * Pure validation checking whether {@code template} can be equipped in RPG accessory slot
     * {@code accessorySlot} by a player with {@code profile}.
     */
    public static String validateAccessoryEquip(
        int accessorySlot,
        RpgEquipmentModels.ItemTemplateData template,
        PlayerRpgProfile profile
    ) {
        if (accessorySlot < 0 || accessorySlot >= PlayerRpgProfile.ACCESSORY_SLOT_COUNT) {
            return "realmbridge.m2.accessory.invalid_slot";
        }
        if (template == null) {
            return "realmbridge.m2.accessory.not_rpg_item";
        }
        if (!matchesAccessorySlot(accessorySlot, template.slot())) {
            return "realmbridge.m2.accessory.slot_mismatch";
        }
        if (profile.level() < template.requiredLevel()) {
            return "realmbridge.m2.accessory.level_too_low";
        }
        if (!template.requiredBranch().isBlank()
            && !template.requiredBranch().equals(profile.classProgress().branchId())) {
            return "realmbridge.m2.accessory.branch_mismatch";
        }
        return "";
    }

    public static boolean matchesAccessorySlot(int accessorySlot, String templateSlot) {
        if (templateSlot == null) {
            return false;
        }
        String normalized = templateSlot.toLowerCase(Locale.ROOT);
        return switch (accessorySlot) {
            case SLOT_NECKLACE -> "necklace".equals(normalized);
            case SLOT_RING_LEFT, SLOT_RING_RIGHT ->
                "ring".equals(normalized) || "ring_left".equals(normalized) || "ring_right".equals(normalized);
            case SLOT_RELIC -> "relic".equals(normalized);
            default -> false;
        };
    }

    public static String expectedSlotKey(int accessorySlot) {
        return switch (accessorySlot) {
            case SLOT_NECKLACE -> "necklace";
            case SLOT_RING_LEFT -> "ring_left";
            case SLOT_RING_RIGHT -> "ring_right";
            case SLOT_RELIC -> "relic";
            default -> "none";
        };
    }

    /**
     * Swaps an accessory/relic from player inventory slot {@code inventorySlot} into
     * RPG accessory slot {@code accessorySlot}, enforcing bind-on-equip and syncing stats.
     */
    public SlotActionResult equipFromInventory(ServerPlayer player, int inventorySlot, int accessorySlot) {
        Inventory inv = player.getInventory();
        if (inventorySlot < 0 || inventorySlot >= Inventory.INVENTORY_SIZE) {
            return new SlotActionResult(false, "realmbridge.m2.accessory.invalid_inv_slot", 0);
        }
        ItemStack sourceStack = inv.getItem(inventorySlot);
        if (sourceStack.isEmpty()) {
            return new SlotActionResult(false, "realmbridge.m2.accessory.empty_slot", 0);
        }
        RpgEquipmentData eqData = sourceStack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (eqData == null || eqData.templateId().isBlank()) {
            return new SlotActionResult(false, "realmbridge.m2.accessory.not_rpg_item", 0);
        }

        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgEquipmentModels.ItemTemplateData template = registry.findItemTemplate(eqData.templateId()).orElse(null);

        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);

        String err = validateAccessoryEquip(accessorySlot, template, profile);
        if (!err.isEmpty()) {
            return new SlotActionResult(false, err, 0);
        }

        ItemStack toEquip = sourceStack.copy();
        toEquip.setCount(1);
        // Apply bind-on-equip if configured
        if (template != null && "bind_on_equip".equalsIgnoreCase(template.bindType()) && !eqData.bound()) {
            RpgEquipmentData boundData = new RpgEquipmentData(
                eqData.templateId(), eqData.itemLevel(), eqData.rarity(),
                eqData.enhanceLevel(), eqData.blessProgress(), eqData.affixes(),
                eqData.gemSockets(), eqData.setId(), true
            );
            toEquip.set(RpgDataComponents.EQUIPMENT_DATA.get(), boundData);
        }

        ItemStack previous = profile.equipmentExtras().getAccessory(accessorySlot).copy();
        if (sourceStack.getCount() == 1) {
            inv.setItem(inventorySlot, previous);
        } else {
            sourceStack.shrink(1);
            if (!previous.isEmpty() && !inv.add(previous)) {
                // Rollback if inventory cannot hold swapped-out item
                sourceStack.grow(1);
                return new SlotActionResult(false, "realmbridge.m2.accessory.inventory_full", 0);
            }
        }

        PlayerRpgProfile updated = profile.withAccessorySlot(accessorySlot, toEquip);
        repo.save(player, updated);
        combatMgr.rebuildAndSyncProfile(player);

        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.PLAYERS, 0.8F, 1.2F
        );
        return new SlotActionResult(true, "realmbridge.m2.accessory.equipped", 1);
    }

    /**
     * Unequips an item from RPG accessory slot {@code accessorySlot} into the player's inventory.
     */
    public SlotActionResult unequipToInventory(ServerPlayer player, int accessorySlot) {
        if (accessorySlot < 0 || accessorySlot >= PlayerRpgProfile.ACCESSORY_SLOT_COUNT) {
            return new SlotActionResult(false, "realmbridge.m2.accessory.invalid_slot", 0);
        }
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);

        ItemStack equipped = profile.equipmentExtras().getAccessory(accessorySlot);
        if (equipped.isEmpty()) {
            return new SlotActionResult(false, "realmbridge.m2.accessory.empty_slot", 0);
        }
        ItemStack copy = equipped.copy();
        if (!player.getInventory().add(copy)) {
            return new SlotActionResult(false, "realmbridge.m2.accessory.inventory_full", 0);
        }

        PlayerRpgProfile updated = profile.withAccessorySlot(accessorySlot, ItemStack.EMPTY);
        repo.save(player, updated);
        combatMgr.rebuildAndSyncProfile(player);

        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.75F, 1.1F
        );
        return new SlotActionResult(true, "realmbridge.m2.accessory.unequipped", 1);
    }

    /**
     * Claims a single item from {@code lootOverflow} at {@code overflowIndex} into player inventory.
     */
    public SlotActionResult claimOverflowOne(ServerPlayer player, int overflowIndex) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);
        List<ItemStack> overflow = new ArrayList<>(profile.equipmentExtras().lootOverflow());

        if (overflowIndex < 0 || overflowIndex >= overflow.size()) {
            return new SlotActionResult(false, "realmbridge.m2.overflow.invalid_index", 0);
        }
        ItemStack target = overflow.get(overflowIndex).copy();
        if (target.isEmpty()) {
            overflow.remove(overflowIndex);
            saveOverflow(player, repo, combatMgr, profile, overflow);
            return new SlotActionResult(true, "realmbridge.m2.overflow.claimed", 0);
        }
        if (!player.getInventory().add(target)) {
            return new SlotActionResult(false, "realmbridge.m2.accessory.inventory_full", 0);
        }

        overflow.remove(overflowIndex);
        saveOverflow(player, repo, combatMgr, profile, overflow);
        return new SlotActionResult(true, "realmbridge.m2.overflow.claimed", 1);
    }

    /**
     * Claims as many items as fit from {@code lootOverflow} into the player's inventory.
     */
    public SlotActionResult claimAllOverflow(ServerPlayer player) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);
        List<ItemStack> overflow = profile.equipmentExtras().lootOverflow();
        if (overflow.isEmpty()) {
            return new SlotActionResult(false, "realmbridge.m2.overflow.empty", 0);
        }

        List<ItemStack> remaining = new ArrayList<>();
        int claimed = 0;
        for (ItemStack stack : overflow) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            ItemStack copy = stack.copy();
            if (player.getInventory().add(copy)) {
                claimed++;
            } else {
                remaining.add(copy);
            }
        }
        if (claimed == 0) {
            return new SlotActionResult(false, "realmbridge.m2.accessory.inventory_full", 0);
        }
        saveOverflow(player, repo, combatMgr, profile, remaining);
        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.15F
        );
        return new SlotActionResult(true, "realmbridge.m2.overflow.claimed", claimed);
    }

    private static void saveOverflow(
        ServerPlayer player,
        PlayerProfileRepository repo,
        RpgCombatManager combatMgr,
        PlayerRpgProfile profile,
        List<ItemStack> nextOverflow
    ) {
        PlayerRpgProfile.EquipmentExtras updatedExtras = PlayerRpgProfile.EquipmentExtras.normalized(
            profile.equipmentExtras().accessorySlots(),
            nextOverflow
        );
        PlayerRpgProfile updated = new PlayerRpgProfile(
            profile.basics(), profile.classProgress(), profile.flaskProgress(), updatedExtras, profile.questState()
        );
        repo.save(player, updated);
        combatMgr.rebuildAndSyncProfile(player);
    }
}
