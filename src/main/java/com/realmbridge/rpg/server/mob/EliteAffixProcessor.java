package com.realmbridge.rpg.server.mob;

import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.common.entity.mob.RpgM3Entities;
import com.realmbridge.rpg.common.entity.mob.RpgMobEntity;
import com.realmbridge.rpg.common.math.TelegraphGeometry;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.network.S2C_TelegraphSpawnPacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Runtime World-Tick processor for all 8 V1 datapack elite affixes (docs/03 §2.2 & data/rpg/mobs/affixes/*.json):
 * 1. {@code elite_blazing} (灼烧火圈)
 * 2. {@code elite_frostpulse} (玄冰脉冲)
 * 3. {@code elite_thunder_ring} (雷环 + 雷链)
 * 4. {@code elite_bastion} (金刚护盾 + 霸体)
 * 5. {@code elite_vampiric} (嗜血 + 低血加速)
 * 6. {@code elite_mirage_clone} (60% 血量分裂幻影)
 * 7. {@code elite_frenzy} (狂暴随时间叠层)
 * 8. {@code elite_snare_curse} (咒缚禁锢追踪圈)
 * Plus built-in compatibility handlers for {@code elite_thorns} (荆棘反伤) and {@code elite_void_pull} (虚空拉扯).
 * All timers strictly use {@code ServerLevel.getGameTime()}.
 */
public final class EliteAffixProcessor {
    private static final AtomicInteger TELEGRAPH_ID_SEQ = new AtomicInteger(30_000);

    public record PendingAffixEffect(
        String affixId,
        String shape,
        double originX,
        double originY,
        double originZ,
        double radius,
        double innerRadius,
        double dmgMult,
        int extraDurationTicks,
        long resolveTick,
        int trackingEntityId,
        long lockTick
    ) {}

    public record BurningPool(
        double x,
        double y,
        double z,
        double radius,
        double tickDamage,
        long expireTick,
        long nextPulseTick
    ) {}

    public static final class AffixRuntimeState {
        private final Map<String, Long> nextTriggerTick = new HashMap<>();
        private final List<PendingAffixEffect> pendingEffects = new ArrayList<>();
        private final List<BurningPool> activePools = new ArrayList<>();
        private boolean mirageTriggered = false;
        private int frenzyStacks = 0;
        private long bastionExpireTick = 0L;
        private long lastThornsReflectTick = 0L;

        public void reset() {
            this.nextTriggerTick.clear();
            this.pendingEffects.clear();
            this.activePools.clear();
            this.mirageTriggered = false;
            this.frenzyStacks = 0;
            this.bastionExpireTick = 0L;
            this.lastThornsReflectTick = 0L;
        }

        public int getFrenzyStacks() {
            return this.frenzyStacks;
        }

        public boolean hasActiveBastion(long nowTick) {
            return nowTick < this.bastionExpireTick;
        }

        public boolean isMirageTriggered() {
            return this.mirageTriggered;
        }
    }

    private EliteAffixProcessor() {}

    /**
     * Advances all active elite affixes on {@code mob} for the current World Tick.
     */
    public static void tickMobAffixes(ServerLevel level, RpgMobEntity mob, AffixRuntimeState state, long nowTick) {
        List<String> affixes = mob.getAffixIdList();
        if (affixes.isEmpty() || !mob.isAlive() || mob.isLeashing()) {
            return;
        }

        // Expire bastion shield when timer lapses
        if (state.bastionExpireTick > 0L && nowTick >= state.bastionExpireTick) {
            state.bastionExpireTick = 0L;
            mob.setRpgShield(0.0F);
        }

        // Resolve any armed delayed telegraphs
        tickPendingEffects(level, mob, state, nowTick);
        // Tick persistent fire pools from elite_blazing
        tickBurningPools(level, mob, state, nowTick);

        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || mob.isStaggered()) {
            return;
        }

        Map<String, RpgWorldModels.EliteAffixData> defs = RpgDataManager.getCurrent().mobAffixes();
        for (String affixId : affixes) {
            RpgWorldModels.EliteAffixData def = defs.get(affixId);
            switch (affixId) {
                case "elite_blazing" -> tickBlazing(level, mob, target, def, state, nowTick);
                case "elite_frostpulse" -> tickFrostPulse(level, mob, target, def, state, nowTick);
                case "elite_thunder_ring" -> tickThunderRing(level, mob, target, def, state, nowTick);
                case "elite_bastion" -> tickBastion(level, mob, def, state, nowTick);
                case "elite_frenzy" -> tickFrenzy(level, mob, def, state, nowTick);
                case "elite_snare_curse" -> tickSnareCurse(level, mob, target, def, state, nowTick);
                case "elite_void_pull" -> tickVoidPull(level, mob, target, def, state, nowTick);
                case "elite_mirage_clone" -> checkMirageThreshold(level, mob, def, state, nowTick);
                default -> {
                    // elite_vampiric and elite_thorns are event-driven (onHit / onDamaged)
                }
            }
        }
    }

    /**
     * Called when an elite mob lands an attack on a target.
     */
    public static void onMobDealDamage(
        ServerLevel level,
        RpgMobEntity mob,
        LivingEntity victim,
        double rpgDamageDealt,
        AffixRuntimeState state,
        long nowTick
    ) {
        List<String> affixes = mob.getAffixIdList();
        if (affixes.isEmpty() || rpgDamageDealt <= 0.0) {
            return;
        }
        Map<String, RpgWorldModels.EliteAffixData> defs = RpgDataManager.getCurrent().mobAffixes();

        if (affixes.contains("elite_blazing")) {
            victim.igniteForTicks(60);
        }

        if (affixes.contains("elite_vampiric")) {
            RpgWorldModels.EliteAffixData def = defs.get("elite_vampiric");
            double pct = paramDouble(def, "lifesteal_pct", 0.20);
            double heal = rpgDamageDealt * pct;
            if (heal > 0.0) {
                mob.healRpgHp((float) heal);
                RpgNetwork.sendToTrackingAndSelf(mob, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.HEAL,
                    mob.getX(), mob.getY() + mob.getBbHeight() * 0.8, mob.getZ(),
                    (float) heal, "dark", "vfx_elite_vampiric", mob.getId()
                ));
            }
        }
    }

    /**
     * Called when an elite mob receives damage from an attacker (handles thorns reflection & HP threshold triggers).
     */
    public static void onMobDamaged(
        ServerLevel level,
        RpgMobEntity mob,
        LivingEntity attacker,
        double rpgDamageTaken,
        AffixRuntimeState state,
        long nowTick
    ) {
        List<String> affixes = mob.getAffixIdList();
        if (affixes.isEmpty()) {
            return;
        }
        Map<String, RpgWorldModels.EliteAffixData> defs = RpgDataManager.getCurrent().mobAffixes();

        if (affixes.contains("elite_mirage_clone")) {
            checkMirageThreshold(level, mob, defs.get("elite_mirage_clone"), state, nowTick);
        }

        if (affixes.contains("elite_thorns") && attacker instanceof ServerPlayer player
            && nowTick - state.lastThornsReflectTick >= 20L
            && mob.distanceToSqr(player) <= 25.0) {
            state.lastThornsReflectTick = nowTick;
            float reflectVanilla = (float) Math.max(1.0, (rpgDamageTaken * 0.12) / 10.0);
            player.hurtServer(level, level.damageSources().thorns(mob), reflectVanilla);
            RpgNetwork.sendToTrackingAndSelf(player, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_PHYSICAL,
                player.getX(), player.getY() + 1.2, player.getZ(),
                (float) (rpgDamageTaken * 0.12), "nature", "vfx_elite_bastion", player.getId()
            ));
        }
    }

    /**
     * Returns additional attack-speed haste bonus granted by {@code elite_frenzy} and low-HP {@code elite_vampiric}.
     */
    public static double computeHasteBonus(RpgMobEntity mob, AffixRuntimeState state) {
        double bonus = 0.0;
        List<String> affixes = mob.getAffixIdList();
        if (affixes.contains("elite_frenzy") && state.frenzyStacks > 0) {
            bonus += state.frenzyStacks * 0.08;
        }
        if (affixes.contains("elite_vampiric") && mob.getRpgMaxHp() > 0.0F
            && (mob.getRpgHp() / mob.getRpgMaxHp()) <= 0.40F) {
            bonus += 0.25;
        }
        return bonus;
    }

    private static void tickBlazing(
        ServerLevel level,
        RpgMobEntity mob,
        LivingEntity target,
        RpgWorldModels.EliteAffixData def,
        AffixRuntimeState state,
        long nowTick
    ) {
        int interval = def != null && def.intervalTicks() > 0 ? def.intervalTicks() : 160;
        if (!isReady(state, "elite_blazing", nowTick, interval)) {
            return;
        }
        double radius = paramDouble(def, "radius", 3.5);
        int duration = telegraphDuration(def, 26);
        int poolDuration = (int) paramDouble(def, "pool_duration_ticks", 100);
        double dmgMult = paramDouble(def, "dmg_mult", 0.45);

        int tgId = TELEGRAPH_ID_SEQ.incrementAndGet();
        RpgNetwork.sendToPlayersNear(level, target.getX(), target.getY(), target.getZ(), 48.0,
            new S2C_TelegraphSpawnPacket(
                tgId, "circle", "western_rune", "normal",
                target.getX(), target.getY(), target.getZ(),
                0.0F, (float) radius, 0.0F, 0.0F, 0.0F, 360.0F,
                nowTick, duration, 0, -1
            ));
        state.pendingEffects.add(new PendingAffixEffect(
            "elite_blazing", "circle", target.getX(), target.getY(), target.getZ(),
            radius, 0.0, dmgMult, poolDuration, nowTick + duration, -1, nowTick + duration
        ));
    }

    private static void tickFrostPulse(
        ServerLevel level,
        RpgMobEntity mob,
        LivingEntity target,
        RpgWorldModels.EliteAffixData def,
        AffixRuntimeState state,
        long nowTick
    ) {
        int interval = def != null && def.intervalTicks() > 0 ? def.intervalTicks() : 180;
        if (!isReady(state, "elite_frostpulse", nowTick, interval)) {
            return;
        }
        double radius = paramDouble(def, "radius", 5.0);
        int duration = telegraphDuration(def, 24);
        int slowTicks = (int) paramDouble(def, "duration_ticks", 60);

        int tgId = TELEGRAPH_ID_SEQ.incrementAndGet();
        RpgNetwork.sendToPlayersNear(level, mob.getX(), mob.getY(), mob.getZ(), 48.0,
            new S2C_TelegraphSpawnPacket(
                tgId, "circle", "eastern_bagua", "normal",
                mob.getX(), mob.getY(), mob.getZ(),
                0.0F, (float) radius, 0.0F, 0.0F, 0.0F, 360.0F,
                nowTick, duration, 0, -1
            ));
        state.pendingEffects.add(new PendingAffixEffect(
            "elite_frostpulse", "circle", mob.getX(), mob.getY(), mob.getZ(),
            radius, 0.0, 0.85, slowTicks, nowTick + duration, -1, nowTick + duration
        ));
    }

    private static void tickThunderRing(
        ServerLevel level,
        RpgMobEntity mob,
        LivingEntity target,
        RpgWorldModels.EliteAffixData def,
        AffixRuntimeState state,
        long nowTick
    ) {
        int interval = def != null && def.intervalTicks() > 0 ? def.intervalTicks() : 180;
        if (!isReady(state, "elite_thunder_ring", nowTick, interval)) {
            return;
        }
        double inner = paramDouble(def, "inner_radius", 2.8);
        double outer = paramDouble(def, "outer_radius", 7.5);
        double dmgMult = paramDouble(def, "dmg_mult", 1.35);
        int duration = telegraphDuration(def, 28);

        int tgId = TELEGRAPH_ID_SEQ.incrementAndGet();
        RpgNetwork.sendToPlayersNear(level, mob.getX(), mob.getY(), mob.getZ(), 48.0,
            new S2C_TelegraphSpawnPacket(
                tgId, "ring", "western_rune", "high",
                mob.getX(), mob.getY(), mob.getZ(),
                0.0F, (float) outer, (float) inner, 0.0F, 0.0F, 360.0F,
                nowTick, duration, 0, -1
            ));
        state.pendingEffects.add(new PendingAffixEffect(
            "elite_thunder_ring", "ring", mob.getX(), mob.getY(), mob.getZ(),
            outer, inner, dmgMult, 0, nowTick + duration, -1, nowTick + duration
        ));
    }

    private static void tickBastion(
        ServerLevel level,
        RpgMobEntity mob,
        RpgWorldModels.EliteAffixData def,
        AffixRuntimeState state,
        long nowTick
    ) {
        int interval = def != null && def.intervalTicks() > 0 ? def.intervalTicks() : 280;
        if (!isReady(state, "elite_bastion", nowTick, interval)) {
            return;
        }
        double pct = paramDouble(def, "shield_hp_pct", 0.25);
        int duration = (int) paramDouble(def, "duration_ticks", 140);
        float shieldAmount = (float) Math.max(50.0, mob.getRpgMaxHp() * pct);
        mob.setRpgShield(shieldAmount);
        state.bastionExpireTick = nowTick + duration;

        RpgNetwork.sendToTrackingAndSelf(mob, new S2C_CombatFeedbackPacket(
            S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
            mob.getX(), mob.getY() + 1.2, mob.getZ(),
            shieldAmount, "light", "vfx_elite_bastion", mob.getId()
        ));
    }

    private static void tickFrenzy(
        ServerLevel level,
        RpgMobEntity mob,
        RpgWorldModels.EliteAffixData def,
        AffixRuntimeState state,
        long nowTick
    ) {
        int interval = def != null && def.intervalTicks() > 0 ? def.intervalTicks() : 100;
        int maxStacks = (int) paramDouble(def, "max_stacks", 5);
        if (state.frenzyStacks >= maxStacks || !isReady(state, "elite_frenzy", nowTick, interval)) {
            return;
        }
        state.frenzyStacks++;
        double speedPerStack = paramDouble(def, "speed_per_stack", 0.05);
        var moveAttr = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (moveAttr != null) {
            double base = mob.getBaseMoveSpeed();
            moveAttr.setBaseValue(base * (1.0 + state.frenzyStacks * speedPerStack));
        }
        RpgNetwork.sendToTrackingAndSelf(mob, new S2C_CombatFeedbackPacket(
            S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
            mob.getX(), mob.getY() + mob.getBbHeight(), mob.getZ(),
            state.frenzyStacks, "fire", "vfx_elite_frenzy", mob.getId()
        ));
    }

    private static void tickSnareCurse(
        ServerLevel level,
        RpgMobEntity mob,
        LivingEntity target,
        RpgWorldModels.EliteAffixData def,
        AffixRuntimeState state,
        long nowTick
    ) {
        int interval = def != null && def.intervalTicks() > 0 ? def.intervalTicks() : 200;
        if (!isReady(state, "elite_snare_curse", nowTick, interval)) {
            return;
        }
        double radius = paramDouble(def, "radius", 2.8);
        int rootTicks = (int) paramDouble(def, "root_duration_ticks", 50);
        int duration = telegraphDuration(def, 30);
        int lockBefore = 10;

        int tgId = TELEGRAPH_ID_SEQ.incrementAndGet();
        RpgNetwork.sendToPlayersNear(level, target.getX(), target.getY(), target.getZ(), 48.0,
            new S2C_TelegraphSpawnPacket(
                tgId, "tracking_circle", "eastern_bagua", "high",
                target.getX(), target.getY(), target.getZ(),
                0.0F, (float) radius, 0.0F, 0.0F, 0.0F, 360.0F,
                nowTick, duration, lockBefore, target.getId()
            ));
        state.pendingEffects.add(new PendingAffixEffect(
            "elite_snare_curse", "tracking_circle", target.getX(), target.getY(), target.getZ(),
            radius, 0.0, 0.75, rootTicks, nowTick + duration, target.getId(), nowTick + duration - lockBefore
        ));
    }

    private static void tickVoidPull(
        ServerLevel level,
        RpgMobEntity mob,
        LivingEntity target,
        RpgWorldModels.EliteAffixData def,
        AffixRuntimeState state,
        long nowTick
    ) {
        int interval = def != null && def.intervalTicks() > 0 ? def.intervalTicks() : 200;
        if (!isReady(state, "elite_void_pull", nowTick, interval)) {
            return;
        }
        double radius = paramDouble(def, "radius", 6.5);
        int duration = 26;
        int tgId = TELEGRAPH_ID_SEQ.incrementAndGet();
        RpgNetwork.sendToPlayersNear(level, mob.getX(), mob.getY(), mob.getZ(), 48.0,
            new S2C_TelegraphSpawnPacket(
                tgId, "circle", "hybrid_rift", "high",
                mob.getX(), mob.getY(), mob.getZ(),
                0.0F, (float) radius, 0.0F, 0.0F, 0.0F, 360.0F,
                nowTick, duration, 0, -1
            ));
        state.pendingEffects.add(new PendingAffixEffect(
            "elite_void_pull", "circle", mob.getX(), mob.getY(), mob.getZ(),
            radius, 0.0, 0.90, 0, nowTick + duration, -1, nowTick + duration
        ));
    }

    private static void checkMirageThreshold(
        ServerLevel level,
        RpgMobEntity mob,
        RpgWorldModels.EliteAffixData def,
        AffixRuntimeState state,
        long nowTick
    ) {
        if (state.mirageTriggered || mob.isMirageClone() || mob.getRpgMaxHp() <= 0.0F) {
            return;
        }
        double threshold = def != null && def.hpThreshold() > 0.0 ? def.hpThreshold() : 0.60;
        if ((mob.getRpgHp() / mob.getRpgMaxHp()) > threshold) {
            return;
        }
        state.mirageTriggered = true;

        int cloneCount = Math.max(1, Math.min(3, (int) paramDouble(def, "clone_count", 2)));
        double hpPct = paramDouble(def, "clone_hp_pct", 0.22);
        double atkPct = paramDouble(def, "clone_atk_pct", 0.45);

        RpgWorldModels.MobData mobData = RpgDataManager.getCurrent().mobEntities().get(mob.getMobId());
        for (int i = 0; i < cloneCount; i++) {
            RpgMobEntity clone = RpgM3Entities.RPG_MOB.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (clone == null) {
                continue;
            }
            double angle = (Math.PI * 2.0 * i) / cloneCount;
            double sx = mob.getX() + Math.cos(angle) * 2.5;
            double sz = mob.getZ() + Math.sin(angle) * 2.5;
            clone.snapTo(sx, mob.getY(), sz, mob.getYRot(), 0.0F);
            if (mobData != null) {
                clone.initializeFromData(mobData, mob.getMobLevel(), List.of(), hpPct, atkPct, 0.0, false);
            }
            clone.markAsMirageClone(nowTick + 300L);
            clone.setTarget(mob.getTarget());
            level.addFreshEntity(clone);
        }

        RpgNetwork.sendToTrackingAndSelf(mob, new S2C_CombatFeedbackPacket(
            S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
            mob.getX(), mob.getY() + 1.4, mob.getZ(),
            cloneCount, "dark", "vfx_elite_mirage_clone", mob.getId()
        ));
    }

    private static void tickPendingEffects(
        ServerLevel level,
        RpgMobEntity mob,
        AffixRuntimeState state,
        long nowTick
    ) {
        if (state.pendingEffects.isEmpty()) {
            return;
        }
        Iterator<PendingAffixEffect> it = state.pendingEffects.iterator();
        List<PendingAffixEffect> updated = new ArrayList<>();
        while (it.hasNext()) {
            PendingAffixEffect pending = it.next();
            // Update tracking target position before lockTick
            double ox = pending.originX();
            double oy = pending.originY();
            double oz = pending.originZ();
            if (pending.trackingEntityId() >= 0 && nowTick < pending.lockTick()) {
                var tracked = level.getEntity(pending.trackingEntityId());
                if (tracked != null && tracked.isAlive()) {
                    ox = tracked.getX();
                    oy = tracked.getY();
                    oz = tracked.getZ();
                    it.remove();
                    updated.add(new PendingAffixEffect(
                        pending.affixId(), pending.shape(), ox, oy, oz,
                        pending.radius(), pending.innerRadius(), pending.dmgMult(),
                        pending.extraDurationTicks(), pending.resolveTick(),
                        pending.trackingEntityId(), pending.lockTick()
                    ));
                    continue;
                }
            }

            if (nowTick < pending.resolveTick()) {
                continue;
            }
            it.remove();
            detonateAffixEffect(level, mob, pending, state, nowTick);
        }
        state.pendingEffects.addAll(updated);
    }

    private static void detonateAffixEffect(
        ServerLevel level,
        RpgMobEntity mob,
        PendingAffixEffect eff,
        AffixRuntimeState state,
        long nowTick
    ) {
        double r = eff.radius();
        AABB box = new AABB(eff.originX() - r, eff.originY() - 2.0, eff.originZ() - r,
            eff.originX() + r, eff.originY() + 3.0, eff.originZ() + r);
        List<ServerPlayer> players = level.getEntitiesOfClass(ServerPlayer.class, box, p -> p.isAlive() && !p.isSpectator());
        double baseRpgAtk = mob.getRpgAttackPower();
        float vanillaDmg = (float) Math.max(1.5, (baseRpgAtk * eff.dmgMult()) / 10.0);

        switch (eff.affixId()) {
            case "elite_blazing" -> {
                for (ServerPlayer player : players) {
                    if (TelegraphGeometry.isInCircle(eff.originX(), eff.originZ(), player.getX(), player.getZ(), r)) {
                        player.hurtServer(level, level.damageSources().mobAttack(mob), vanillaDmg);
                        player.igniteForTicks(60);
                    }
                }
                state.activePools.add(new BurningPool(
                    eff.originX(), eff.originY(), eff.originZ(), r,
                    Math.max(1.0, vanillaDmg * 0.45),
                    nowTick + Math.max(40, eff.extraDurationTicks()),
                    nowTick + 20L
                ));
                RpgNetwork.sendToPlayersNear(level, eff.originX(), eff.originY(), eff.originZ(), 48.0,
                    new S2C_CombatFeedbackPacket(S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                        eff.originX(), eff.originY() + 0.3, eff.originZ(), (float) r, "fire", "vfx_elite_blazing", mob.getId()));
            }
            case "elite_frostpulse" -> {
                for (ServerPlayer player : players) {
                    if (TelegraphGeometry.isInCircle(eff.originX(), eff.originZ(), player.getX(), player.getZ(), r)) {
                        if (player.hurtServer(level, level.damageSources().mobAttack(mob), vanillaDmg)) {
                            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, Math.max(20, eff.extraDurationTicks()), 1));
                        }
                    }
                }
                RpgNetwork.sendToPlayersNear(level, eff.originX(), eff.originY(), eff.originZ(), 48.0,
                    new S2C_CombatFeedbackPacket(S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                        eff.originX(), eff.originY() + 0.6, eff.originZ(), (float) r, "ice", "vfx_elite_frostpulse", mob.getId()));
            }
            case "elite_thunder_ring" -> {
                List<ServerPlayer> hit = new ArrayList<>();
                for (ServerPlayer player : players) {
                    if (TelegraphGeometry.isInRing(eff.originX(), eff.originZ(), player.getX(), player.getZ(), eff.innerRadius(), r)) {
                        if (player.hurtServer(level, level.damageSources().mobAttack(mob), vanillaDmg)) {
                            hit.add(player);
                        }
                    }
                }
                // Chain arc to nearby teammates within 4 blocks of any struck player
                for (ServerPlayer struck : hit) {
                    AABB arcBox = struck.getBoundingBox().inflate(4.0, 2.0, 4.0);
                    for (ServerPlayer ally : level.getEntitiesOfClass(ServerPlayer.class, arcBox,
                        p -> p != struck && !hit.contains(p) && p.isAlive() && !p.isSpectator())) {
                        ally.hurtServer(level, level.damageSources().mobAttack(mob), vanillaDmg * 0.55F);
                    }
                }
                RpgNetwork.sendToPlayersNear(level, eff.originX(), eff.originY(), eff.originZ(), 48.0,
                    new S2C_CombatFeedbackPacket(S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                        eff.originX(), eff.originY() + 0.8, eff.originZ(), (float) r, "lightning", "vfx_elite_thunder_ring", mob.getId()));
            }
            case "elite_snare_curse" -> {
                for (ServerPlayer player : players) {
                    if (TelegraphGeometry.isInCircle(eff.originX(), eff.originZ(), player.getX(), player.getZ(), r)) {
                        if (player.hurtServer(level, level.damageSources().mobAttack(mob), vanillaDmg)) {
                            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, Math.max(20, eff.extraDurationTicks()), 4));
                            // Gentle pull toward snare center
                            Vec3 pull = new Vec3(eff.originX() - player.getX(), 0.0, eff.originZ() - player.getZ());
                            if (pull.lengthSqr() > 0.04) {
                                Vec3 norm = pull.normalize().scale(0.35);
                                player.setDeltaMovement(norm.x, player.getDeltaMovement().y, norm.z);
                                player.hurtMarked = true;
                            }
                        }
                    }
                }
                RpgNetwork.sendToPlayersNear(level, eff.originX(), eff.originY(), eff.originZ(), 48.0,
                    new S2C_CombatFeedbackPacket(S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                        eff.originX(), eff.originY() + 0.4, eff.originZ(), (float) r, "dark", "vfx_elite_snare_curse", mob.getId()));
            }
            case "elite_void_pull" -> {
                for (ServerPlayer player : players) {
                    if (TelegraphGeometry.isInCircle(eff.originX(), eff.originZ(), player.getX(), player.getZ(), r)) {
                        Vec3 pull = new Vec3(eff.originX() - player.getX(), 0.12, eff.originZ() - player.getZ());
                        if (pull.lengthSqr() > 0.05) {
                            Vec3 norm = pull.normalize().scale(0.65);
                            player.setDeltaMovement(norm.x, 0.15, norm.z);
                            player.hurtMarked = true;
                        }
                        player.hurtServer(level, level.damageSources().mobAttack(mob), vanillaDmg);
                    }
                }
            }
            default -> {
            }
        }
    }

    private static void tickBurningPools(
        ServerLevel level,
        RpgMobEntity mob,
        AffixRuntimeState state,
        long nowTick
    ) {
        if (state.activePools.isEmpty()) {
            return;
        }
        List<BurningPool> refreshed = new ArrayList<>();
        Iterator<BurningPool> it = state.activePools.iterator();
        while (it.hasNext()) {
            BurningPool pool = it.next();
            if (nowTick >= pool.expireTick()) {
                it.remove();
                continue;
            }
            if (nowTick >= pool.nextPulseTick()) {
                it.remove();
                double r = pool.radius();
                AABB box = new AABB(pool.x() - r, pool.y() - 1.5, pool.z() - r,
                    pool.x() + r, pool.y() + 2.5, pool.z() + r);
                for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, box, p -> p.isAlive() && !p.isSpectator())) {
                    if (TelegraphGeometry.isInCircle(pool.x(), pool.z(), player.getX(), player.getZ(), r)) {
                        player.hurtServer(level, level.damageSources().inFire(), (float) pool.tickDamage());
                        player.igniteForTicks(40);
                    }
                }
                refreshed.add(new BurningPool(
                    pool.x(), pool.y(), pool.z(), pool.radius(),
                    pool.tickDamage(), pool.expireTick(), nowTick + 20L
                ));
            }
        }
        state.activePools.addAll(refreshed);
    }

    private static boolean isReady(AffixRuntimeState state, String affixId, long nowTick, int intervalTicks) {
        Long next = state.nextTriggerTick.get(affixId);
        if (next == null) {
            // Initial stagger delay (half interval) so elites don't dump all affixes on tick 0
            state.nextTriggerTick.put(affixId, nowTick + Math.max(20, intervalTicks / 2));
            return false;
        }
        if (nowTick < next) {
            return false;
        }
        state.nextTriggerTick.put(affixId, nowTick + Math.max(20, intervalTicks));
        return true;
    }

    private static double paramDouble(RpgWorldModels.EliteAffixData def, String key, double fallback) {
        if (def != null && def.rawJson() != null
            && def.rawJson().has("params")
            && def.rawJson().get("params").isJsonObject()) {
            JsonObject p = def.rawJson().getAsJsonObject("params");
            if (p.has(key) && p.get(key).isJsonPrimitive()) {
                return p.get(key).getAsDouble();
            }
        }
        return fallback;
    }

    private static int telegraphDuration(RpgWorldModels.EliteAffixData def, int fallback) {
        if (def != null && def.rawJson() != null
            && def.rawJson().has("telegraph")
            && def.rawJson().get("telegraph").isJsonObject()) {
            JsonObject tg = def.rawJson().getAsJsonObject("telegraph");
            if (tg.has("duration_ticks") && tg.get("duration_ticks").isJsonPrimitive()) {
                return Math.max(10, tg.get("duration_ticks").getAsInt());
            }
        }
        return fallback;
    }
}
