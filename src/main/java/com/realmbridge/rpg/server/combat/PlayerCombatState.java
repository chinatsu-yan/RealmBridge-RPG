package com.realmbridge.rpg.server.combat;

import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.network.S2C_CombatStatePacket;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure Server-World-Tick ARPG player combat state machine (docs/01 §1 & docs/06 §5.1).
 * ZERO dependency on {@code System.currentTimeMillis()} — every timer, combo window,
 * dodge I-Frame, skill cooldown, flask cooldown, and buff uses {@code ServerLevel.getGameTime()}
 * for exact singleplayer Esc-pause freeze parity.
 */
public final class PlayerCombatState {
    public static final int SKILL_SLOT_COUNT = 5; // 0..3 = Z/X/C/V, 4 = R Ultimate
    public static final int DEFAULT_COMBO_WINDOW_TICKS = 24;       // 1.2s
    public static final int DEFAULT_BASIC_SWING_TICKS = 10;        // 0.5s base before haste
    public static final double[] DEFAULT_COMBO_MULTS = {1.00, 1.15, 1.50};
    public static final double[] DEFAULT_COMBO_STAGGER = {8.0, 10.0, 18.0};

    public static final double DEFAULT_DODGE_STAMINA_COST = 30.0;
    public static final int DEFAULT_DODGE_COOLDOWN_TICKS = 12;     // 0.6s
    public static final int DEFAULT_DODGE_IFRAME_TICKS = 7;        // 0.35s (spec: 6~7 ticks)
    public static final int DEFAULT_DODGE_REGEN_DELAY_TICKS = 16;  // 0.8s
    public static final double DEFAULT_DODGE_DASH_DISTANCE = 4.0;
    public static final double BASE_PERFECT_DODGE_STAMINA = 15.0;

    public static final int DEFAULT_FLASK_COOLDOWN_TICKS = 30;     // 1.5s

    private double currentHp;
    private double currentShield;
    private double currentStamina;
    private double currentResource;
    private String resourceId = "spirit";
    private double maxResource = 100.0;

    // 3-step basic combo state
    private int comboStep = 0; // 0 = ready for hit 1, 1 = hit 1 done (next hit 2), 2 = hit 2 done (next hit 3)
    private long comboExpireTick = 0L;
    private long nextBasicAttackTick = 0L;

    // Dodge & I-Frame state
    private long dodgeCooldownEndTick = 0L;
    private long iframeEndTick = 0L;
    private long staminaRegenResumeTick = 0L;
    private boolean perfectDodgeTriggeredForRoll = false;

    // Cast & recovery state (supports dodge-canceling skill recovery)
    private long castWindupEndTick = 0L;
    private long castRecoveryEndTick = 0L;
    private boolean recoveryDodgeCancelable = true;

    // Skill & Flask cooldowns
    private final long[] skillCooldownEndTicks = new long[SKILL_SLOT_COUNT];
    private long flaskCooldownEndTick = 0L;

    // Combat & Solo Stance state
    private long lastCombatTick = -1000L;
    private boolean soloStanceActive = true;

    // Active temporary buffs keyed by buffId
    private final Map<String, ActiveBuff> activeBuffs = new LinkedHashMap<>();

    public record ActiveBuff(String buffId, long expireTick, int stacks, boolean debuff) {}

    public record BasicAttackResult(
        boolean accepted,
        int hitNumber,
        double damageMultiplier,
        double staggerDamage,
        double resourceGained,
        String skillId,
        String vfxId
    ) {
        public static final BasicAttackResult REJECTED = new BasicAttackResult(false, 0, 0.0, 0.0, 0.0, "", "");
    }

    public record DodgeResult(
        boolean accepted,
        double dashDistance,
        int iframeTicks,
        boolean canceledRecovery
    ) {
        public static final DodgeResult REJECTED = new DodgeResult(false, 0.0, 0, false);
    }

    public record EvadeResult(
        boolean evaded,
        boolean perfectDodge,
        double staminaRestored,
        double resourceRestored
    ) {
        public static final EvadeResult NOT_EVADED = new EvadeResult(false, false, 0.0, 0.0);
    }

    public record FlaskResult(
        boolean accepted,
        double healAmount,
        int remainingCharges,
        PlayerRpgProfile updatedProfile
    ) {}

    public record SkillCastResult(
        boolean accepted,
        String rejectReason,
        int effectiveCooldownTicks,
        double damageMultiplier,
        double healMultiplier,
        double staggerDamage
    ) {}

    public PlayerCombatState(RpgStatContainer stats) {
        this.currentHp = stats.getStat(RpgStatKey.MAX_HP);
        this.currentShield = 0.0;
        this.currentStamina = stats.getStat(RpgStatKey.MAX_STAMINA);
        this.currentResource = 0.0;
    }

    /**
     * Advances all World-Tick timers, regenerates stamina/resource, expires combo & buffs.
     */
    public void tick(long nowTick, RpgStatContainer stats, RpgClassData.ResourceDef resDef) {
        double maxHp = stats.getStat(RpgStatKey.MAX_HP);
        if (this.currentHp > maxHp) {
            this.currentHp = maxHp;
        }
        double maxStamina = stats.getStat(RpgStatKey.MAX_STAMINA);
        if (this.currentStamina > maxStamina) {
            this.currentStamina = maxStamina;
        }

        // Stamina regeneration (per-tick = per-sec / 20)
        if (nowTick >= this.staminaRegenResumeTick && this.currentStamina < maxStamina) {
            double perTick = stats.getStat(RpgStatKey.STAMINA_REGEN) / 20.0;
            this.currentStamina = Math.min(maxStamina, this.currentStamina + perTick);
        }

        // Class resource update
        if (resDef != null) {
            this.resourceId = resDef.id();
            this.maxResource = Math.max(1.0, resDef.maxValue());
            boolean inCombat = (nowTick - this.lastCombatTick) <= Math.max(20, resDef.decayDelayTicks());
            double ratePerSec = inCombat ? resDef.regenPerSecCombat() : resDef.regenPerSecIdle();
            if (ratePerSec != 0.0) {
                this.currentResource = clamp(this.currentResource + ratePerSec / 20.0, 0.0, this.maxResource);
            }
        }

        // Expire 3-hit basic combo window
        if (this.comboStep > 0 && nowTick > this.comboExpireTick) {
            this.comboStep = 0;
        }

        // Expire buffs
        if (!this.activeBuffs.isEmpty()) {
            Iterator<Map.Entry<String, ActiveBuff>> it = this.activeBuffs.entrySet().iterator();
            while (it.hasNext()) {
                if (nowTick >= it.next().getValue().expireTick()) {
                    it.remove();
                }
            }
        }
    }

    /**
     * Executes the next hit in the 3-step basic attack combo (1 -> 2 -> 3 -> 1).
     */
    public BasicAttackResult tryBasicAttack(
        long nowTick,
        RpgStatContainer stats,
        RpgSkillData skillDataOrNull,
        RpgClassData.ResourceDef resDef
    ) {
        if (nowTick < this.nextBasicAttackTick || nowTick < this.castWindupEndTick) {
            return BasicAttackResult.REJECTED;
        }

        if (this.comboStep > 0 && nowTick > this.comboExpireTick) {
            this.comboStep = 0;
        }

        int currentStepIndex = this.comboStep; // 0, 1, or 2
        int hitNumber = currentStepIndex + 1;  // 1, 2, or 3

        double haste = stats.getStat(RpgStatKey.HASTE);
        int baseSwing = skillDataOrNull != null
            ? Math.max(4, skillDataOrNull.windupTicks() + skillDataOrNull.activeTicks() + skillDataOrNull.recoveryTicks())
            : DEFAULT_BASIC_SWING_TICKS;
        int effectiveSwing = RpgDamageFormula.effectiveActionTicks(baseSwing, haste);
        int comboWindow = (skillDataOrNull != null && skillDataOrNull.comboWindowTicks() > 0)
            ? skillDataOrNull.comboWindowTicks()
            : DEFAULT_COMBO_WINDOW_TICKS;

        double dmgMult = skillDataOrNull != null
            ? skillDataOrNull.damageMultiplier()
            : DEFAULT_COMBO_MULTS[currentStepIndex];
        double stagger = (skillDataOrNull != null ? skillDataOrNull.staggerDamage() : DEFAULT_COMBO_STAGGER[currentStepIndex])
            * stats.getStat(RpgStatKey.STAGGER_POWER);

        double resourceGain = 0.0;
        if (skillDataOrNull != null && skillDataOrNull.resourceGain() > 0.0) {
            resourceGain = skillDataOrNull.resourceGain();
        } else if (resDef != null && !resDef.gainOnBasicHit().isEmpty()) {
            int idx = Math.min(currentStepIndex, resDef.gainOnBasicHit().size() - 1);
            resourceGain = resDef.gainOnBasicHit().get(idx);
        } else {
            resourceGain = hitNumber == 3 ? 16.0 : (hitNumber == 2 ? 10.0 : 8.0);
        }

        addResource(resourceGain);
        markInCombat(nowTick);

        this.nextBasicAttackTick = nowTick + effectiveSwing;
        this.comboStep = (currentStepIndex + 1) % 3;
        this.comboExpireTick = this.comboStep == 0 ? nowTick : nowTick + comboWindow;

        String skillId = skillDataOrNull != null ? skillDataOrNull.id() : ("basic_" + hitNumber);
        String vfxId = skillDataOrNull != null ? skillDataOrNull.vfxId() : "";
        return new BasicAttackResult(true, hitNumber, dmgMult, stagger, resourceGain, skillId, vfxId);
    }

    /**
     * Attempts a dodge roll, granting 6~7 ticks of I-Frame invulnerability and optionally
     * canceling skill recovery frames when {@code dodgeCancelable} is true.
     */
    public DodgeResult tryDodge(long nowTick, RpgSkillData dodgeSkillOrNull) {
        if (nowTick < this.dodgeCooldownEndTick) {
            return DodgeResult.REJECTED;
        }
        // Cannot cancel active cast windup, but CAN cancel dodge-cancelable recovery
        if (nowTick < this.castWindupEndTick) {
            return DodgeResult.REJECTED;
        }
        boolean inRecovery = nowTick < this.castRecoveryEndTick;
        if (inRecovery && !this.recoveryDodgeCancelable) {
            return DodgeResult.REJECTED;
        }

        double staminaCost = (dodgeSkillOrNull != null && dodgeSkillOrNull.staminaCost() > 0.0)
            ? dodgeSkillOrNull.staminaCost()
            : DEFAULT_DODGE_STAMINA_COST;
        if (this.currentStamina < staminaCost) {
            return DodgeResult.REJECTED;
        }

        int cooldown = (dodgeSkillOrNull != null && dodgeSkillOrNull.cooldownTicks() > 0)
            ? dodgeSkillOrNull.cooldownTicks()
            : DEFAULT_DODGE_COOLDOWN_TICKS;
        int iframeTicks = (dodgeSkillOrNull != null && dodgeSkillOrNull.iframeTicks() > 0)
            ? dodgeSkillOrNull.iframeTicks()
            : DEFAULT_DODGE_IFRAME_TICKS;
        double dashDist = (dodgeSkillOrNull != null && dodgeSkillOrNull.dashDistance() > 0.0)
            ? dodgeSkillOrNull.dashDistance()
            : DEFAULT_DODGE_DASH_DISTANCE;

        this.currentStamina -= staminaCost;
        this.dodgeCooldownEndTick = nowTick + cooldown;
        this.iframeEndTick = nowTick + iframeTicks;
        this.staminaRegenResumeTick = nowTick + DEFAULT_DODGE_REGEN_DELAY_TICKS;
        this.perfectDodgeTriggeredForRoll = false;

        boolean canceledRecovery = false;
        if (inRecovery) {
            this.castRecoveryEndTick = nowTick;
            canceledRecovery = true;
        }
        markInCombat(nowTick);

        return new DodgeResult(true, dashDist, iframeTicks, canceledRecovery);
    }

    /**
     * Evaluates an incoming attack against the player's current World-Tick I-Frame window.
     * Triggers Perfect Dodge at most once per roll, restoring stamina & class resource (boosted in Solo Stance).
     */
    public EvadeResult tryEvadeIncomingAttack(
        long nowTick,
        RpgStatContainer stats,
        RpgClassData.ResourceDef resDef,
        RpgClassData.SoloStanceDef soloDef
    ) {
        if (!isInvulnerable(nowTick)) {
            return EvadeResult.NOT_EVADED;
        }
        if (this.perfectDodgeTriggeredForRoll) {
            return new EvadeResult(true, false, 0.0, 0.0);
        }

        this.perfectDodgeTriggeredForRoll = true;
        double bonusStamina = BASE_PERFECT_DODGE_STAMINA;
        double bonusResource = resDef != null ? resDef.gainOnPerfectDodge() : 18.0;

        if (this.soloStanceActive) {
            bonusStamina += soloDef != null ? soloDef.perfectDodgeStaminaBonus() : 10.0;
            bonusResource += soloDef != null ? soloDef.perfectDodgeResourceBonus() : 10.0;
        }

        double maxStamina = stats.getStat(RpgStatKey.MAX_STAMINA);
        this.currentStamina = Math.min(maxStamina, this.currentStamina + bonusStamina);
        addResource(bonusResource);
        markInCombat(nowTick);

        return new EvadeResult(true, true, bonusStamina, bonusResource);
    }

    /**
     * Attempts to cast an active skill (slot 0..3) or ultimate (slot 4).
     */
    public SkillCastResult tryCastSkill(long nowTick, int slotIndex, RpgSkillData skill, RpgStatContainer stats) {
        if (slotIndex < 0 || slotIndex >= SKILL_SLOT_COUNT || skill == null) {
            return new SkillCastResult(false, "invalid_skill", 0, 0.0, 0.0, 0.0);
        }
        if (nowTick < this.castWindupEndTick || nowTick < this.castRecoveryEndTick) {
            return new SkillCastResult(false, "busy", 0, 0.0, 0.0, 0.0);
        }
        if (nowTick < this.skillCooldownEndTicks[slotIndex]) {
            return new SkillCastResult(false, "on_cooldown", 0, 0.0, 0.0, 0.0);
        }
        if (this.currentStamina < skill.staminaCost()) {
            return new SkillCastResult(false, "low_stamina", 0, 0.0, 0.0, 0.0);
        }
        if (this.currentResource < skill.resourceCost()) {
            return new SkillCastResult(false, "low_resource", 0, 0.0, 0.0, 0.0);
        }

        this.currentStamina -= skill.staminaCost();
        this.currentResource -= skill.resourceCost();
        if (skill.resourceGain() > 0.0) {
            addResource(skill.resourceGain());
        }

        int effectiveCd = RpgDamageFormula.effectiveCooldownTicks(skill.cooldownTicks(), stats.getStat(RpgStatKey.CDR));
        this.skillCooldownEndTicks[slotIndex] = nowTick + effectiveCd;

        double haste = stats.getStat(RpgStatKey.HASTE);
        int windup = RpgDamageFormula.effectiveActionTicks(skill.windupTicks(), haste);
        int recovery = RpgDamageFormula.effectiveActionTicks(skill.recoveryTicks(), haste);
        this.castWindupEndTick = nowTick + windup;
        this.castRecoveryEndTick = this.castWindupEndTick + recovery;
        this.recoveryDodgeCancelable = skill.dodgeCancelable();

        if (skill.iframeTicks() > 0) {
            this.iframeEndTick = Math.max(this.iframeEndTick, nowTick + skill.iframeTicks());
        }
        markInCombat(nowTick);

        return new SkillCastResult(
            true,
            "",
            effectiveCd,
            skill.damageMultiplier(),
            skill.healMultiplier(),
            skill.staggerDamage() * stats.getStat(RpgStatKey.STAGGER_POWER)
        );
    }

    /**
     * Drinks one charge of the rechargeable healing flask / spiritual elixir (default key G).
     */
    public FlaskResult tryUseFlask(long nowTick, PlayerRpgProfile profile, RpgStatContainer stats) {
        if (nowTick < this.flaskCooldownEndTick) {
            return new FlaskResult(false, 0.0, profile.flaskProgress().charges(), profile);
        }
        int charges = profile.flaskProgress().charges();
        if (charges <= 0) {
            return new FlaskResult(false, 0.0, 0, profile);
        }

        double maxHp = stats.getStat(RpgStatKey.MAX_HP);
        double healRatio = profile.flaskProgress().healRatio();
        double healReceived = stats.getStat(RpgStatKey.HEAL_RECEIVED);
        double healAmount = maxHp * healRatio * healReceived;
        double actualHealed = heal(healAmount, maxHp);

        this.flaskCooldownEndTick = nowTick + DEFAULT_FLASK_COOLDOWN_TICKS;
        PlayerRpgProfile updated = profile.withFlaskCharges(charges - 1);
        return new FlaskResult(true, actualHealed, updated.flaskProgress().charges(), updated);
    }

    public double heal(double amount, double maxHp) {
        if (amount <= 0.0) {
            return 0.0;
        }
        double before = this.currentHp;
        this.currentHp = Math.min(maxHp, this.currentHp + amount);
        return this.currentHp - before;
    }

    /**
     * Applies damage to shield first, then HP. Returns remaining unabsorbed HP damage.
     */
    public double applyDamage(double rawDamage, long nowTick) {
        if (rawDamage <= 0.0) {
            return 0.0;
        }
        markInCombat(nowTick);
        double remaining = rawDamage;
        if (this.currentShield > 0.0) {
            double absorbed = Math.min(this.currentShield, remaining);
            this.currentShield -= absorbed;
            remaining -= absorbed;
        }
        if (remaining > 0.0) {
            this.currentHp = Math.max(0.0, this.currentHp - remaining);
        }
        return remaining;
    }

    public void addShield(double amount, RpgStatContainer stats) {
        if (amount > 0.0) {
            this.currentShield += amount * stats.getStat(RpgStatKey.SHIELD_POWER);
        }
    }

    public void addResource(double amount) {
        this.currentResource = clamp(this.currentResource + amount, 0.0, this.maxResource);
    }

    public void refillAll(RpgStatContainer stats) {
        this.currentHp = stats.getStat(RpgStatKey.MAX_HP);
        this.currentStamina = stats.getStat(RpgStatKey.MAX_STAMINA);
        this.currentResource = this.maxResource;
        Arrays.fill(this.skillCooldownEndTicks, 0L);
        this.dodgeCooldownEndTick = 0L;
        this.flaskCooldownEndTick = 0L;
    }

    public void addBuff(String buffId, long expireTick, int stacks, boolean debuff) {
        this.activeBuffs.put(buffId, new ActiveBuff(buffId, expireTick, stacks, debuff));
    }

    public boolean isInvulnerable(long nowTick) {
        return nowTick < this.iframeEndTick;
    }

    public void markInCombat(long nowTick) {
        this.lastCombatTick = nowTick;
    }

    public void setSoloStanceActive(boolean active) {
        this.soloStanceActive = active;
    }

    public boolean isSoloStanceActive() {
        return this.soloStanceActive;
    }

    public double getCurrentHp() {
        return this.currentHp;
    }

    public void setCurrentHp(double hp, double maxHp) {
        this.currentHp = clamp(hp, 0.0, maxHp);
    }

    public double getCurrentShield() {
        return this.currentShield;
    }

    public double getCurrentStamina() {
        return this.currentStamina;
    }

    public double getCurrentResource() {
        return this.currentResource;
    }

    public String getResourceId() {
        return this.resourceId;
    }

    public double getMaxResource() {
        return this.maxResource;
    }

    public int getComboStep() {
        return this.comboStep;
    }

    public long getComboExpireTick() {
        return this.comboExpireTick;
    }

    public long getDodgeCooldownEndTick() {
        return this.dodgeCooldownEndTick;
    }

    public long getIframeEndTick() {
        return this.iframeEndTick;
    }

    public long getFlaskCooldownEndTick() {
        return this.flaskCooldownEndTick;
    }

    public long getSkillCooldownEndTick(int slotIndex) {
        return (slotIndex >= 0 && slotIndex < SKILL_SLOT_COUNT) ? this.skillCooldownEndTicks[slotIndex] : 0L;
    }

    public S2C_CombatStatePacket toSyncPacket(long nowTick, RpgStatContainer stats, PlayerRpgProfile profile) {
        List<S2C_CombatStatePacket.BuffEntry> buffList = new ArrayList<>(this.activeBuffs.size());
        for (ActiveBuff b : this.activeBuffs.values()) {
            buffList.add(new S2C_CombatStatePacket.BuffEntry(b.buffId(), b.expireTick(), b.stacks(), b.debuff()));
        }
        return new S2C_CombatStatePacket(
            nowTick,
            this.currentHp,
            stats.getStat(RpgStatKey.MAX_HP),
            this.currentShield,
            this.currentStamina,
            stats.getStat(RpgStatKey.MAX_STAMINA),
            this.resourceId,
            this.currentResource,
            this.maxResource,
            this.comboStep,
            this.comboExpireTick,
            this.soloStanceActive,
            profile.flaskProgress().charges(),
            profile.flaskProgress().maxCharges(),
            this.flaskCooldownEndTick,
            this.dodgeCooldownEndTick,
            this.iframeEndTick,
            Arrays.copyOf(this.skillCooldownEndTicks, SKILL_SLOT_COUNT),
            List.copyOf(buffList)
        );
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
