package com.realmbridge.rpg.server.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.data.RpgWorldModels.RegionData;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.m4.S2C_M4ClientActionPacket;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.combat.PlayerCombatState;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SmithingTableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Authoritative M4 region lookup, adventure anti-grief protection, safe-zone vitality regeneration,
 * and interactive waystone / inn spirit spring / dungeon portal triggers.
 * All cooldowns and tick checks strictly use {@code ServerLevel.getGameTime()}.
 */
public final class RpgRegionManager {
    private static final int REGION_TICK_INTERVAL = 10; // 0.5s
    private static final long PROTECT_MSG_COOLDOWN_TICKS = 40L;
    private static final double WAYSTONE_AUTO_UNLOCK_RADIUS = 10.0;
    private static final double PORTAL_INTERACT_RADIUS = 8.0;

    private static final RpgRegionManager INSTANCE = new RpgRegionManager();

    public record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean contains(double x, double y, double z) {
            return x >= this.minX && x <= this.maxX
                && y >= this.minY && y <= this.maxY
                && z >= this.minZ && z <= this.maxZ;
        }
    }

    public record Rules(
        boolean pvpEnabled,
        boolean blockBreakAllowed,
        boolean blockPlaceAllowed,
        boolean naturalVanillaSpawns,
        boolean combatEnabled,
        double safeRegenHpPctPerSec
    ) {
        public static final Rules DEFAULT_PROTECTED = new Rules(false, false, false, false, true, 0.0);
    }

    public record WaystoneSpec(
        String id,
        String nameKey,
        String regionId,
        String regionNameKey,
        String dimension,
        int x,
        int y,
        int z,
        double safeRadius,
        boolean defaultUnlocked
    ) {
        public double horizontalDistanceSq(double px, double pz) {
            double dx = px - (this.x + 0.5);
            double dz = pz - (this.z + 0.5);
            return dx * dx + dz * dz;
        }
    }

    public record DungeonPortalSpec(
        String dungeonId,
        String nameKey,
        String regionId,
        int x,
        int y,
        int z
    ) {}

    public record WorldBossAltarSpec(
        String bossId,
        int x,
        int y,
        int z,
        int respawnTicks,
        String summonItemId,
        double announceRadius
    ) {}

    public record RegionSpec(
        String id,
        String nameKey,
        String descKey,
        String system,
        String regionType,
        String dimension,
        int minLevel,
        int maxLevel,
        Bounds bounds,
        Rules rules,
        List<WaystoneSpec> waystones,
        List<DungeonPortalSpec> dungeonPortals,
        WorldBossAltarSpec worldBossAltar
    ) {
        public boolean isSafeCity() {
            return "safe_city".equalsIgnoreCase(this.regionType);
        }

        public int priority() {
            if (isSafeCity()) {
                return 3;
            }
            if ("dev_sandbox".equalsIgnoreCase(this.regionType)) {
                return 2;
            }
            return 1;
        }
    }

    private volatile List<RegionSpec> parsedRegions = List.of();
    private volatile Map<String, WaystoneSpec> waystonesById = Map.of();

    private final Map<UUID, String> playerLastRegion = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastProtectWarningTick = new ConcurrentHashMap<>();

    public RpgRegionManager() {}

    /**
     * Test-friendly constructor accepting an explicit map of {@link RegionData}.
     */
    public RpgRegionManager(Map<String, RegionData> explicitRegions) {
        reloadFromRegions(explicitRegions);
    }

    public static RpgRegionManager getInstance() {
        return INSTANCE;
    }

    public void reloadFromRegistry(RpgDataRegistry registry) {
        reloadFromRegions(registry == null ? Map.of() : registry.regions());
    }

    public void reloadFromRegions(Map<String, RegionData> regions) {
        List<RegionSpec> list = new ArrayList<>();
        Map<String, WaystoneSpec> wsMap = new LinkedHashMap<>();
        if (regions != null) {
            for (RegionData data : regions.values()) {
                RegionSpec spec = parseRegion(data);
                list.add(spec);
                for (WaystoneSpec ws : spec.waystones()) {
                    wsMap.put(ws.id(), ws);
                }
            }
        }
        list.sort(Comparator.comparingInt(RegionSpec::priority).reversed().thenComparing(RegionSpec::id));
        this.parsedRegions = List.copyOf(list);
        this.waystonesById = Map.copyOf(wsMap);
    }

    private void ensureLoaded() {
        if (this.parsedRegions.isEmpty()) {
            RpgDataRegistry reg = RpgDataManager.getCurrent();
            if (!reg.regions().isEmpty()) {
                reloadFromRegistry(reg);
            }
        }
    }

    public List<RegionSpec> getAllRegions() {
        ensureLoaded();
        return this.parsedRegions;
    }

    public Collection<WaystoneSpec> getAllWaystones() {
        ensureLoaded();
        return this.waystonesById.values();
    }

    public Optional<WaystoneSpec> findWaystone(String waystoneId) {
        ensureLoaded();
        if (waystoneId == null || waystoneId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(this.waystonesById.get(waystoneId));
    }

    public Optional<RegionSpec> findRegionById(String regionId) {
        ensureLoaded();
        if (regionId == null || regionId.isBlank()) {
            return Optional.empty();
        }
        for (RegionSpec region : this.parsedRegions) {
            if (regionId.equals(region.id())) {
                return Optional.of(region);
            }
        }
        return Optional.empty();
    }

    public Optional<RegionSpec> findRegionAt(String dimensionId, double x, double y, double z) {
        ensureLoaded();
        String dim = dimensionId == null ? "minecraft:overworld" : dimensionId;
        for (RegionSpec region : this.parsedRegions) {
            if (region.dimension().equals(dim) && region.bounds().contains(x, y, z)) {
                return Optional.of(region);
            }
        }
        return Optional.empty();
    }

    public Optional<RegionSpec> findRegionAt(Level level, double x, double y, double z) {
        return findRegionAt(level.dimension().identifier().toString(), x, y, z);
    }

    public boolean isInSafeZone(String dimensionId, double x, double y, double z) {
        Optional<RegionSpec> regionOpt = findRegionAt(dimensionId, x, y, z);
        if (regionOpt.isPresent()) {
            RegionSpec region = regionOpt.get();
            if (region.isSafeCity() || !region.rules().combatEnabled()) {
                return true;
            }
        }
        ensureLoaded();
        String dim = dimensionId == null ? "minecraft:overworld" : dimensionId;
        for (WaystoneSpec ws : this.waystonesById.values()) {
            if (ws.dimension().equals(dim) && ws.safeRadius() > 0.0) {
                if (ws.horizontalDistanceSq(x, z) <= ws.safeRadius() * ws.safeRadius()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Pure testable check for whether breaking a block at (x, y, z) should be blocked.
     */
    public boolean shouldCancelBlockBreak(String dimensionId, int x, int y, int z, boolean isCreativeOrSpectator) {
        if (isCreativeOrSpectator) {
            return false;
        }
        return findRegionAt(dimensionId, x, y, z)
            .map(r -> !r.rules().blockBreakAllowed())
            .orElse(false);
    }

    /**
     * Pure testable check for whether placing a block at (x, y, z) should be blocked.
     */
    public boolean shouldCancelBlockPlace(String dimensionId, int x, int y, int z, boolean isCreativeOrSpectator) {
        if (isCreativeOrSpectator) {
            return false;
        }
        return findRegionAt(dimensionId, x, y, z)
            .map(r -> !r.rules().blockPlaceAllowed())
            .orElse(false);
    }

    /**
     * Pure testable check for whether an explosion should be stripped of terrain destruction at (x, y, z).
     */
    public boolean shouldProtectExplosionBlock(String dimensionId, int x, int y, int z) {
        return findRegionAt(dimensionId, x, y, z)
            .map(r -> !r.rules().blockBreakAllowed())
            .orElse(false);
    }

    /**
     * Preserves doors, chests, crafting benches, anvils, enchanting tables, brewing stands, and waystones.
     */
    public static boolean isAllowedBlockInteraction(BlockState state) {
        if (state == null) {
            return false;
        }
        var block = state.getBlock();
        return state.is(BlockTags.DOORS)
            || state.is(BlockTags.TRAPDOORS)
            || state.is(BlockTags.FENCE_GATES)
            || state.is(BlockTags.BUTTONS)
            || block instanceof ChestBlock
            || block instanceof EnderChestBlock
            || block instanceof BarrelBlock
            || block instanceof CraftingTableBlock
            || block instanceof AnvilBlock
            || block instanceof SmithingTableBlock
            || block instanceof EnchantingTableBlock
            || block instanceof BrewingStandBlock
            || block instanceof LayeredCauldronBlock
            || block instanceof LecternBlock
            || block instanceof SignBlock
            || block instanceof BedBlock
            || block instanceof CampfireBlock
            || block == Blocks.LODESTONE
            || block == Blocks.CRYING_OBSIDIAN
            || block == Blocks.AMETHYST_BLOCK;
    }

    public Optional<WaystoneSpec> findNearestWaystone(String dimensionId, double x, double z, double maxRadius) {
        ensureLoaded();
        String dim = dimensionId == null ? "minecraft:overworld" : dimensionId;
        double bestDistSq = maxRadius * maxRadius;
        WaystoneSpec best = null;
        for (WaystoneSpec ws : this.waystonesById.values()) {
            if (!ws.dimension().equals(dim)) {
                continue;
            }
            double dSq = ws.horizontalDistanceSq(x, z);
            if (dSq <= bestDistSq) {
                bestDistSq = dSq;
                best = ws;
            }
        }
        return Optional.ofNullable(best);
    }

    public Optional<DungeonPortalSpec> findNearestDungeonPortal(String dimensionId, double x, double z, double maxRadius) {
        ensureLoaded();
        String dim = dimensionId == null ? "minecraft:overworld" : dimensionId;
        double bestDistSq = maxRadius * maxRadius;
        DungeonPortalSpec best = null;
        for (RegionSpec region : this.parsedRegions) {
            if (!region.dimension().equals(dim)) {
                continue;
            }
            for (DungeonPortalSpec portal : region.dungeonPortals()) {
                double dx = x - (portal.x() + 0.5);
                double dz = z - (portal.z() + 0.5);
                double dSq = dx * dx + dz * dz;
                if (dSq <= bestDistSq) {
                    bestDistSq = dSq;
                    best = portal;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    @SubscribeEvent
    public void onBreakBlock(BreakBlockEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Player player = event.getPlayer();
        boolean bypass = player != null && (player.isCreative() || player.isSpectator());
        BlockPos pos = event.getPos();
        if (shouldCancelBlockBreak(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ(), bypass)) {
            event.setCanceled(true);
            event.setNotifyClient(true);
            if (player instanceof ServerPlayer serverPlayer) {
                sendProtectedWarning(serverPlayer, level.getGameTime());
            }
        }
    }

    @SubscribeEvent
    public void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity actor = event.getEntity();
        boolean bypass = actor instanceof Player p && (p.isCreative() || p.isSpectator());
        BlockPos pos = event.getPos();
        if (shouldCancelBlockPlace(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ(), bypass)) {
            event.setCanceled(true);
            if (actor instanceof ServerPlayer serverPlayer) {
                sendProtectedWarning(serverPlayer, level.getGameTime());
            }
        }
    }

    @SubscribeEvent
    public void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        String dim = level.dimension().identifier().toString();
        event.getAffectedBlocks().removeIf(pos ->
            shouldProtectExplosionBlock(dim, pos.getX(), pos.getY(), pos.getZ())
        );
    }

    @SubscribeEvent
    public void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer target)) {
            return;
        }
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        String dim = level.dimension().identifier().toString();
        // Safe zones prevent combat damage
        if (isInSafeZone(dim, target.getX(), target.getY(), target.getZ())) {
            event.setCanceled(true);
            return;
        }
        // Prevent PVP in regions where pvp_enabled == false
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof Player && attacker != target) {
            boolean pvpAllowed = findRegionAt(dim, target.getX(), target.getY(), target.getZ())
                .map(r -> r.rules().pvpEnabled())
                .orElse(true);
            if (!pvpAllowed) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        String dim = level.dimension().identifier().toString();

        // 1. Waystone Lodestone interaction
        if (state.is(Blocks.LODESTONE)) {
            Optional<WaystoneSpec> nearestWs = findNearestWaystone(dim, pos.getX(), pos.getZ(), 12.0);
            if (nearestWs.isPresent()) {
                WaystoneService.getInstance().unlockWaystone(player, nearestWs.get().id());
                QuestManager.getInstance().syncQuestDataToPlayer(player);
                RpgNetwork.sendToPlayer(player, new S2C_M4ClientActionPacket(
                    S2C_M4ClientActionPacket.ACTION_OPEN_WAYSTONES, nearestWs.get().id()
                ));
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
        }

        // 2. Safe-city Inn Bed / Spirit Spring Cauldron / Rest Fountain -> heal + singleplayer instant bounty refresh
        Optional<RegionSpec> regionOpt = findRegionAt(dim, pos.getX(), pos.getY(), pos.getZ());
        if (regionOpt.isPresent() && regionOpt.get().isSafeCity()) {
            if (state.getBlock() instanceof LayeredCauldronBlock
                || state.getBlock() instanceof BedBlock
                || state.is(Blocks.SOUL_CAMPFIRE)
                || state.is(Blocks.AMETHYST_BLOCK)) {
                WaystoneService.getInstance().restAtInnOrSpring(player);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
        }

        // 3. Dungeon Portal Archway interaction -> opens Party/Dungeon UI
        if (state.is(Blocks.CRYING_OBSIDIAN) || state.is(Blocks.GILDED_BLACKSTONE) || state.is(Blocks.END_ROD)) {
            Optional<DungeonPortalSpec> portalOpt = findNearestDungeonPortal(dim, pos.getX(), pos.getZ(), PORTAL_INTERACT_RADIUS);
            if (portalOpt.isPresent()) {
                RpgNetwork.sendToPlayer(player, new S2C_M4ClientActionPacket(
                    S2C_M4ClientActionPacket.ACTION_OPEN_SCREEN, "party_dungeon"
                ));
                player.sendOverlayMessage(Component.translatableWithFallback(
                    portalOpt.get().nameKey(), portalOpt.get().dungeonId()
                ).withStyle(ChatFormatting.AQUA));
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (isReturnScroll(stack)) {
            boolean used = WaystoneService.getInstance().useReturnScroll(player, stack);
            if (used) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    private static boolean isReturnScroll(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (eq != null && "consumable_return_scroll".equals(eq.templateId())) {
            return true;
        }
        Identifier model = stack.get(DataComponents.ITEM_MODEL);
        return model != null && "consumable_return_scroll".equals(model.getPath());
    }

    @SubscribeEvent
    public void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        long nowTick = level.getGameTime();
        if (nowTick % REGION_TICK_INTERVAL != 0) {
            return;
        }

        String dim = level.dimension().identifier().toString();
        Optional<RegionSpec> currentRegionOpt = findRegionAt(dim, player.getX(), player.getY(), player.getZ());
        String currentId = currentRegionOpt.map(RegionSpec::id).orElse("");
        String previousId = this.playerLastRegion.put(player.getUUID(), currentId);

        if (!currentId.equals(previousId) && currentRegionOpt.isPresent()) {
            RegionSpec entered = currentRegionOpt.get();
            Component banner = Component.literal("✦ ")
                .append(Component.translatableWithFallback(entered.nameKey(), entered.id()))
                .append(Component.literal(entered.isSafeCity()
                    ? " [安全区]"
                    : String.format(" [Lv.%d–%d]", entered.minLevel(), entered.maxLevel())))
                .withStyle(entered.isSafeCity() ? ChatFormatting.GOLD : ChatFormatting.AQUA);
            player.sendOverlayMessage(banner);
            QuestManager.getInstance().onPlayerReachRegion(player, entered.id());
        }

        // Auto-unlock nearby waystone when walking close
        Optional<WaystoneSpec> nearWs = findNearestWaystone(dim, player.getX(), player.getZ(), WAYSTONE_AUTO_UNLOCK_RADIUS);
        if (nearWs.isPresent()) {
            PlayerRpgProfile profile = RpgCombatManager.getInstance().getProfileRepository().load(player);
            if (!WaystoneService.getInstance().isWaystoneUnlocked(profile, nearWs.get().id())) {
                WaystoneService.getInstance().unlockWaystone(player, nearWs.get().id());
            }
        }

        // Safe zone rapid HP/Stamina regeneration + full flask refill
        if (isInSafeZone(dim, player.getX(), player.getY(), player.getZ())) {
            applySafeZoneRegen(player, currentRegionOpt.orElse(null), nowTick);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            this.playerLastRegion.remove(player.getUUID());
            this.lastProtectWarningTick.remove(player.getUUID());
        }
    }

    public String getPlayerCurrentRegionId(UUID playerUuid) {
        return this.playerLastRegion.getOrDefault(playerUuid, "");
    }

    private void applySafeZoneRegen(ServerPlayer player, RegionSpec region, long nowTick) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        RpgStatContainer stats = combatMgr.getOrCreateStats(player);
        PlayerCombatState combat = combatMgr.getOrCreateCombatState(player);
        PlayerRpgProfile profile = combatMgr.getProfileRepository().load(player);

        double regenPctPerSec = (region != null && region.rules().safeRegenHpPctPerSec() > 0.0)
            ? region.rules().safeRegenHpPctPerSec()
            : 0.15;
        double maxHp = Math.max(1.0, stats.getStat(RpgStatKey.MAX_HP));
        // Called every REGION_TICK_INTERVAL (10 ticks = 0.5s)
        double healDelta = maxHp * regenPctPerSec * (REGION_TICK_INTERVAL / 20.0);
        boolean changed = false;

        if (combat.getCurrentHp() < maxHp) {
            combat.heal(healDelta, maxHp);
            double ratio = Math.max(0.0, Math.min(1.0, combat.getCurrentHp() / maxHp));
            player.setHealth((float) Math.max(1.0, Math.min(player.getMaxHealth(), ratio * player.getMaxHealth())));
            changed = true;
        }
        if (player.getFoodData().getFoodLevel() < 20) {
            player.getFoodData().setFoodLevel(20);
        }
        if (profile.flaskProgress().charges() < profile.flaskProgress().maxCharges()) {
            PlayerRpgProfile refilled = profile.withRefilledFlasks();
            combatMgr.getProfileRepository().save(player, refilled);
            combatMgr.rebuildAndSyncProfile(player);
            return;
        }
        if (changed) {
            RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, profile));
        }
    }

    private void sendProtectedWarning(ServerPlayer player, long nowTick) {
        long prev = this.lastProtectWarningTick.getOrDefault(player.getUUID(), -PROTECT_MSG_COOLDOWN_TICKS);
        if (nowTick - prev >= PROTECT_MSG_COOLDOWN_TICKS) {
            this.lastProtectWarningTick.put(player.getUUID(), nowTick);
            player.sendOverlayMessage(Component.literal("✦ 冒险区域受结界保护，无法破坏或放置方块。")
                .withStyle(ChatFormatting.YELLOW));
        }
    }

    public static RegionSpec parseRegion(RegionData data) {
        JsonObject raw = data.rawJson();
        Bounds bounds = new Bounds(-160, 0, -160, 160, 256, 160);
        if (raw != null && raw.has("bounds") && raw.get("bounds").isJsonObject()) {
            JsonObject b = raw.getAsJsonObject("bounds");
            bounds = new Bounds(
                intOr(b, "min_x", -160),
                intOr(b, "min_y", -64),
                intOr(b, "min_z", -160),
                intOr(b, "max_x", 160),
                intOr(b, "max_y", 320),
                intOr(b, "max_z", 160)
            );
        }

        Rules rules = Rules.DEFAULT_PROTECTED;
        if (raw != null && raw.has("rules") && raw.get("rules").isJsonObject()) {
            JsonObject r = raw.getAsJsonObject("rules");
            rules = new Rules(
                boolOr(r, "pvp_enabled", false),
                boolOr(r, "block_break_allowed", false),
                boolOr(r, "block_place_allowed", false),
                boolOr(r, "natural_vanilla_spawns", false),
                boolOr(r, "combat_enabled", !"safe_city".equalsIgnoreCase(data.regionType())),
                dblOr(r, "safe_regen_hp_pct_per_sec", "safe_city".equalsIgnoreCase(data.regionType()) ? 0.15 : 0.0)
            );
        }

        List<WaystoneSpec> waystones = new ArrayList<>();
        if (raw != null && raw.has("waystones") && raw.get("waystones").isJsonArray()) {
            for (JsonElement el : raw.getAsJsonArray("waystones")) {
                if (el.isJsonObject()) {
                    JsonObject w = el.getAsJsonObject();
                    int[] pos = readPos3(w, "pos");
                    String wsId = strOr(w, "id", "");
                    if (!wsId.isBlank()) {
                        waystones.add(new WaystoneSpec(
                            wsId,
                            strOr(w, "name_key", "realmbridge.waystone." + wsId + ".name"),
                            data.id(),
                            data.nameKey(),
                            data.dimension(),
                            pos[0], pos[1], pos[2],
                            dblOr(w, "safe_radius", 16.0),
                            boolOr(w, "default_unlocked", false)
                        ));
                    }
                }
            }
        }

        List<DungeonPortalSpec> portals = new ArrayList<>();
        if (raw != null && raw.has("dungeon_portals") && raw.get("dungeon_portals").isJsonArray()) {
            for (JsonElement el : raw.getAsJsonArray("dungeon_portals")) {
                if (el.isJsonObject()) {
                    JsonObject p = el.getAsJsonObject();
                    int[] pos = readPos3(p, "pos");
                    String dId = strOr(p, "dungeon_id", "");
                    if (!dId.isBlank()) {
                        portals.add(new DungeonPortalSpec(
                            dId,
                            strOr(p, "name_key", "realmbridge.dungeon." + dId + ".name"),
                            data.id(),
                            pos[0], pos[1], pos[2]
                        ));
                    }
                }
            }
        }

        WorldBossAltarSpec altar = null;
        if (raw != null && raw.has("world_boss_altar") && raw.get("world_boss_altar").isJsonObject()) {
            JsonObject a = raw.getAsJsonObject("world_boss_altar");
            int[] pos = readPos3(a, "pos");
            altar = new WorldBossAltarSpec(
                strOr(a, "boss_id", "boss_mingyan"),
                pos[0], pos[1], pos[2],
                intOr(a, "respawn_ticks", 36000),
                strOr(a, "summon_item_id", "quest_rift_crystal"),
                dblOr(a, "announce_radius", 200.0)
            );
        }

        return new RegionSpec(
            data.id(),
            data.nameKey(),
            data.descKey(),
            data.system(),
            data.regionType(),
            data.dimension(),
            data.minLevel(),
            data.maxLevel(),
            bounds,
            rules,
            List.copyOf(waystones),
            List.copyOf(portals),
            altar
        );
    }

    private static int[] readPos3(JsonObject obj, String key) {
        int[] out = {0, 64, 0};
        if (obj != null && obj.has(key) && obj.get(key).isJsonArray()) {
            JsonArray arr = obj.getAsJsonArray(key);
            for (int i = 0; i < Math.min(3, arr.size()); i++) {
                if (arr.get(i).isJsonPrimitive()) {
                    out[i] = arr.get(i).getAsInt();
                }
            }
        }
        return out;
    }

    private static String strOr(JsonObject obj, String key, String def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : def;
    }

    private static int intOr(JsonObject obj, String key, int def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()
            ? obj.get(key).getAsInt() : def;
    }

    private static double dblOr(JsonObject obj, String key, double def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()
            ? obj.get(key).getAsDouble() : def;
    }

    private static boolean boolOr(JsonObject obj, String key, boolean def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isBoolean()
            ? obj.get(key).getAsBoolean() : def;
    }
}
