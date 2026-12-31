package com.realmbridge.rpg.server.world;

import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgWorldModels.QuestData;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.WaystoneView;
import com.realmbridge.rpg.common.registry.RpgParticleTypes;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.combat.PlayerCombatState;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import com.realmbridge.rpg.server.world.RpgRegionManager.WaystoneSpec;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Manages region waystone unlocking, free cross-region fast travel, Return Scroll city recall,
 * and safe-zone Inn / Spirit Spring rest (including instant singleplayer daily bounty refresh).
 */
public final class WaystoneService {
    public static final String CITY_WAYSTONE_ID = "ws_city_xinglan";
    public static final long TELEPORT_COOLDOWN_TICKS = 40L; // 2s
    public static final long RECALL_COOLDOWN_TICKS = 100L;  // 5s
    public static final long REST_COOLDOWN_TICKS = 200L;    // 10s

    private static final WaystoneService INSTANCE = new WaystoneService();

    private final RpgRegionManager regionManager;
    private final Map<UUID, Long> lastTeleportTick = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastRestTick = new ConcurrentHashMap<>();
    private volatile boolean allowRestRefreshInMultiplayer = false;

    public WaystoneService() {
        this(RpgRegionManager.getInstance());
    }

    public WaystoneService(RpgRegionManager regionManager) {
        this.regionManager = regionManager;
    }

    public static WaystoneService getInstance() {
        return INSTANCE;
    }

    public void setAllowRestRefreshInMultiplayer(boolean allow) {
        this.allowRestRefreshInMultiplayer = allow;
    }

    /**
     * Pure testable helper ensuring all {@code default_unlocked} waystones are recorded on the profile.
     */
    public PlayerRpgProfile ensureDefaultWaystones(PlayerRpgProfile profile) {
        PlayerRpgProfile updated = profile;
        for (WaystoneSpec ws : this.regionManager.getAllWaystones()) {
            if (ws.defaultUnlocked()) {
                updated = updated.withUnlockedWaystone(ws.id());
            }
        }
        return updated;
    }

    /**
     * Pure testable check whether a waystone is unlocked (either explicitly or by default).
     */
    public boolean isWaystoneUnlocked(PlayerRpgProfile profile, String waystoneId) {
        if (profile == null || waystoneId == null || waystoneId.isBlank()) {
            return false;
        }
        if (profile.questState().unlockedWaystones().contains(waystoneId)) {
            return true;
        }
        return this.regionManager.findWaystone(waystoneId)
            .map(WaystoneSpec::defaultUnlocked)
            .orElse(false);
    }

    /**
     * Pure testable profile updater for unlocking a waystone.
     */
    public PlayerRpgProfile unlockWaystoneInProfile(PlayerRpgProfile profile, String waystoneId) {
        if (profile == null || waystoneId == null || waystoneId.isBlank()) {
            return profile;
        }
        if (this.regionManager.findWaystone(waystoneId).isEmpty()) {
            return profile;
        }
        return profile.withUnlockedWaystone(waystoneId);
    }

    public List<WaystoneView> buildWaystoneViews(PlayerRpgProfile profile) {
        List<WaystoneView> views = new ArrayList<>();
        for (WaystoneSpec ws : this.regionManager.getAllWaystones()) {
            views.add(new WaystoneView(
                ws.id(),
                ws.nameKey(),
                ws.regionId(),
                ws.regionNameKey(),
                ws.x(),
                ws.y(),
                ws.z(),
                isWaystoneUnlocked(profile, ws.id())
            ));
        }
        return List.copyOf(views);
    }

    public boolean unlockWaystone(ServerPlayer player, String waystoneId) {
        Optional<WaystoneSpec> specOpt = this.regionManager.findWaystone(waystoneId);
        if (specOpt.isEmpty()) {
            return false;
        }
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile before = combatMgr.getProfileRepository().load(player);
        boolean already = before.questState().unlockedWaystones().contains(waystoneId);
        PlayerRpgProfile after = ensureDefaultWaystones(before).withUnlockedWaystone(waystoneId);
        if (already && after.equals(before)) {
            return false;
        }

        combatMgr.getProfileRepository().save(player, after);
        combatMgr.rebuildAndSyncProfile(player);
        QuestManager.getInstance().syncQuestDataToPlayer(player);

        WaystoneSpec ws = specOpt.get();
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                RpgSoundEvents.SKILL_HOLY_SLASH.get(), SoundSource.PLAYERS, 0.9F, 1.35F);
            level.sendParticles(RpgParticleTypes.HOLY_STARBURST.get(),
                player.getX(), player.getY() + 1.0, player.getZ(), 18, 0.6, 0.8, 0.6, 0.04);
        }
        player.sendSystemMessage(Component.literal("✦ 已激活传送碑：")
            .append(Component.translatableWithFallback(ws.nameKey(), ws.id()))
            .withStyle(ChatFormatting.GOLD));
        return true;
    }

    public boolean teleportToWaystone(ServerPlayer player, String waystoneId) {
        if (!(player.level() instanceof ServerLevel currentLevel)) {
            return false;
        }
        long nowTick = currentLevel.getGameTime();
        long prevTick = this.lastTeleportTick.getOrDefault(player.getUUID(), -TELEPORT_COOLDOWN_TICKS);
        if (nowTick - prevTick < TELEPORT_COOLDOWN_TICKS) {
            player.sendOverlayMessage(Component.literal("✦ 传送灵阵充能中，请稍候...").withStyle(ChatFormatting.YELLOW));
            return false;
        }

        Optional<WaystoneSpec> wsOpt = this.regionManager.findWaystone(waystoneId);
        if (wsOpt.isEmpty()) {
            return false;
        }
        WaystoneSpec ws = wsOpt.get();
        PlayerRpgProfile profile = RpgCombatManager.getInstance().getProfileRepository().load(player);
        if (!isWaystoneUnlocked(profile, ws.id())) {
            player.sendOverlayMessage(Component.literal("✦ 尚未解锁该传送碑，请先前往探索激活。").withStyle(ChatFormatting.RED));
            return false;
        }

        ServerLevel overworld = currentLevel.getServer().getLevel(Level.OVERWORLD);
        ServerLevel targetLevel = overworld != null ? overworld : currentLevel;

        double targetX = ws.x() + 0.5;
        double targetY = ws.y() + 1.0;
        double targetZ = ws.z() + 0.5;

        // If teleporting to Starwave Nexus and sample world was generated at a custom hub origin, honor it
        if (CITY_WAYSTONE_ID.equals(ws.id())) {
            SampleWorldData worldData = SampleWorldData.get(targetLevel);
            if (worldData.isGenerated()) {
                BlockPos hub = worldData.getHubOrigin();
                targetX = hub.getX() + 0.5;
                targetY = hub.getY() + 1.1;
                targetZ = hub.getZ() + 4.5;
            }
        } else {
            int surfaceY = targetLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ws.x(), ws.z());
            if (surfaceY > targetLevel.getMinY() + 4) {
                targetY = Math.max(ws.y(), surfaceY) + 0.5;
            }
        }

        this.lastTeleportTick.put(player.getUUID(), nowTick);
        player.teleportTo(targetLevel, targetX, targetY, targetZ, Set.of(), player.getYRot(), player.getXRot(), false);
        targetLevel.playSound(null, targetX, targetY, targetZ,
            RpgSoundEvents.SKILL_ARCANE_CAST.get(), SoundSource.PLAYERS, 1.0F, 1.15F);
        targetLevel.sendParticles(RpgParticleTypes.TALISMAN_SEAL.get(),
            targetX, targetY + 0.8, targetZ, 24, 0.7, 0.8, 0.7, 0.05);

        player.sendOverlayMessage(Component.literal("✦ 已传送至：")
            .append(Component.translatableWithFallback(ws.nameKey(), ws.id()))
            .withStyle(ChatFormatting.AQUA));
        QuestManager.getInstance().onPlayerReachRegion(player, ws.regionId());
        return true;
    }

    public boolean useReturnScroll(ServerPlayer player, ItemStack scrollStack) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        long nowTick = level.getGameTime();
        long prevTick = this.lastTeleportTick.getOrDefault(player.getUUID(), -RECALL_COOLDOWN_TICKS);
        if (nowTick - prevTick < RECALL_COOLDOWN_TICKS) {
            player.sendOverlayMessage(Component.literal("✦ 回城术冷却中...").withStyle(ChatFormatting.YELLOW));
            return false;
        }

        boolean ok = recallToCity(player);
        if (ok && scrollStack != null && !scrollStack.isEmpty() && !player.isCreative()) {
            scrollStack.shrink(1);
        }
        return ok;
    }

    public boolean recallToCity(ServerPlayer player) {
        return teleportToWaystone(player, CITY_WAYSTONE_ID);
    }

    /**
     * Pure testable helper for Inn / Spirit Spring rest daily bounty refresh.
     * In singleplayer (or when multiplayer rest refresh is enabled), immediately rolls a fresh
     * set of daily bounties and resets daily double dungeon counters without waiting 24 real hours.
     */
    public record RestRefreshResult(
        boolean refreshedBounties,
        List<String> newDailyBounties,
        PlayerRpgProfile updatedProfile
    ) {}

    public RestRefreshResult refreshDailyBountiesOnRest(
        PlayerRpgProfile profile,
        Collection<QuestData> allQuests,
        long currentEpochDay,
        boolean isSingleplayer,
        Random rng
    ) {
        PlayerRpgProfile refilled = profile.withRefilledFlasks();
        boolean canRefresh = isSingleplayer || this.allowRestRefreshInMultiplayer
            || currentEpochDay > profile.basics().lastDailyResetEpochDay();
        if (!canRefresh) {
            return new RestRefreshResult(false, refilled.questState().dailyBounties(), refilled);
        }

        List<String> rolled = QuestManager.rollDailyBounties(refilled, allQuests, rng);
        long nextCycleDay = Math.max(currentEpochDay, refilled.basics().lastDailyResetEpochDay() + 1L);

        PlayerRpgProfile.Basics nextBasics = new PlayerRpgProfile.Basics(
            refilled.basics().level(),
            refilled.basics().xp(),
            refilled.basics().gold(),
            refilled.basics().ashenCrests(),
            refilled.basics().taixuTokens(),
            0, // reset daily double dungeon counter
            nextCycleDay
        );
        PlayerRpgProfile.QuestState oldQs = refilled.questState();
        PlayerRpgProfile.QuestState nextQs = new PlayerRpgProfile.QuestState(
            new LinkedHashMap<>(oldQs.activeObjectives()),
            oldQs.completedQuests(),
            oldQs.pinnedQuests(),
            rolled,
            oldQs.unlockedWaystones()
        );
        PlayerRpgProfile updated = new PlayerRpgProfile(
            nextBasics, refilled.classProgress(), refilled.flaskProgress(), refilled.equipmentExtras(), nextQs
        );
        return new RestRefreshResult(true, rolled, updated);
    }

    /**
     * Interacting with the Safe-City Inn or Spirit Spring: restores full HP/stamina/resource/flasks
     * and in singleplayer immediately refreshes today's Daily Bounties.
     */
    public boolean restAtInnOrSpring(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        long nowTick = level.getGameTime();
        long prev = this.lastRestTick.getOrDefault(player.getUUID(), -REST_COOLDOWN_TICKS);
        if (nowTick - prev < REST_COOLDOWN_TICKS) {
            player.sendOverlayMessage(Component.literal("✦ 刚刚在灵泉休整过，稍后再试。").withStyle(ChatFormatting.YELLOW));
            return false;
        }
        this.lastRestTick.put(player.getUUID(), nowTick);

        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        RpgStatContainer stats = combatMgr.getOrCreateStats(player);
        PlayerCombatState combat = combatMgr.getOrCreateCombatState(player);
        combat.refillAll(stats);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);

        PlayerRpgProfile profile = combatMgr.getProfileRepository().load(player);
        boolean isSingleplayer = level.getServer().isSingleplayer();
        long today = LocalDate.now().toEpochDay();
        RestRefreshResult result = refreshDailyBountiesOnRest(
            profile,
            RpgDataManager.getCurrent().npcQuests().values(),
            today,
            isSingleplayer,
            new Random(nowTick ^ player.getUUID().getMostSignificantBits())
        );

        combatMgr.getProfileRepository().save(player, result.updatedProfile());
        combatMgr.rebuildAndSyncProfile(player);
        QuestManager.getInstance().syncQuestDataToPlayer(player);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            RpgSoundEvents.COMBAT_FLASK_USE.get(), SoundSource.PLAYERS, 1.0F, 1.15F);
        level.sendParticles(RpgParticleTypes.AZURE_LOTUS_PETAL.get(),
            player.getX(), player.getY() + 1.0, player.getZ(), 22, 0.7, 0.8, 0.7, 0.03);

        if (result.refreshedBounties()) {
            player.sendSystemMessage(Component.literal(
                "✦ 在灵泉休整完毕：生命/耐力/药瓶已回满，并已刷新 " + result.newDailyBounties().size() + " 项每日悬赏！"
            ).withStyle(ChatFormatting.GREEN));
        } else {
            player.sendSystemMessage(Component.literal(
                "✦ 在灵泉休整完毕：生命/耐力/药瓶已完全恢复。（多人服每日悬赏按服务器现实日期刷新）"
            ).withStyle(ChatFormatting.AQUA));
        }
        return true;
    }

    public void evictPlayer(UUID playerUuid) {
        this.lastTeleportTick.remove(playerUuid);
        this.lastRestTick.remove(playerUuid);
    }
}
