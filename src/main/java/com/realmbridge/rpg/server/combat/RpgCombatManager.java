package com.realmbridge.rpg.server.combat;

import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgElement;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.entity.BossAlkasEntity;
import com.realmbridge.rpg.common.entity.BossMingyanEntity;
import com.realmbridge.rpg.common.entity.BossXuanxiaoEntity;
import com.realmbridge.rpg.common.entity.mob.RpgMobEntity;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.math.TelegraphGeometry;
import com.realmbridge.rpg.common.network.C2S_BasicAttackPacket;
import com.realmbridge.rpg.common.network.C2S_CastSkillPacket;
import com.realmbridge.rpg.common.network.C2S_DodgePacket;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.network.S2C_SyncPlayerProfilePacket;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.clazz.M2ModuleRegistrar;
import com.realmbridge.rpg.server.mob.BossFightController;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.AttachmentPlayerProfileRepository;
import com.realmbridge.rpg.server.storage.PlayerProfileRepository;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import com.realmbridge.rpg.server.world.M4ModuleRegistrar;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Server-authoritative M1 Action Combat kernel orchestrating stats, World-Tick timers,
 * 3-step basic combos, skills, dodge I-Frames, Perfect Dodge, healing flask, and Solo Stance.
 */
public final class RpgCombatManager {
    private static final int COMBAT_SYNC_INTERVAL_TICKS = 4;
    private static final int SOLO_CHECK_INTERVAL_TICKS = 10;

    private static final RpgCombatManager INSTANCE = new RpgCombatManager(AttachmentPlayerProfileRepository.getInstance());

    private final PlayerProfileRepository profileRepository;
    private final Map<UUID, RpgStatContainer> statContainers = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerCombatState> combatStates = new ConcurrentHashMap<>();

    public RpgCombatManager(PlayerProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    public static RpgCombatManager getInstance() {
        return INSTANCE;
    }

    public PlayerProfileRepository getProfileRepository() {
        return this.profileRepository;
    }

    public RpgStatContainer getOrCreateStats(ServerPlayer player) {
        return this.statContainers.computeIfAbsent(player.getUUID(), id -> {
            RpgStatContainer container = new RpgStatContainer();
            rebuildStats(player, container, true);
            return container;
        });
    }

    public PlayerCombatState getOrCreateCombatState(ServerPlayer player) {
        RpgStatContainer stats = getOrCreateStats(player);
        return this.combatStates.computeIfAbsent(player.getUUID(), id -> new PlayerCombatState(stats));
    }

    public void rebuildAndSyncProfile(ServerPlayer player) {
        RpgStatContainer stats = getOrCreateStats(player);
        PlayerCombatState combat = getOrCreateCombatState(player);
        rebuildStats(player, stats, combat.isSoloStanceActive());
        syncVanillaHealthRatio(player, combat, stats);

        PlayerRpgProfile profile = this.profileRepository.load(player);
        RpgNetwork.sendToPlayer(player, new S2C_SyncPlayerProfilePacket(profile, stats.toSnapshotMap()));
        if (player.level() instanceof ServerLevel serverLevel) {
            RpgNetwork.sendToPlayer(player, combat.toSyncPacket(serverLevel.getGameTime(), stats, profile));
        }
    }

    private void rebuildStats(ServerPlayer player, RpgStatContainer container, boolean soloStanceActive) {
        PlayerRpgProfile profile = this.profileRepository.load(player);
        List<ItemStack> equipped = collectTenSlotEquipment(player, profile);
        container.rebuildFromProfile(profile, RpgDataManager.getCurrent(), equipped, soloStanceActive);
    }

    public List<ItemStack> collectTenSlotEquipment(ServerPlayer player, PlayerRpgProfile profile) {
        List<ItemStack> items = new ArrayList<>(10);
        items.add(player.getItemBySlot(EquipmentSlot.HEAD));
        items.add(player.getItemBySlot(EquipmentSlot.CHEST));
        items.add(player.getItemBySlot(EquipmentSlot.LEGS));
        items.add(player.getItemBySlot(EquipmentSlot.FEET));
        items.add(player.getItemBySlot(EquipmentSlot.MAINHAND));
        items.add(player.getItemBySlot(EquipmentSlot.OFFHAND));
        items.addAll(profile.equipmentExtras().accessorySlots());
        return items;
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            rebuildAndSyncProfile(player);
        }
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RpgStatContainer stats = getOrCreateStats(player);
            PlayerCombatState combat = getOrCreateCombatState(player);
            combat.refillAll(stats);
            PlayerRpgProfile profile = this.profileRepository.load(player).withRefilledFlasks();
            this.profileRepository.save(player, profile);
            rebuildAndSyncProfile(player);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID uuid = player.getUUID();
            this.statContainers.remove(uuid);
            this.combatStates.remove(uuid);
            if (this.profileRepository instanceof AttachmentPlayerProfileRepository attachmentRepo) {
                attachmentRepo.evict(uuid);
            }
        }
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
        PlayerRpgProfile profile = this.profileRepository.load(player);
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgStatContainer stats = getOrCreateStats(player);
        PlayerCombatState combat = getOrCreateCombatState(player);

        RpgClassData.ResourceDef resDef = resolveResourceDef(profile, registry);
        RpgClassData.SoloStanceDef soloDef = resolveSoloStanceDef(profile, registry);

        // Periodic Solo Stance detection (every 10 world ticks)
        if (nowTick % SOLO_CHECK_INTERVAL_TICKS == 0) {
            double radius = soloDef != null ? soloDef.detectRadiusBlocks() : SoloStanceDetector.DEFAULT_RADIUS_BLOCKS;
            boolean nextSolo = SoloStanceDetector.isSolo(player, radius);
            if (nextSolo != combat.isSoloStanceActive()) {
                combat.setSoloStanceActive(nextSolo);
                rebuildStats(player, stats, nextSolo);
                RpgNetwork.sendToPlayer(player, new S2C_SyncPlayerProfilePacket(profile, stats.toSnapshotMap()));
            }
        }

        combat.tick(nowTick, stats, resDef);

        // Periodic combat HUD state sync
        if (nowTick % COMBAT_SYNC_INTERVAL_TICKS == 0) {
            RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, profile));
        }
    }

    @SubscribeEvent
    public void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }

        long nowTick = level.getGameTime();
        PlayerRpgProfile profile = this.profileRepository.load(player);
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgStatContainer stats = getOrCreateStats(player);
        PlayerCombatState combat = getOrCreateCombatState(player);

        RpgClassData.ResourceDef resDef = resolveResourceDef(profile, registry);
        RpgClassData.SoloStanceDef soloDef = resolveSoloStanceDef(profile, registry);

        // 1. Check World-Tick Dodge I-Frame window FIRST (server authoritative)
        PlayerCombatState.EvadeResult evade = combat.tryEvadeIncomingAttack(nowTick, stats, resDef, soloDef);
        if (evade.evaded()) {
            event.setCanceled(true);
            S2C_CombatFeedbackPacket.FeedbackType fbType = evade.perfectDodge()
                ? S2C_CombatFeedbackPacket.FeedbackType.PERFECT_DODGE
                : S2C_CombatFeedbackPacket.FeedbackType.DODGE_IFRAME;
            String vfx = evade.perfectDodge() ? "vfx_perfect_dodge_flash" : "vfx_dodge_afterimage";
            RpgNetwork.sendToTrackingAndSelf(player, new S2C_CombatFeedbackPacket(
                fbType, player.getX(), player.getY() + 1.2, player.getZ(), 0.0F, "physical", vfx, player.getId()
            ));
            if (evade.perfectDodge()) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    RpgSoundEvents.COMBAT_PERFECT_DODGE.get(), SoundSource.PLAYERS, 1.0F, 1.1F);
                M4ModuleRegistrar.onActionTutorial(player, "perfect_dodge");
            }
            RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, profile));
            return;
        }

        // 2. Apply RPG defense & damage reduction to incoming damage
        double def = stats.getStat(RpgStatKey.PHYS_DEF);
        double defFactor = RpgDamageFormula.defenseFactor(def, 0.0, profile.level());
        double dmgRed = stats.getStat(RpgStatKey.DMG_REDUCTION);
        double rpgDamage = Math.max(1.0, event.getAmount() * 10.0 * defFactor * (1.0 - dmgRed));
        double hpLost = combat.applyDamage(rpgDamage, nowTick);

        // Map RPG HP loss ratio back onto vanilla HP so Minecraft death triggers at 0 RPG HP
        double maxHp = Math.max(1.0, stats.getStat(RpgStatKey.MAX_HP));
        float vanillaDamage = (float) ((hpLost / maxHp) * player.getMaxHealth());
        event.setAmount(Math.max(0.0F, vanillaDamage));
        RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, profile));
    }

    public void handleBasicAttack(ServerPlayer player, C2S_BasicAttackPacket packet) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive()) {
            return;
        }
        long nowTick = level.getGameTime();
        PlayerRpgProfile profile = this.profileRepository.load(player);
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgStatContainer stats = getOrCreateStats(player);
        PlayerCombatState combat = getOrCreateCombatState(player);

        RpgClassData.ResourceDef resDef = resolveResourceDef(profile, registry);
        RpgSkillData basicSkill = resolveBasicComboSkill(profile, registry, combat.getComboStep());

        PlayerCombatState.BasicAttackResult result = combat.tryBasicAttack(nowTick, stats, basicSkill, resDef);
        if (!result.accepted()) {
            return;
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            RpgSoundEvents.COMBAT_BASIC_SWING.get(), SoundSource.PLAYERS, 0.85F, 0.92F + result.hitNumber() * 0.08F);

        RpgSkillData.HitboxDef hitbox = basicSkill != null ? basicSkill.hitbox() : RpgSkillData.HitboxDef.DEFAULT_MELEE;
        RpgElement element = basicSkill != null ? basicSkill.element() : RpgElement.PHYSICAL;
        boolean magical = basicSkill != null && basicSkill.isMagical();
        String basicVfxId = (result.vfxId() != null && !result.vfxId().isBlank())
            ? result.vfxId()
            : "vfx_paladin_slash";

        executeAreaDamage(
            level, player, profile, stats, packet.aimYaw(), hitbox,
            result.damageMultiplier(), result.staggerDamage(), element, magical,
            basicVfxId, result.hitNumber()
        );
        if (result.hitNumber() == 3) {
            M4ModuleRegistrar.onActionTutorial(player, "basic_combo_3");
        }
        RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, profile));
    }

    public void handleCastSkill(ServerPlayer player, C2S_CastSkillPacket packet) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive()) {
            return;
        }
        // Delegate to M2 data-driven skill execution engine when available
        if (M2ModuleRegistrar.executeSkillHook(player, packet.slotIndex(), packet.aimYaw(), packet.aimPitch())) {
            return;
        }
        long nowTick = level.getGameTime();
        PlayerRpgProfile profile = this.profileRepository.load(player);
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgStatContainer stats = getOrCreateStats(player);
        PlayerCombatState combat = getOrCreateCombatState(player);

        RpgSkillData skill = resolveSlotSkill(profile, registry, packet.slotIndex());
        if (skill == null) {
            return;
        }
        PlayerCombatState.SkillCastResult cast = combat.tryCastSkill(nowTick, packet.slotIndex(), skill, stats);
        if (!cast.accepted()) {
            return;
        }

        if (skill.dashDistance() > 0.0) {
            applyHorizontalDash(player, packet.aimYaw(), skill.dashDistance());
        }

        if (skill.isHeal()) {
            double healBase = stats.getStat(RpgStatKey.MAGIC_ATK) * cast.healMultiplier() * stats.getStat(RpgStatKey.HEAL_POWER);
            double healed = combat.heal(healBase * stats.getStat(RpgStatKey.HEAL_RECEIVED), stats.getStat(RpgStatKey.MAX_HP));
            syncVanillaHealthRatio(player, combat, stats);
            RpgNetwork.sendToTrackingAndSelf(player, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.HEAL,
                player.getX(), player.getY() + 1.4, player.getZ(),
                (float) healed, skill.element().id(), skill.vfxId(), player.getId()
            ));

            // Solo Stance healer compensation: heals also damage nearby hostiles (docs/01 §1.4)
            RpgClassData.SoloStanceDef soloDef = resolveSoloStanceDef(profile, registry);
            if (combat.isSoloStanceActive() && soloDef != null && soloDef.healToDamageRatio() > 0.0) {
                executeAreaDamage(
                    level, player, profile, stats, packet.aimYaw(), skill.hitbox(),
                    cast.healMultiplier() * soloDef.healToDamageRatio(), cast.staggerDamage(),
                    skill.element(), true, "", 0
                );
            }
        }

        if (cast.damageMultiplier() > 0.0) {
            int castComboHint = (packet.slotIndex() == 4) ? 3 : 0;
            executeAreaDamage(
                level, player, profile, stats, packet.aimYaw(), skill.hitbox(),
                cast.damageMultiplier(), cast.staggerDamage(), skill.element(), skill.isMagical(),
                skill.vfxId(), castComboHint
            );
        } else if (!skill.vfxId().isBlank() && !skill.isHeal()) {
            RpgNetwork.sendToTrackingAndSelf(player, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                player.getX(), player.getY() + 1.15, player.getZ(),
                packet.slotIndex() == 4 ? 3.0F : 0.0F, skill.element().id(), skill.vfxId(), player.getId()
            ));
        }

        RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, profile));
    }

    public void handleDodge(ServerPlayer player, C2S_DodgePacket packet) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive()) {
            return;
        }
        long nowTick = level.getGameTime();
        PlayerRpgProfile profile = this.profileRepository.load(player);
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgStatContainer stats = getOrCreateStats(player);
        PlayerCombatState combat = getOrCreateCombatState(player);

        RpgSkillData dodgeSkill = registry.findSkill("common_dodge").orElse(null);
        PlayerCombatState.DodgeResult dodge = combat.tryDodge(nowTick, dodgeSkill);
        if (!dodge.accepted()) {
            return;
        }

        // Convert XZ movement intent into a crisp horizontal dodge impulse (~3.5..4.5 blocks)
        double dirX = packet.moveX();
        double dirZ = packet.moveZ();
        double len = Math.hypot(dirX, dirZ);
        if (len < 1.0e-3) {
            double[] fwd = TelegraphGeometry.forwardXZ(packet.yaw());
            dirX = fwd[0];
            dirZ = fwd[1];
        } else {
            dirX /= len;
            dirZ /= len;
        }
        double velocityScale = Math.max(0.75, Math.min(1.5, dodge.dashDistance() * 0.28));
        player.setDeltaMovement(dirX * velocityScale, Math.max(0.08, player.getDeltaMovement().y), dirZ * velocityScale);
        player.hurtMarked = true;

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            RpgSoundEvents.COMBAT_DODGE.get(), SoundSource.PLAYERS, 0.9F, 1.05F);
        RpgNetwork.sendToTrackingAndSelf(player, new S2C_CombatFeedbackPacket(
            S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
            player.getX(), player.getY() + 0.8, player.getZ(),
            0.0F, "physical", "vfx_dodge_afterimage", player.getId()
        ));
        RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, profile));
    }

    public void handleUseFlask(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive()) {
            return;
        }
        long nowTick = level.getGameTime();
        PlayerRpgProfile profile = this.profileRepository.load(player);
        RpgStatContainer stats = getOrCreateStats(player);
        PlayerCombatState combat = getOrCreateCombatState(player);

        PlayerCombatState.FlaskResult result = combat.tryUseFlask(nowTick, profile, stats);
        if (!result.accepted()) {
            return;
        }

        this.profileRepository.save(player, result.updatedProfile());
        syncVanillaHealthRatio(player, combat, stats);

        String vfxId = "eastern".equalsIgnoreCase(result.updatedProfile().flaskProgress().style())
            ? "vfx_healing_flask_east"
            : "vfx_healing_flask_west";

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            RpgSoundEvents.COMBAT_FLASK_USE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        M4ModuleRegistrar.onActionTutorial(player, "use_flask");
        RpgNetwork.sendToTrackingAndSelf(player, new S2C_CombatFeedbackPacket(
            S2C_CombatFeedbackPacket.FeedbackType.HEAL,
            player.getX(), player.getY() + 1.2, player.getZ(),
            (float) result.healAmount(), "light", vfxId, player.getId()
        ));
        RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, result.updatedProfile()));
    }

    private void executeAreaDamage(
        ServerLevel level,
        ServerPlayer attacker,
        PlayerRpgProfile profile,
        RpgStatContainer stats,
        float yaw,
        RpgSkillData.HitboxDef hitbox,
        double skillMultiplier,
        double staggerDamage,
        RpgElement element,
        boolean magical,
        String vfxId,
        int comboStepOrPower
    ) {
        // Always emit ONE player-origin VFX packet on cast/swing (even with 0 targets hit)
        // so slash arcs & bursts render at the player's live position and aim yaw.
        boolean emittedCastOriginVfx = false;
        if (vfxId != null && !vfxId.isBlank()) {
            RpgNetwork.sendToTrackingAndSelf(attacker, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                attacker.getX(), attacker.getY() + 1.15, attacker.getZ(),
                (float) comboStepOrPower, element.id(), vfxId, attacker.getId()
            ));
            emittedCastOriginVfx = true;
        }

        double radius = Math.max(2.0, Math.max(hitbox.range(), hitbox.radius()));
        AABB searchBox = attacker.getBoundingBox().inflate(radius + 1.0, 2.5, radius + 1.0);
        List<LivingEntity> candidates = level.getEntitiesOfClass(
            LivingEntity.class,
            searchBox,
            e -> e != attacker && e.isAlive() && !(e instanceof Player)
        );
        candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(attacker)));

        int hits = 0;
        int maxTargets = Math.max(1, hitbox.maxTargets());

        for (LivingEntity target : candidates) {
            if (hits >= maxTargets) {
                break;
            }
            if (!matchesHitbox(attacker, yaw, target, hitbox)) {
                continue;
            }

            boolean targetStaggered = isTargetStaggered(target);
            double targetDef = 25.0;
            int targetLevel = profile.level();
            if (target instanceof RpgMobEntity rpgMob) {
                targetDef = magical ? rpgMob.getRpgMagicDef() : rpgMob.getRpgPhysDef();
                targetLevel = rpgMob.getMobLevel();
            }
            boolean isCrit = attacker.getRandom().nextDouble() < stats.getStat(RpgStatKey.CRIT_RATE);
            double baseAtk = magical ? stats.getStat(RpgStatKey.MAGIC_ATK) : stats.getStat(RpgStatKey.PHYS_ATK);
            double pen = magical ? stats.getStat(RpgStatKey.MAGIC_PEN) : stats.getStat(RpgStatKey.PHYS_PEN);

            RpgDamageFormula.DamageResult dmg = RpgDamageFormula.calculateDamage(new RpgDamageFormula.DamageInput(
                baseAtk,
                skillMultiplier,
                targetDef,
                pen,
                profile.level(),
                targetLevel,
                stats.getElementalDamageBonus(element),
                0.0,
                isCrit,
                stats.getStat(RpgStatKey.CRIT_DMG),
                targetStaggered,
                0.0
            ));

            // Scale RPG damage onto vanilla entity HP (10 RPG dmg = 1 vanilla HP by default; bosses manage RPG HP directly)
            float vanillaAmount = (float) Math.max(1.0, dmg.finalDamage() / 10.0);
            target.hurtServer(level, level.damageSources().playerAttack(attacker), vanillaAmount);

            applyTargetStaggerDamage(level, target, staggerDamage, element, level.getGameTime());

            S2C_CombatFeedbackPacket.FeedbackType fbType = isCrit
                ? S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_CRIT
                : (magical
                    ? S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_MAGICAL
                    : S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_PHYSICAL);

            // Emit clean floating damage number without re-spawning duplicate slash ribbons on each enemy
            RpgNetwork.sendToTrackingAndSelf(target, new S2C_CombatFeedbackPacket(
                fbType,
                target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ(),
                (float) dmg.finalDamage(), element.id(), emittedCastOriginVfx ? "" : vfxId, target.getId()
            ));
            hits++;
        }
    }

    private static boolean isTargetStaggered(LivingEntity target) {
        if (target instanceof Mob mob) {
            var encOpt = BossFightController.getInstance().getEncounter(mob.getUUID());
            if (encOpt.isPresent()) {
                return encOpt.get().staggered;
            }
        }
        return (target instanceof BossAlkasEntity alkas && alkas.isStaggered())
            || (target instanceof BossMingyanEntity mingyan && mingyan.isStaggered())
            || (target instanceof BossXuanxiaoEntity xuanxiao && xuanxiao.isStaggered())
            || (target instanceof RpgMobEntity rpgMob && rpgMob.isStaggered());
    }

    private static void applyTargetStaggerDamage(
        ServerLevel level,
        LivingEntity target,
        double staggerDamage,
        RpgElement element,
        long nowTick
    ) {
        if (staggerDamage <= 0.0) {
            return;
        }
        // Route Boss stagger damage authoritatively through BossFightController when an encounter is active
        if (target instanceof Mob mob) {
            var encOpt = BossFightController.getInstance().getEncounter(mob.getUUID());
            if (encOpt.isPresent()) {
                BossFightController.getInstance().applyBossStaggerDamage(level, encOpt.get(), mob, staggerDamage, nowTick);
                return;
            }
        }
        if (target instanceof BossAlkasEntity alkas) {
            boolean broke = alkas.applyStaggerDamage(staggerDamage, nowTick);
            if (broke) {
                RpgNetwork.sendToTrackingAndSelf(alkas, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.STAGGER_BREAK,
                    alkas.getX(), alkas.getY() + 2.5, alkas.getZ(),
                    (float) staggerDamage, element.id(), "vfx_stagger_break", alkas.getId()
                ));
            }
        } else if (target instanceof BossMingyanEntity mingyan) {
            boolean broke = mingyan.applyStaggerDamage(staggerDamage, nowTick);
            if (broke) {
                RpgNetwork.sendToTrackingAndSelf(mingyan, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.STAGGER_BREAK,
                    mingyan.getX(), mingyan.getY() + 3.0, mingyan.getZ(),
                    (float) staggerDamage, element.id(), "vfx_stagger_break", mingyan.getId()
                ));
            }
        } else if (target instanceof BossXuanxiaoEntity xuanxiao) {
            boolean broke = xuanxiao.applyStaggerDamage(staggerDamage, nowTick);
            if (broke) {
                RpgNetwork.sendToTrackingAndSelf(xuanxiao, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.STAGGER_BREAK,
                    xuanxiao.getX(), xuanxiao.getY() + 2.8, xuanxiao.getZ(),
                    (float) staggerDamage, element.id(), "vfx_stagger_break", xuanxiao.getId()
                ));
            }
        } else if (target instanceof RpgMobEntity rpgMob) {
            rpgMob.applyStaggerDamage(staggerDamage, nowTick);
        }
    }

    private static boolean matchesHitbox(ServerPlayer attacker, float yaw, LivingEntity target, RpgSkillData.HitboxDef hb) {
        double ox = attacker.getX();
        double oz = attacker.getZ();
        double tx = target.getX();
        double tz = target.getZ();
        return switch (hb.shape().toLowerCase()) {
            case "circle", "self", "targeted_circle" ->
                TelegraphGeometry.isInCircle(ox, oz, tx, tz, Math.max(1.5, hb.radius()));
            case "ring" ->
                TelegraphGeometry.isInRing(ox, oz, tx, tz, hb.innerRadius(), Math.max(2.0, hb.radius()));
            case "line" ->
                TelegraphGeometry.isInLine(ox, oz, yaw, tx, tz, Math.max(2.0, hb.range()), Math.max(1.5, hb.width()));
            default -> // cone / melee fallback
                TelegraphGeometry.isInCone(ox, oz, yaw, tx, tz, Math.max(2.5, hb.range()), hb.angleDeg() > 0.0 ? hb.angleDeg() : 110.0);
        };
    }

    private static void applyHorizontalDash(ServerPlayer player, float yaw, double distance) {
        double[] fwd = TelegraphGeometry.forwardXZ(yaw);
        double scale = Math.max(0.5, Math.min(2.0, distance * 0.25));
        Vec3 cur = player.getDeltaMovement();
        player.setDeltaMovement(fwd[0] * scale, Math.max(0.05, cur.y), fwd[1] * scale);
        player.hurtMarked = true;
    }

    private static void syncVanillaHealthRatio(ServerPlayer player, PlayerCombatState combat, RpgStatContainer stats) {
        double maxHp = Math.max(1.0, stats.getStat(RpgStatKey.MAX_HP));
        double ratio = Math.max(0.0, Math.min(1.0, combat.getCurrentHp() / maxHp));
        float targetVanilla = (float) Math.max(1.0, ratio * player.getMaxHealth());
        player.setHealth(Math.min(player.getMaxHealth(), targetVanilla));
    }

    private static RpgClassData.ResourceDef resolveResourceDef(PlayerRpgProfile profile, RpgDataRegistry registry) {
        return registry.findClass(profile.classProgress().branchId())
            .map(RpgClassData::resource)
            .orElse(RpgClassData.ResourceDef.DEFAULT);
    }

    private static RpgClassData.SoloStanceDef resolveSoloStanceDef(PlayerRpgProfile profile, RpgDataRegistry registry) {
        var spec = registry.findClass(profile.classProgress().specializationId());
        if (spec.isPresent() && spec.get().soloStance() != null) {
            return spec.get().soloStance();
        }
        return registry.findClass(profile.classProgress().branchId())
            .map(RpgClassData::soloStance)
            .orElse(RpgClassData.SoloStanceDef.DEFAULT);
    }

    private static RpgSkillData resolveBasicComboSkill(PlayerRpgProfile profile, RpgDataRegistry registry, int comboStep) {
        var branch = registry.findClass(profile.classProgress().branchId());
        if (branch.isEmpty()) {
            return null;
        }
        List<String> comboIds = branch.get().skills().basicCombo();
        if (comboIds.isEmpty()) {
            return null;
        }
        String skillId = comboIds.get(Math.min(comboStep, comboIds.size() - 1));
        return registry.findSkill(skillId).orElse(null);
    }

    private static RpgSkillData resolveSlotSkill(PlayerRpgProfile profile, RpgDataRegistry registry, int slotIndex) {
        var branch = registry.findClass(profile.classProgress().branchId());
        if (branch.isEmpty()) {
            return null;
        }
        String skillId = branch.get().skills().slotByIndex(slotIndex);
        return registry.findSkill(skillId).orElse(null);
    }
}
