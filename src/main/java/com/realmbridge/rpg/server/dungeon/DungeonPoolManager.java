package com.realmbridge.rpg.server.dungeon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.common.entity.TaixuSteleEntity;
import com.realmbridge.rpg.common.entity.mob.RpgMobEntity;
import com.realmbridge.rpg.common.math.TelegraphGeometry;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_TelegraphSpawnPacket;
import com.realmbridge.rpg.common.network.m3.S2C_DungeonResultPacket;
import com.realmbridge.rpg.common.registry.RpgEntities;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.combat.PlayerCombatState;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.mob.BossFightController;
import com.realmbridge.rpg.server.mob.M3ModuleRegistrar;
import com.realmbridge.rpg.server.mob.MobScalingRules;
import com.realmbridge.rpg.server.mob.PersonalLootManager;
import com.realmbridge.rpg.server.mob.RpgSpawnerZoneManager;
import com.realmbridge.rpg.server.party.PartyManager;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerProfileRepository;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Seamless instanced dungeon pool controller operating inside {@code realmbridge:dungeon_pool}
 * (docs/04 §2-§4). Allocates non-overlapping 1024x1024 slots, builds arenas frame-sliced,
 * orchestrates Normal/Hard 1-4 player waves/checkpoints/mechanics/Boss fights,
 * handles Solo rapid revive vs Multiplayer 30s Downed & Ally Rescue, calculates S/A/B/C grades,
 * awards first-clear/weekly/daily rewards, and recycles slots automatically.
 */
public final class DungeonPoolManager {
    public static final String DUNGEON_POOL_DIMENSION_ID = RpgMod.MOD_ID + ":dungeon_pool";
    public static final ResourceKey<Level> DUNGEON_POOL_KEY = ResourceKey.create(
        Registries.DIMENSION,
        Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "dungeon_pool")
    );
    private static final long TICKS_PER_WEEK = 24_000L * 7L;
    private static final AtomicInteger HAZARD_TELEGRAPH_SEQ = new AtomicInteger(70_000);

    private static final DungeonPoolManager INSTANCE = new DungeonPoolManager();

    private record SlotResetTask(int slotId, DungeonArenaBuilder.BuildJob clearJob) {}

    private record PendingDungeonHazard(
        String instanceId,
        double originX,
        double originY,
        double originZ,
        float yaw,
        double length,
        double width,
        float vanillaDamage,
        long resolveTick
    ) {}

    private final DungeonSlotAllocator slotAllocator = new DungeonSlotAllocator();
    private final Map<String, DungeonInstance> instancesById = new ConcurrentHashMap<>();
    private final Map<UUID, String> instanceIdByPlayer = new ConcurrentHashMap<>();
    private final Map<String, UUID> activeRoomSteles = new ConcurrentHashMap<>();
    private final Map<String, List<PendingDungeonHazard>> pendingHazardsByInstance = new ConcurrentHashMap<>();
    private final List<SlotResetTask> activeResetTasks = new ArrayList<>();

    // First-clear & weekly bonus tracking per player (key: "<playerUuid>:<dungeonId>:<difficulty>")
    private final Set<String> firstClearCompleted = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> lastWeeklyBonusWeek = new ConcurrentHashMap<>();

    private boolean bossListenersBound = false;

    private DungeonPoolManager() {}

    public static DungeonPoolManager getInstance() {
        return INSTANCE;
    }

    public DungeonSlotAllocator getSlotAllocator() {
        return this.slotAllocator;
    }

    public void bindBossCallbacks() {
        if (this.bossListenersBound) {
            return;
        }
        this.bossListenersBound = true;
        BossFightController.getInstance().addLifecycleListener(this::onDungeonBossDefeated);
        BossFightController.getInstance().addStaggerListener(this::onDungeonBossStaggered);
    }

    public boolean isPlayerInDungeon(UUID playerUuid) {
        return playerUuid != null && this.instanceIdByPlayer.containsKey(playerUuid);
    }

    public Optional<DungeonInstance> getInstanceForPlayer(UUID playerUuid) {
        if (playerUuid == null) {
            return Optional.empty();
        }
        String id = this.instanceIdByPlayer.get(playerUuid);
        return id == null ? Optional.empty() : Optional.ofNullable(this.instancesById.get(id));
    }

    /**
     * Starts a new dungeon run for either a solo player (no party required!) or a 1-4 player party.
     */
    public PartyManager.ActionResult startDungeon(ServerPlayer initiator, String dungeonId, String difficulty) {
        if (initiator == null) {
            return PartyManager.ActionResult.fail("invalid_player");
        }
        MinecraftServer server = initiator.level().getServer();
        ServerLevel poolLevel = server.getLevel(DUNGEON_POOL_KEY);
        if (poolLevel == null) {
            return PartyManager.ActionResult.fail("dungeon_pool_dimension_missing");
        }

        RpgWorldModels.DungeonData dungeonData = RpgDataManager.getCurrent().dungeons().get(dungeonId);
        if (dungeonData == null) {
            return PartyManager.ActionResult.fail("unknown_dungeon");
        }
        String normalizedDiff = "hard".equalsIgnoreCase(difficulty) ? "hard" : "normal";
        int requiredLv = readDifficultyInt(dungeonData, normalizedDiff, "required_level", "hard".equals(normalizedDiff) ? 22 : 15);
        int maxRevives = readDifficultyInt(dungeonData, normalizedDiff, "revives", "hard".equals(normalizedDiff) ? 3 : 5);

        // Gather participants: solo direct entry OR full online party (leader starts or solo)
        List<ServerPlayer> participants = new ArrayList<>();
        var partyOpt = PartyManager.getInstance().getPartyOf(initiator.getUUID());
        if (partyOpt.isPresent()) {
            PartyManager.Party party = partyOpt.get();
            if (!party.leaderUuid.equals(initiator.getUUID())) {
                return PartyManager.ActionResult.fail("only_party_leader_can_enter");
            }
            for (UUID uid : party.memberIds()) {
                ServerPlayer member = server.getPlayerList().getPlayer(uid);
                if (member != null) {
                    participants.add(member);
                }
            }
        } else {
            participants.add(initiator);
        }

        if (participants.isEmpty() || participants.size() > PartyManager.MAX_PARTY_SIZE) {
            return PartyManager.ActionResult.fail("invalid_party_size");
        }

        PlayerProfileRepository repo = RpgCombatManager.getInstance().getProfileRepository();
        for (ServerPlayer member : participants) {
            if (isPlayerInDungeon(member.getUUID())) {
                return PartyManager.ActionResult.fail("member_already_in_dungeon");
            }
            PlayerRpgProfile profile = repo.load(member);
            if (profile.level() < requiredLv && !member.isCreative()) {
                Component dungeonName = Component.translatable("realmbridge.dungeon." + dungeonId + ".name");
                Component diffLabel = difficultyLabel(normalizedDiff);
                member.sendSystemMessage(Component.translatableWithFallback(
                    "realmbridge.dungeon.msg.level_required",
                    "【星澜秘境】挑战 %s（%s）需要角色达到 Lv.%s。",
                    dungeonName, diffLabel, requiredLv
                ).withStyle(ChatFormatting.RED));
                return PartyManager.ActionResult.fail("level_too_low");
            }
        }

        Optional<DungeonSlotAllocator.AllocatedSlot> slotOpt = this.slotAllocator.allocate();
        if (slotOpt.isEmpty()) {
            return PartyManager.ActionResult.fail("dungeon_pool_full");
        }
        DungeonSlotAllocator.AllocatedSlot slot = slotOpt.get();

        String instanceId = dungeonId + "_" + slot.slotId() + "_" + poolLevel.getGameTime();
        DungeonInstance instance = new DungeonInstance(
            instanceId, slot, dungeonId, normalizedDiff, participants.size(), maxRevives
        );

        Component dungeonName = Component.translatable("realmbridge.dungeon." + dungeonId + ".name").withStyle(ChatFormatting.GOLD);
        Component diffLabel = difficultyLabel(normalizedDiff);
        for (ServerPlayer member : participants) {
            DungeonInstance.ReturnLocation ret = new DungeonInstance.ReturnLocation(
                member.level().dimension(),
                member.getX(), member.getY(), member.getZ(),
                member.getYRot(), member.getXRot()
            );
            instance.addMember(member.getUUID(), member.getGameProfile().name(), ret);
            var tel = instance.getOrCreateTelemetry(member.getUUID(), member.getGameProfile().name());
            tel.branchId = repo.load(member).classProgress().branchId();
            this.instanceIdByPlayer.put(member.getUUID(), instanceId);
            member.sendSystemMessage(Component.translatableWithFallback(
                "realmbridge.dungeon.msg.preparing",
                "【星澜秘境】正在展开独立位面：%s（%s），请稍候...",
                dungeonName, diffLabel
            ).withStyle(ChatFormatting.AQUA));
        }

        instance.setActiveBuildJob(DungeonArenaBuilder.createBuildJob(dungeonId, slot.originX(), slot.originZ()));
        instance.setStartTick(poolLevel.getGameTime());
        this.instancesById.put(instanceId, instance);
        return PartyManager.ActionResult.ok("dungeon_preparing");
    }

    public void leaveDungeon(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Optional<DungeonInstance> opt = getInstanceForPlayer(player.getUUID());
        if (opt.isEmpty()) {
            return;
        }
        DungeonInstance inst = opt.get();
        this.instanceIdByPlayer.remove(player.getUUID());
        inst.removeMember(player.getUUID());
        teleportBackToReturn(player, inst.getReturnLocation(player.getUUID()));
        PartyManager.getInstance().syncToPlayer(player);

        if (inst.getMemberUuids().isEmpty()) {
            scheduleCleanupAndRecycle(player.level().getServer(), inst);
        }
    }

    public void retryFromCheckpoint(ServerPlayer player) {
        if (player == null) {
            return;
        }
        DungeonInstance inst = getInstanceForPlayer(player.getUUID()).orElse(null);
        if (inst == null || (inst.getState() != DungeonInstance.State.FAILED && inst.getState() != DungeonInstance.State.IN_PROGRESS)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        ServerLevel poolLevel = server.getLevel(DUNGEON_POOL_KEY);
        if (poolLevel == null) {
            return;
        }
        long nowTick = poolLevel.getGameTime();
        clearPendingHazards(inst.getInstanceId());
        inst.resetRevivesForRetry();
        inst.setState(DungeonInstance.State.IN_PROGRESS);

        if (inst.getActiveBossUuid() != null) {
            BossFightController.getInstance().resetEncounter(poolLevel, inst.getActiveBossUuid(), nowTick);
        }
        RpgWorldModels.DungeonData data = RpgDataManager.getCurrent().dungeons().get(inst.getDungeonId());
        double[] cpPos = resolveCheckpointWorldPos(data, inst, inst.getUnlockedCheckpointIndex());

        for (UUID uid : inst.getMemberUuids()) {
            ServerPlayer member = server.getPlayerList().getPlayer(uid);
            if (member == null) {
                continue;
            }
            refillPlayerCombatAndFlasks(member);
            teleportToPoolPos(member, poolLevel, cpPos[0], cpPos[1], cpPos[2], 0.0F);
            member.sendSystemMessage(Component.translatableWithFallback(
                "realmbridge.dungeon.msg.retry_checkpoint",
                "【星澜秘境】已从检查点重新开启挑战！复活次数与恢复药瓶已全部补满。"
            ).withStyle(ChatFormatting.GOLD));
        }
    }

    public boolean tryRescueDownedAlly(ServerPlayer rescuer, UUID targetUuid) {
        if (rescuer == null || targetUuid == null || rescuer.getUUID().equals(targetUuid)) {
            return false;
        }
        DungeonInstance inst = getInstanceForPlayer(rescuer.getUUID()).orElse(null);
        if (inst == null || inst.isPlayerDowned(rescuer.getUUID()) || !inst.isPlayerDowned(targetUuid)) {
            return false;
        }
        ServerPlayer target = rescuer.level().getServer().getPlayerList().getPlayer(targetUuid);
        if (target == null || target.distanceToSqr(rescuer) > 16.0) {
            return false;
        }
        inst.clearDowned(targetUuid);
        RpgStatContainer stats = RpgCombatManager.getInstance().getOrCreateStats(target);
        PlayerCombatState combat = RpgCombatManager.getInstance().getOrCreateCombatState(target);
        double maxHp = stats.getStat(com.realmbridge.rpg.common.data.RpgStatKey.MAX_HP);
        combat.setCurrentHp(maxHp * 0.50, maxHp);
        target.setHealth(Math.max(4.0F, target.getMaxHealth() * 0.50F));
        target.removeEffect(MobEffects.SLOWNESS);
        target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 4));
        RpgCombatManager.getInstance().rebuildAndSyncProfile(target);

        rescuer.sendSystemMessage(Component.translatableWithFallback(
            "realmbridge.dungeon.msg.rescued_ally",
            "【星澜秘境】已成功拉起队友 %s（未消耗团队复活次数）！",
            target.getGameProfile().name()
        ).withStyle(ChatFormatting.GREEN));
        target.sendSystemMessage(Component.translatableWithFallback(
            "realmbridge.dungeon.msg.rescued_by",
            "【星澜秘境】你已被队友 %s 拉起，重返战斗！",
            rescuer.getGameProfile().name()
        ).withStyle(ChatFormatting.GREEN));
        return true;
    }

    public void trySelfRevive(ServerPlayer player) {
        if (player == null) {
            return;
        }
        DungeonInstance inst = getInstanceForPlayer(player.getUUID()).orElse(null);
        if (inst == null || !inst.isPlayerDowned(player.getUUID())) {
            return;
        }
        ServerLevel poolLevel = player.level().getServer().getLevel(DUNGEON_POOL_KEY);
        if (poolLevel == null) {
            return;
        }
        if (inst.consumeRevive()) {
            respawnMemberAtCheckpoint(player, poolLevel, inst);
        } else {
            player.sendSystemMessage(Component.translatableWithFallback(
                "realmbridge.dungeon.msg.no_revives",
                "【星澜秘境】剩余复活次数已耗尽！"
            ).withStyle(ChatFormatting.RED));
        }
    }

    public void tryInteractMechanic(ServerPlayer player) {
        if (player == null) {
            return;
        }
        DungeonInstance inst = getInstanceForPlayer(player.getUUID()).orElse(null);
        if (inst == null || inst.getState() != DungeonInstance.State.IN_PROGRESS) {
            return;
        }
        if ("ashen_sanctum".equals(inst.getDungeonId()) && inst.getCurrentRoomIndex() == 0) {
            inst.setRoomMechanicProgress(inst.getRoomMechanicProgress() + 1);
            player.sendSystemMessage(Component.translatableWithFallback(
                "realmbridge.dungeon.ashen.brazier_lit",
                "【灰烬圣堂】圣光火盆已点燃（%s/2）！",
                inst.getRoomMechanicProgress()
            ).withStyle(ChatFormatting.GOLD));
        } else if ("taixu_sword_tomb".equals(inst.getDungeonId()) && inst.getCurrentRoomIndex() == 1) {
            inst.setRoomMechanicProgress(1);
            ServerLevel poolLevel = player.level().getServer().getLevel(DUNGEON_POOL_KEY);
            if (poolLevel != null) {
                pulseActiveRoomStele(poolLevel, inst.getInstanceId(), poolLevel.getGameTime(), 60);
                poolLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    RpgSoundEvents.SKILL_SWORD_QI.get(), SoundSource.BLOCKS, 1.2F, 1.05F);
            }
            player.sendSystemMessage(Component.translatableWithFallback(
                "realmbridge.dungeon.taixu.trial_activated",
                "【太虚剑冢】镇魂古碑共鸣已激活，迎战守阵灵傀！"
            ).withStyle(ChatFormatting.AQUA));
        }
    }

    // ==================== Server Tick Orchestration ====================

    @SubscribeEvent
    public void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel poolLevel = server.getLevel(DUNGEON_POOL_KEY);
        if (poolLevel == null) {
            return;
        }
        long nowTick = poolLevel.getGameTime();

        // 1. Advance background slot cleanup jobs (frame-sliced)
        if (!this.activeResetTasks.isEmpty()) {
            Iterator<SlotResetTask> rIt = this.activeResetTasks.iterator();
            while (rIt.hasNext()) {
                SlotResetTask task = rIt.next();
                task.clearJob().step(poolLevel, DungeonArenaBuilder.DEFAULT_BLOCKS_PER_TICK);
                if (task.clearJob().isComplete()) {
                    this.slotAllocator.releaseSlot(task.slotId());
                    rIt.remove();
                }
            }
        }

        // 2. Tick active dungeon instances
        for (DungeonInstance inst : List.copyOf(this.instancesById.values())) {
            tickInstance(server, poolLevel, inst, nowTick);
        }
    }

    private void tickInstance(MinecraftServer server, ServerLevel poolLevel, DungeonInstance inst, long nowTick) {
        // Expire disconnected members after 5-minute grace period
        Iterator<Map.Entry<UUID, Long>> dcIt = inst.getDisconnectedGraceMap().entrySet().iterator();
        while (dcIt.hasNext()) {
            Map.Entry<UUID, Long> e = dcIt.next();
            if (nowTick >= e.getValue()) {
                dcIt.remove();
                this.instanceIdByPlayer.remove(e.getKey());
                inst.removeMember(e.getKey());
            }
        }

        switch (inst.getState()) {
            case BUILDING -> tickBuildingState(server, poolLevel, inst, nowTick);
            case IN_PROGRESS -> tickInProgressState(server, poolLevel, inst, nowTick);
            case CLEARED, FAILED -> {
                if (inst.getCloseAtTick() > 0L && nowTick >= inst.getCloseAtTick()) {
                    evacuateAndRecycle(server, inst);
                }
            }
            case CLOSING -> {
                // Cleanup already scheduled
            }
        }
    }

    private void tickBuildingState(MinecraftServer server, ServerLevel poolLevel, DungeonInstance inst, long nowTick) {
        DungeonArenaBuilder.BuildJob job = inst.getActiveBuildJob();
        if (job != null && !job.isComplete()) {
            job.step(poolLevel, DungeonArenaBuilder.DEFAULT_BLOCKS_PER_TICK);
            return;
        }
        // Arena build complete -> teleport party to Checkpoint 0 and begin Room 1!
        inst.setActiveBuildJob(null);
        inst.setState(DungeonInstance.State.IN_PROGRESS);
        inst.setStartTick(nowTick);
        inst.setNextWaveSpawnTick(nowTick + 30L);
        inst.setNextHazardPulseTick(nowTick + 100L);

        RpgWorldModels.DungeonData data = RpgDataManager.getCurrent().dungeons().get(inst.getDungeonId());
        double[] cp0 = resolveCheckpointWorldPos(data, inst, 0);
        for (UUID uid : inst.getMemberUuids()) {
            ServerPlayer player = server.getPlayerList().getPlayer(uid);
            if (player != null) {
                refillPlayerCombatAndFlasks(player);
                teleportToPoolPos(player, poolLevel, cp0[0], cp0[1], cp0[2], 0.0F);
                player.sendSystemMessage(Component.translatableWithFallback(
                    "realmbridge.dungeon.msg.entered",
                    "【星澜秘境】已进入 %s（%s）· 剩余复活次数：%s",
                    Component.translatable("realmbridge.dungeon." + inst.getDungeonId() + ".name").withStyle(ChatFormatting.GOLD),
                    difficultyLabel(inst.getDifficulty()),
                    inst.getRemainingRevives()
                ).withStyle(ChatFormatting.AQUA));
            }
        }
    }

    private void tickInProgressState(MinecraftServer server, ServerLevel poolLevel, DungeonInstance inst, long nowTick) {
        RpgWorldModels.DungeonData data = RpgDataManager.getCurrent().dungeons().get(inst.getDungeonId());

        // Enforce dungeon time limit
        int timeLimit = data != null && data.timeLimitTicks() > 0 ? data.timeLimitTicks() : 36_000;
        if (nowTick - inst.getStartTick() >= timeLimit) {
            failInstance(server, poolLevel, inst, nowTick, "副本时限已到");
            return;
        }

        // Tick multiplayer downed countdowns (30 seconds)
        if (!inst.getDownedMap().isEmpty()) {
            for (UUID uid : List.copyOf(inst.getDownedMap().keySet())) {
                Long expireTick = inst.getDownedMap().get(uid);
                ServerPlayer player = server.getPlayerList().getPlayer(uid);
                if (player != null) {
                    player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 25, 6, false, false));
                }
                if (expireTick != null && nowTick >= expireTick) {
                    inst.clearDowned(uid);
                    if (inst.consumeRevive()) {
                        if (player != null) {
                            respawnMemberAtCheckpoint(player, poolLevel, inst);
                        }
                    } else {
                        checkWipeCondition(server, poolLevel, inst, nowTick);
                    }
                }
            }
        }

        // Resolve any armed delayed dungeon hazards whose World-Tick telegraph has completed
        tickPendingDungeonHazards(server, poolLevel, inst, nowTick);

        // Periodic environmental hazard in Taixu Room 1 (Sword Stele line waves) & Room 2 Stele pulse
        if ("taixu_sword_tomb".equals(inst.getDungeonId())) {
            if (inst.getCurrentRoomIndex() == 0 && nowTick >= inst.getNextHazardPulseTick()) {
                inst.setNextHazardPulseTick(nowTick + 140L);
                triggerTaixuSteleHazard(server, poolLevel, inst, nowTick);
            } else if (inst.getCurrentRoomIndex() == 1 && nowTick % 100L == 0L) {
                pulseActiveRoomStele(poolLevel, inst.getInstanceId(), nowTick, 40);
            }
        }

        // Prune dead wave mobs
        Iterator<UUID> mIt = inst.getActiveWaveMobs().iterator();
        while (mIt.hasNext()) {
            Entity e = poolLevel.getEntity(mIt.next());
            if (e == null || !e.isAlive()) {
                mIt.remove();
            }
        }

        // Advance room waves & Boss spawn
        if (data == null || data.rawJson() == null || !data.rawJson().has("rooms")) {
            return;
        }
        JsonArray rooms = data.rawJson().getAsJsonArray("rooms");
        if (inst.getCurrentRoomIndex() >= rooms.size()) {
            return;
        }
        JsonObject room = rooms.get(inst.getCurrentRoomIndex()).getAsJsonObject();
        JsonArray waves = room.has("waves") && room.get("waves").isJsonArray()
            ? room.getAsJsonArray("waves") : new JsonArray();

        if (inst.getCurrentWaveIndex() < waves.size()) {
            if (inst.getActiveWaveMobs().isEmpty() && nowTick >= inst.getNextWaveSpawnTick()) {
                spawnRoomWave(poolLevel, data, inst, waves.get(inst.getCurrentWaveIndex()).getAsJsonObject());
                inst.setCurrentWaveIndex(inst.getCurrentWaveIndex() + 1);
                inst.setNextWaveSpawnTick(nowTick + 40L);
            }
            return;
        }

        // Boss room check
        if (room.has("boss_spawn") && room.get("boss_spawn").isJsonObject()) {
            if (!inst.isBossSpawned()) {
                JsonObject bs = room.getAsJsonObject("boss_spawn");
                String bossId = bs.has("boss_id") ? bs.get("boss_id").getAsString() : "boss_alkas";
                double[] off = readOffset(bs, "offset", 128, 64, 214);
                Mob boss = BossFightController.getInstance().spawnBossEncounter(
                    poolLevel, bossId, inst.getDifficulty(), inst.getInitialPartySize(),
                    inst.getOriginX() + off[0], off[1], inst.getOriginZ() + off[2],
                    inst.getInstanceId()
                );
                if (boss != null) {
                    inst.setBossSpawned(true);
                    inst.setActiveBossUuid(boss.getUUID());
                }
            }
            return;
        }

        // Non-boss room cleared once all waves are defeated -> open gate, unlock checkpoint, advance room!
        if (inst.getActiveWaveMobs().isEmpty()) {
            clearPendingHazards(inst.getInstanceId());
            String gateToOpen = resolveRoomGate(room);
            DungeonArenaBuilder.openGate(poolLevel, inst.getDungeonId(), inst.getOriginX(), inst.getOriginZ(), gateToOpen);
            int nextRoom = inst.getCurrentRoomIndex() + 1;
            inst.setCurrentRoomIndex(nextRoom);
            inst.setCurrentWaveIndex(0);
            inst.setRoomMechanicProgress(0);
            inst.setNextWaveSpawnTick(nowTick + 50L);

            // Spawn Cataclysm TaixuSteleEntity on Taixu Room 2 (Zhenhun Bagua Terrace); discard when advancing to Room 3
            if ("taixu_sword_tomb".equals(inst.getDungeonId())) {
                if (nextRoom == 1) {
                    spawnTaixuRoom2Stele(poolLevel, inst, nowTick);
                } else {
                    discardActiveRoomStele(poolLevel, inst.getInstanceId());
                }
            }

            if (nextRoom >= 2) {
                inst.setUnlockedCheckpointIndex(2);
                for (UUID uid : inst.getMemberUuids()) {
                    ServerPlayer member = server.getPlayerList().getPlayer(uid);
                    if (member != null) {
                        refillPlayerCombatAndFlasks(member);
                        member.sendSystemMessage(Component.translatableWithFallback(
                            "realmbridge.dungeon.msg.boss_checkpoint",
                            "【星澜秘境】关底 Boss 检查点已解锁，通往主殿之路开启！恢复药瓶已补满。"
                        ).withStyle(ChatFormatting.GOLD));
                    }
                }
            } else {
                inst.setUnlockedCheckpointIndex(1);
                for (UUID uid : inst.getMemberUuids()) {
                    ServerPlayer member = server.getPlayerList().getPlayer(uid);
                    if (member != null) {
                        member.sendSystemMessage(Component.translatableWithFallback(
                            "realmbridge.dungeon.msg.room_cleared",
                            "【星澜秘境】当前区域已肃清！机关闸门开启，请继续深入下一区域。"
                        ).withStyle(ChatFormatting.AQUA));
                    }
                }
            }
        }
    }

    private void spawnRoomWave(
        ServerLevel poolLevel,
        RpgWorldModels.DungeonData dungeonData,
        DungeonInstance inst,
        JsonObject waveObj
    ) {
        if (!waveObj.has("spawns") || !waveObj.get("spawns").isJsonArray()) {
            return;
        }
        MobScalingRules.PartyScale scale = MobScalingRules.combinedDungeonScale(inst.getInitialPartySize(), inst.getDifficulty());
        int targetLv = readDifficultyInt(dungeonData, inst.getDifficulty(), "required_level", 15);
        boolean isHard = "hard".equalsIgnoreCase(inst.getDifficulty());

        for (JsonElement sEl : waveObj.getAsJsonArray("spawns")) {
            if (!sEl.isJsonObject()) {
                continue;
            }
            JsonObject sObj = sEl.getAsJsonObject();
            String mobId = sObj.has("mob_id") ? sObj.get("mob_id").getAsString() : "";
            int count = sObj.has("count") ? Math.max(1, sObj.get("count").getAsInt()) : 1;
            int hardExtraAffixes = isHard && sObj.has("hard_extra_affixes") ? sObj.get("hard_extra_affixes").getAsInt() : 0;
            double[] off = readOffset(sObj, "offset", 128, 64, 60);

            for (int i = 0; i < count; i++) {
                double jitterX = (i - (count - 1) * 0.5) * 1.8;
                RpgMobEntity mob = RpgSpawnerZoneManager.getInstance().spawnConfiguredMob(
                    poolLevel,
                    mobId,
                    inst.getOriginX() + off[0] + jitterX,
                    off[1],
                    inst.getOriginZ() + off[2],
                    targetLv,
                    scale.hpMult(),
                    scale.atkMult(),
                    scale.toughnessMult(),
                    hardExtraAffixes,
                    inst.getInstanceId()
                );
                if (mob != null) {
                    inst.getActiveWaveMobs().add(mob.getUUID());
                }
            }
        }
    }

    private void triggerTaixuSteleHazard(MinecraftServer server, ServerLevel poolLevel, DungeonInstance inst, long nowTick) {
        double ox = inst.getOriginX() + 128.0;
        double oy = 68.0;
        double oz = inst.getOriginZ() + 72.0;
        float yaw = 180.0F; // sweeps down the steps toward players
        int telegraphTicks = 30;
        RpgNetwork.sendToPlayersNear(poolLevel, ox, oy, oz, 64.0,
            new S2C_TelegraphSpawnPacket(
                HAZARD_TELEGRAPH_SEQ.incrementAndGet(),
                "line", "eastern_bagua", "normal",
                ox, oy, oz, yaw, 3.0F, 0.0F, 4.0F, 26.0F, 0.0F,
                nowTick, telegraphTicks, 0, -1
            ));
        poolLevel.playSound(null, ox, oy, oz,
            RpgSoundEvents.SKILL_SWORD_QI.get(), SoundSource.HOSTILE, 1.15F, 1.05F);
        this.pendingHazardsByInstance
            .computeIfAbsent(inst.getInstanceId(), k -> new ArrayList<>())
            .add(new PendingDungeonHazard(
                inst.getInstanceId(), ox, oy, oz, yaw, 26.0, 4.0, 3.0F, nowTick + telegraphTicks
            ));
    }

    private void tickPendingDungeonHazards(
        MinecraftServer server,
        ServerLevel poolLevel,
        DungeonInstance inst,
        long nowTick
    ) {
        List<PendingDungeonHazard> hazards = this.pendingHazardsByInstance.get(inst.getInstanceId());
        if (hazards == null || hazards.isEmpty()) {
            return;
        }
        Iterator<PendingDungeonHazard> it = hazards.iterator();
        while (it.hasNext()) {
            PendingDungeonHazard h = it.next();
            if (nowTick < h.resolveTick()) {
                continue;
            }
            it.remove();
            poolLevel.playSound(null, h.originX(), h.originY(), h.originZ(),
                RpgSoundEvents.SKILL_SWORD_QI.get(), SoundSource.HOSTILE, 1.05F, 1.25F);
            for (UUID uid : inst.getMemberUuids()) {
                ServerPlayer p = server.getPlayerList().getPlayer(uid);
                if (p != null && p.isAlive() && p.level() == poolLevel
                    && TelegraphGeometry.isInLine(h.originX(), h.originZ(), h.yaw(), p.getX(), p.getZ(), h.length(), h.width())) {
                    p.hurtServer(poolLevel, poolLevel.damageSources().magic(), h.vanillaDamage());
                }
            }
        }
        if (hazards.isEmpty()) {
            this.pendingHazardsByInstance.remove(inst.getInstanceId());
        }
    }

    private void clearPendingHazards(String instanceId) {
        if (instanceId != null) {
            this.pendingHazardsByInstance.remove(instanceId);
        }
    }

    // ==================== Boss Clear, Grading & Rewards ====================

    private void onDungeonBossStaggered(ServerLevel level, BossFightController.BossEncounter enc, Mob boss) {
        if (enc.dungeonInstanceId.isBlank()) {
            return;
        }
        DungeonInstance inst = this.instancesById.get(enc.dungeonInstanceId);
        if (inst != null) {
            inst.incrementBossStaggerCount();
        }
    }

    private void onDungeonBossDefeated(ServerLevel level, BossFightController.BossEncounter enc, Mob boss, ServerPlayer killer) {
        if (enc.dungeonInstanceId.isBlank()) {
            return;
        }
        DungeonInstance inst = this.instancesById.get(enc.dungeonInstanceId);
        if (inst == null || inst.getState() != DungeonInstance.State.IN_PROGRESS) {
            return;
        }
        MinecraftServer server = level.getServer();
        long nowTick = level.getGameTime();
        inst.setState(DungeonInstance.State.CLEARED);
        inst.setClearTick(nowTick);
        inst.setCloseAtTick(nowTick + DungeonInstance.AUTO_RETURN_DELAY_TICKS);

        int clearTicks = (int) Math.max(20L, nowTick - inst.getStartTick());
        RpgWorldModels.DungeonData data = RpgDataManager.getCurrent().dungeons().get(inst.getDungeonId());
        DungeonGrading.GradeResult grade = DungeonGrading.evaluate(
            data, clearTicks, inst.getTotalDeaths(), inst.getBossStaggerCount()
        );

        int clearXp = readDifficultyInt(data, inst.getDifficulty(), "clear_xp", 2200);
        String completionLootId = readDifficultyStr(data, inst.getDifficulty(), "completion_loot_table_id", enc.lootTableId);

        List<ServerPlayer> onlineMembers = new ArrayList<>();
        for (UUID uid : inst.getMemberUuids()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(uid);
            if (sp != null) {
                onlineMembers.add(sp);
            }
        }

        // Personal independent boss loot + daily double + grade gold bonus
        Map<UUID, PersonalLootManager.PlayerLootSummary> lootSummaries =
            PersonalLootManager.getInstance().distributePersonalLoot(
                level, boss.getUUID(), boss.getX(), boss.getY(), boss.getZ(),
                completionLootId, enc.bossLevel, onlineMembers, true, grade.bonusGoldMult()
            );

        List<S2C_DungeonResultPacket.MemberReport> reports = new ArrayList<>();
        for (DungeonInstance.MemberTelemetry t : inst.getAllTelemetry()) {
            reports.add(new S2C_DungeonResultPacket.MemberReport(
                t.playerName, t.branchId, t.damageDealt, t.damageTaken, t.healingDone, t.perfectDodges, t.deaths
            ));
        }

        long currentWeek = nowTick / TICKS_PER_WEEK;
        PlayerProfileRepository repo = RpgCombatManager.getInstance().getProfileRepository();

        for (ServerPlayer member : onlineMembers) {
            String bonusKey = member.getUUID() + ":" + inst.getDungeonId() + ":" + inst.getDifficulty();
            boolean firstClear = this.firstClearCompleted.add(bonusKey);
            Long prevWeek = this.lastWeeklyBonusWeek.put(bonusKey, currentWeek);
            boolean weeklyBonus = (prevWeek == null || prevWeek < currentWeek);

            // First-clear & weekly bonus extra pity tokens + gold
            int bonusTokens = (firstClear ? 5 : 0) + (weeklyBonus ? 3 : 0);
            long bonusGold = (firstClear ? 500L : 0L) + (weeklyBonus ? 300L : 0L);

            PersonalLootManager.PlayerLootSummary sum = lootSummaries.get(member.getUUID());
            String pityId = sum != null && !sum.pityTokenId().isBlank()
                ? sum.pityTokenId()
                : ("taixu_sword_tomb".equals(inst.getDungeonId()) ? "token_taixu_token" : "token_ashen_crest");

            if (bonusTokens > 0 || bonusGold > 0L) {
                PlayerRpgProfile profile = repo.load(member);
                int addAshen = "token_ashen_crest".equals(pityId) ? bonusTokens : 0;
                int addTaixu = "token_taixu_token".equals(pityId) ? bonusTokens : 0;
                PlayerRpgProfile.Basics nextBasics = new PlayerRpgProfile.Basics(
                    profile.basics().level(),
                    profile.basics().xp(),
                    profile.basics().gold() + bonusGold,
                    profile.basics().ashenCrests() + addAshen,
                    profile.basics().taixuTokens() + addTaixu,
                    profile.basics().dailyDoubleUsed(),
                    profile.basics().lastDailyResetEpochDay()
                );
                repo.save(member, new PlayerRpgProfile(
                    nextBasics, profile.classProgress(), profile.flaskProgress(),
                    profile.equipmentExtras(), profile.questState()
                ));
                RpgCombatManager.getInstance().rebuildAndSyncProfile(member);
            }

            // Fire external callbacks (M4 QuestManager COMPLETE_DUNGEON + M2 XP leveling)
            M3ModuleRegistrar.fireDungeonCleared(member, inst.getDungeonId(), inst.getDifficulty(), grade.grade());
            M3ModuleRegistrar.fireGrantXp(member, clearXp);

            long totalGold = (sum != null ? sum.goldAwarded() : 0L) + bonusGold;
            int totalTokens = (sum != null ? sum.pityTokensAwarded() : 0) + bonusTokens;
            int dailyRem = sum != null ? sum.dailyDoubleRemaining() : 0;

            RpgNetwork.sendToPlayer(member, new S2C_DungeonResultPacket(
                inst.getDungeonId(),
                inst.getDifficulty(),
                true,
                grade.grade(),
                clearTicks,
                inst.getTotalDeaths(),
                inst.getBossStaggerCount(),
                grade.bonusGoldMult(),
                totalGold,
                clearXp,
                totalTokens,
                pityId,
                firstClear,
                weeklyBonus,
                dailyRem,
                List.copyOf(reports)
            ));
        }
    }

    // ==================== Solo Fast Revive vs Multiplayer Downed Events ====================

    @SubscribeEvent
    public void onPlayerLethalBlowInDungeon(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        DungeonInstance inst = getInstanceForPlayer(player.getUUID()).orElse(null);
        if (inst == null || inst.getState() != DungeonInstance.State.IN_PROGRESS) {
            return;
        }
        ServerLevel poolLevel = player.level().getServer().getLevel(DUNGEON_POOL_KEY);
        if (poolLevel == null) {
            return;
        }
        long nowTick = poolLevel.getGameTime();
        event.setCanceled(true);
        inst.recordDeath(player.getUUID(), player.getGameProfile().name());

        if (inst.isSoloRun()) {
            // Solo mode: skip downed state! Fast revive at safe checkpoint while preserving Boss HP until out of revives!
            if (inst.consumeRevive()) {
                respawnMemberAtCheckpoint(player, poolLevel, inst);
                player.sendSystemMessage(Component.translatable(
                    "realmbridge.hud.dungeon_solo_revive", inst.getRemainingRevives()).withStyle(ChatFormatting.GOLD));
            } else {
                failInstance(player.level().getServer(), poolLevel, inst, nowTick, "复活次数已耗尽");
            }
        } else {
            // Multiplayer mode: enter 30s Downed state for ally rescue
            player.setHealth(2.0F);
            inst.markDowned(player.getUUID(), nowTick + DungeonInstance.MULTIPLAYER_DOWNED_DURATION_TICKS);
            player.sendSystemMessage(Component.translatableWithFallback(
                "realmbridge.dungeon.msg.downed_30s",
                "【星澜秘境】你已重伤倒地（30 秒）！队友靠近右键即可免费将你拉起。"
            ).withStyle(ChatFormatting.RED));
            checkWipeCondition(player.level().getServer(), poolLevel, inst, nowTick);
        }
    }

    @SubscribeEvent
    public void onTelemetryDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer victim) {
            getInstanceForPlayer(victim.getUUID()).ifPresent(inst ->
                inst.getOrCreateTelemetry(victim.getUUID(), victim.getGameProfile().name())
                    .damageTaken += event.getOriginalDamage() * 10.0);
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            getInstanceForPlayer(attacker.getUUID()).ifPresent(inst ->
                inst.getOrCreateTelemetry(attacker.getUUID(), attacker.getGameProfile().name())
                    .damageDealt += event.getOriginalDamage() * 10.0);
        }
    }

    @SubscribeEvent
    public void onRightClickDownedAlly(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer rescuer && event.getTarget() instanceof ServerPlayer target) {
            if (tryRescueDownedAlly(rescuer, target.getUUID())) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onRightClickDungeonMechanic(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!isPlayerInDungeon(player.getUUID())) {
            return;
        }
        var state = event.getLevel().getBlockState(event.getPos());
        if (state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.CAMPFIRE)) {
            tryInteractMechanic(player);
        }
    }

    @SubscribeEvent
    public void onPlayerDisconnect(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        getInstanceForPlayer(player.getUUID()).ifPresent(inst -> {
            long nowTick = player.level().getServer().overworld().getGameTime();
            inst.markDisconnected(player.getUUID(), nowTick);
        });
    }

    @SubscribeEvent
    public void onPlayerReconnect(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Optional<DungeonInstance> opt = getInstanceForPlayer(player.getUUID());
        if (opt.isEmpty()) {
            return;
        }
        DungeonInstance inst = opt.get();
        inst.clearDisconnected(player.getUUID());
        ServerLevel poolLevel = player.level().getServer().getLevel(DUNGEON_POOL_KEY);
        if (poolLevel != null && inst.getState() == DungeonInstance.State.IN_PROGRESS) {
            RpgWorldModels.DungeonData data = RpgDataManager.getCurrent().dungeons().get(inst.getDungeonId());
            double[] cp = resolveCheckpointWorldPos(data, inst, inst.getUnlockedCheckpointIndex());
            teleportToPoolPos(player, poolLevel, cp[0], cp[1], cp[2], 0.0F);
            player.sendSystemMessage(Component.translatableWithFallback(
                "realmbridge.dungeon.msg.reconnected",
                "【星澜秘境】已重连至当前副本检查点，请继续战斗！"
            ).withStyle(ChatFormatting.AQUA));
        } else {
            leaveDungeon(player);
        }
    }

    // ==================== Internal Helpers ====================

    private void checkWipeCondition(MinecraftServer server, ServerLevel poolLevel, DungeonInstance inst, long nowTick) {
        int aliveStanding = 0;
        for (UUID uid : inst.getMemberUuids()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(uid);
            if (sp != null && sp.isAlive() && !inst.isPlayerDowned(uid)) {
                aliveStanding++;
            }
        }
        if (aliveStanding == 0 && inst.getRemainingRevives() <= 0) {
            failInstance(server, poolLevel, inst, nowTick, "全队阵亡且无剩余复活次数");
        }
    }

    private void failInstance(MinecraftServer server, ServerLevel poolLevel, DungeonInstance inst, long nowTick, String reason) {
        clearPendingHazards(inst.getInstanceId());
        inst.setState(DungeonInstance.State.FAILED);
        inst.setCloseAtTick(nowTick + DungeonInstance.AUTO_RETURN_DELAY_TICKS);
        if (inst.getActiveBossUuid() != null) {
            BossFightController.getInstance().resetEncounter(poolLevel, inst.getActiveBossUuid(), nowTick);
        }
        List<S2C_DungeonResultPacket.MemberReport> reports = new ArrayList<>();
        for (DungeonInstance.MemberTelemetry t : inst.getAllTelemetry()) {
            reports.add(new S2C_DungeonResultPacket.MemberReport(
                t.playerName, t.branchId, t.damageDealt, t.damageTaken, t.healingDone, t.perfectDodges, t.deaths
            ));
        }
        int elapsed = (int) Math.max(0L, nowTick - inst.getStartTick());
        for (UUID uid : inst.getMemberUuids()) {
            ServerPlayer member = server.getPlayerList().getPlayer(uid);
            if (member != null) {
                refillPlayerCombatAndFlasks(member);
                member.sendSystemMessage(Component.translatableWithFallback(
                    "realmbridge.dungeon.msg.challenge_failed",
                    "【星澜秘境】副本挑战失败（%s）！按 O 键可选择「检查点重开」或「离开副本」。",
                    reason
                ).withStyle(ChatFormatting.RED));
                RpgNetwork.sendToPlayer(member, new S2C_DungeonResultPacket(
                    inst.getDungeonId(), inst.getDifficulty(), false, "F",
                    elapsed, inst.getTotalDeaths(), inst.getBossStaggerCount(),
                    1.0, 0L, 0, 0, "", false, false, 0, List.copyOf(reports)
                ));
            }
        }
    }

    private void respawnMemberAtCheckpoint(ServerPlayer player, ServerLevel poolLevel, DungeonInstance inst) {
        inst.clearDowned(player.getUUID());
        refillPlayerCombatAndFlasks(player);
        player.removeEffect(MobEffects.SLOWNESS);
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, DungeonInstance.SOLO_RESPAWN_INVULN_TICKS, 4));
        RpgWorldModels.DungeonData data = RpgDataManager.getCurrent().dungeons().get(inst.getDungeonId());
        double[] cp = resolveCheckpointWorldPos(data, inst, inst.getUnlockedCheckpointIndex());
        teleportToPoolPos(player, poolLevel, cp[0], cp[1], cp[2], 0.0F);
    }

    private void evacuateAndRecycle(MinecraftServer server, DungeonInstance inst) {
        for (UUID uid : List.copyOf(inst.getMemberUuids())) {
            this.instanceIdByPlayer.remove(uid);
            ServerPlayer sp = server.getPlayerList().getPlayer(uid);
            if (sp != null) {
                teleportBackToReturn(sp, inst.getReturnLocation(uid));
            }
        }
        scheduleCleanupAndRecycle(server, inst);
    }

    private void scheduleCleanupAndRecycle(MinecraftServer server, DungeonInstance inst) {
        if (inst.getState() == DungeonInstance.State.CLOSING) {
            return;
        }
        inst.setState(DungeonInstance.State.CLOSING);
        clearPendingHazards(inst.getInstanceId());
        this.instancesById.remove(inst.getInstanceId());

        ServerLevel poolLevel = server.getLevel(DUNGEON_POOL_KEY);
        if (poolLevel != null) {
            discardActiveRoomStele(poolLevel, inst.getInstanceId());
            for (UUID mobId : inst.getActiveWaveMobs()) {
                Entity e = poolLevel.getEntity(mobId);
                if (e != null) {
                    e.discard();
                }
            }
            inst.getActiveWaveMobs().clear();
            if (inst.getActiveBossUuid() != null) {
                BossFightController.getInstance().discardEncounter(poolLevel, inst.getActiveBossUuid());
            }
            // Discard any stray dropped ItemEntities inside the slot arena envelope so recycled slots stay spotless
            AABB slotArenaBounds = new AABB(
                inst.getOriginX() + 90.0, 56.0, inst.getOriginZ() + 10.0,
                inst.getOriginX() + 166.0, 104.0, inst.getOriginZ() + 252.0
            );
            for (ItemEntity strayItem : poolLevel.getEntitiesOfClass(ItemEntity.class, slotArenaBounds)) {
                strayItem.discard();
            }
            this.slotAllocator.markResetting(inst.getSlot().slotId());
            this.activeResetTasks.add(new SlotResetTask(
                inst.getSlot().slotId(),
                DungeonArenaBuilder.createClearJob(inst.getDungeonId(), inst.getOriginX(), inst.getOriginZ())
            ));
        } else {
            this.activeRoomSteles.remove(inst.getInstanceId());
            this.slotAllocator.releaseSlot(inst.getSlot().slotId());
        }
    }

    private void spawnTaixuRoom2Stele(ServerLevel poolLevel, DungeonInstance inst, long nowTick) {
        discardActiveRoomStele(poolLevel, inst.getInstanceId());
        TaixuSteleEntity stele = RpgEntities.PROP_TAIXU_STELE.get().create(poolLevel, EntitySpawnReason.EVENT);
        if (stele == null) {
            return;
        }
        double sx = inst.getOriginX() + 128.5;
        double sy = 72.0;
        double sz = inst.getOriginZ() + 134.5;
        stele.snapTo(sx, sy, sz, 0.0F, 0.0F);
        stele.triggerPulse(nowTick, 80);
        poolLevel.addFreshEntity(stele);
        this.activeRoomSteles.put(inst.getInstanceId(), stele.getUUID());
    }

    private void pulseActiveRoomStele(ServerLevel poolLevel, String instanceId, long nowTick, int durationTicks) {
        UUID steleId = this.activeRoomSteles.get(instanceId);
        if (steleId == null) {
            return;
        }
        Entity ent = poolLevel.getEntity(steleId);
        if (ent instanceof TaixuSteleEntity stele && stele.isAlive()) {
            stele.triggerPulse(nowTick, durationTicks);
        }
    }

    private void discardActiveRoomStele(ServerLevel poolLevel, String instanceId) {
        UUID steleId = this.activeRoomSteles.remove(instanceId);
        if (steleId != null && poolLevel != null) {
            Entity ent = poolLevel.getEntity(steleId);
            if (ent != null) {
                ent.discard();
            }
        }
    }

    private static Component difficultyLabel(String difficulty) {
        return "hard".equalsIgnoreCase(difficulty)
            ? Component.translatableWithFallback("realmbridge.dungeon.difficulty.hard", "困难").withStyle(ChatFormatting.RED)
            : Component.translatableWithFallback("realmbridge.dungeon.difficulty.normal", "普通").withStyle(ChatFormatting.GREEN);
    }

    private static void refillPlayerCombatAndFlasks(ServerPlayer player) {
        RpgStatContainer stats = RpgCombatManager.getInstance().getOrCreateStats(player);
        PlayerCombatState combat = RpgCombatManager.getInstance().getOrCreateCombatState(player);
        combat.refillAll(stats);
        player.setHealth(player.getMaxHealth());
        PlayerProfileRepository repo = RpgCombatManager.getInstance().getProfileRepository();
        repo.save(player, repo.load(player).withRefilledFlasks());
        RpgCombatManager.getInstance().rebuildAndSyncProfile(player);
    }

    private static void teleportToPoolPos(ServerPlayer player, ServerLevel poolLevel, double x, double y, double z, float yaw) {
        player.teleport(new TeleportTransition(
            poolLevel, new Vec3(x, y, z), Vec3.ZERO, yaw, 0.0F, TeleportTransition.DO_NOTHING
        ));
    }

    private static void teleportBackToReturn(ServerPlayer player, DungeonInstance.ReturnLocation ret) {
        MinecraftServer server = player.level().getServer();
        ServerLevel dest = ret != null ? server.getLevel(ret.dimension()) : server.overworld();
        if (dest == null) {
            dest = server.overworld();
        }
        Vec3 pos = ret != null ? new Vec3(ret.x(), ret.y(), ret.z()) : new Vec3(0.5, 65.0, 0.5);
        float yaw = ret != null ? ret.yaw() : 0.0F;
        float pitch = ret != null ? ret.pitch() : 0.0F;
        player.teleport(new TeleportTransition(dest, pos, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
    }

    private static double[] resolveCheckpointWorldPos(
        RpgWorldModels.DungeonData data,
        DungeonInstance inst,
        int checkpointIndex
    ) {
        if (data != null && data.rawJson() != null
            && data.rawJson().has("checkpoints")
            && data.rawJson().get("checkpoints").isJsonArray()) {
            JsonArray arr = data.rawJson().getAsJsonArray("checkpoints");
            int idx = Math.max(0, Math.min(checkpointIndex, arr.size() - 1));
            if (idx >= 0 && idx < arr.size() && arr.get(idx).isJsonObject()) {
                double[] off = readOffset(arr.get(idx).getAsJsonObject(), "offset", 128, 64, 20);
                return new double[]{inst.getOriginX() + off[0], off[1] + 0.2, inst.getOriginZ() + off[2]};
            }
        }
        return new double[]{inst.getOriginX() + 128.5, 64.5, inst.getOriginZ() + 20.5};
    }

    private static String resolveRoomGate(JsonObject room) {
        if (room != null && room.has("mechanics") && room.get("mechanics").isJsonArray()) {
            for (JsonElement el : room.getAsJsonArray("mechanics")) {
                if (el.isJsonObject()) {
                    JsonObject m = el.getAsJsonObject();
                    if (m.has("unlocks_gate") && !m.get("unlocks_gate").isJsonNull()) {
                        return m.get("unlocks_gate").getAsString();
                    }
                }
            }
        }
        return "gate_boss";
    }

    private static int readDifficultyInt(RpgWorldModels.DungeonData data, String diff, String field, int fallback) {
        if (data != null && data.rawJson() != null && data.rawJson().has("difficulties")) {
            JsonObject diffs = data.rawJson().getAsJsonObject("difficulties");
            if (diffs.has(diff) && diffs.get(diff).isJsonObject()) {
                JsonObject d = diffs.getAsJsonObject(diff);
                if (d.has(field) && d.get(field).isJsonPrimitive()) {
                    return d.get(field).getAsInt();
                }
            }
        }
        return fallback;
    }

    private static String readDifficultyStr(RpgWorldModels.DungeonData data, String diff, String field, String fallback) {
        if (data != null && data.rawJson() != null && data.rawJson().has("difficulties")) {
            JsonObject diffs = data.rawJson().getAsJsonObject("difficulties");
            if (diffs.has(diff) && diffs.get(diff).isJsonObject()) {
                JsonObject d = diffs.getAsJsonObject(diff);
                if (d.has(field) && d.get(field).isJsonPrimitive()) {
                    return d.get(field).getAsString();
                }
            }
        }
        return fallback;
    }

    private static double[] readOffset(JsonObject obj, String field, double fx, double fy, double fz) {
        if (obj != null && obj.has(field) && obj.get(field).isJsonArray()) {
            JsonArray arr = obj.getAsJsonArray(field);
            if (arr.size() >= 3) {
                return new double[]{arr.get(0).getAsDouble(), arr.get(1).getAsDouble(), arr.get(2).getAsDouble()};
            }
        }
        return new double[]{fx, fy, fz};
    }
}
