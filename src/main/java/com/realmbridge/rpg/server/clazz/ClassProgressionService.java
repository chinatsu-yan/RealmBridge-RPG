package com.realmbridge.rpg.server.clazz;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.math.StatModifier;
import com.realmbridge.rpg.server.combat.PlayerCombatState;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.item.RpgEquipmentGenerator;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerProfileRepository;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * Server-authoritative 3-tier class progression, Lv.1-30 XP curve, specialization talent tree,
 * respec service, and Western/Eastern flask style synchronization (docs/01 §2-§3 & docs/09 §2.1).
 *
 * <p>All core transition methods are pure functions over {@link PlayerRpgProfile} and
 * {@link RpgDataRegistry} so they can be verified deterministically in JUnit 5 tests without
 * bootstrapping Minecraft registries.
 */
public final class ClassProgressionService {
    public static final String TALENT_STAT_SOURCE = "m2_spec_talents";
    public static final long RESPEC_TALENTS_GOLD_COST = 0L;
    public static final long RESPEC_SPECIALIZATION_GOLD_COST = 100L;
    public static final long RESPEC_BRANCH_GOLD_COST = 500L;
    public static final long SWITCH_BRANCH_GOLD_COST = 500L;
    public static final long SWITCH_SPECIALIZATION_GOLD_COST = 100L;

    private static final int[] TALENT_POINT_MILESTONE_LEVELS = {20, 24, 28};

    private static final ClassProgressionService INSTANCE = new ClassProgressionService();

    private ClassProgressionService() {}

    public static ClassProgressionService getInstance() {
        return INSTANCE;
    }

    public enum RespecMode {
        TALENTS_ONLY,
        SPECIALIZATION,
        BRANCH
    }

    public record TalentDef(
        String id,
        int unlockLevel,
        String nameKey,
        String descKey,
        Map<RpgStatKey, Double> stats
    ) {}

    public record ActionResult(
        boolean success,
        String messageKey,
        String detail,
        PlayerRpgProfile updatedProfile
    ) {
        public static ActionResult ok(String messageKey, String detail, PlayerRpgProfile profile) {
            return new ActionResult(true, messageKey, detail, profile);
        }

        public static ActionResult fail(String messageKey, String detail, PlayerRpgProfile profile) {
            return new ActionResult(false, messageKey, detail, profile);
        }
    }

    public record XpGrantResult(
        PlayerRpgProfile updatedProfile,
        int levelsGained,
        int talentPointsGained,
        long xpApplied
    ) {}

    // -------------------------------------------------------------------------
    // XP Curve & Leveling (Lv.1 .. Lv.30)
    // -------------------------------------------------------------------------

    /**
     * XP required to advance from {@code currentLevel} to {@code currentLevel + 1}.
     * Returns {@code 0} when already at max level ({@value PlayerRpgProfile#MAX_LEVEL}).
     */
    public static long xpRequiredForNextLevel(int currentLevel) {
        if (currentLevel < 1) {
            return 200L;
        }
        if (currentLevel >= PlayerRpgProfile.MAX_LEVEL) {
            return 0L;
        }
        return 120L + 60L * currentLevel + 28L * currentLevel * currentLevel;
    }

    /**
     * Total cumulative specialization talent points earned by reaching {@code level}.
     * Each V1 specialization defines 3 talent nodes unlocking at Lv.20, Lv.24, Lv.28.
     */
    public static int totalTalentPointsForLevel(int level) {
        int total = 0;
        for (int milestone : TALENT_POINT_MILESTONE_LEVELS) {
            if (level >= milestone) {
                total++;
            }
        }
        return total;
    }

    /**
     * Pure Lv.1-30 XP grant and multi-level-up calculation.
     * Automatically refills flask charges on level-up and awards milestone talent points.
     */
    public XpGrantResult grantXp(PlayerRpgProfile profile, long amount) {
        if (profile == null || amount <= 0L) {
            return new XpGrantResult(profile == null ? PlayerRpgProfile.DEFAULT : profile, 0, 0, 0L);
        }
        int startLevel = profile.level();
        int level = startLevel;
        long xp = Math.max(0L, profile.basics().xp());

        if (level >= PlayerRpgProfile.MAX_LEVEL) {
            return new XpGrantResult(profile, 0, 0, 0L);
        }

        xp += amount;
        while (level < PlayerRpgProfile.MAX_LEVEL) {
            long needed = xpRequiredForNextLevel(level);
            if (needed <= 0L || xp < needed) {
                break;
            }
            xp -= needed;
            level++;
        }
        if (level >= PlayerRpgProfile.MAX_LEVEL) {
            xp = 0L;
        }

        int levelsGained = level - startLevel;
        int prevMaxTalents = totalTalentPointsForLevel(startLevel);
        int nextMaxTalents = totalTalentPointsForLevel(level);
        int talentDelta = Math.max(0, nextMaxTalents - prevMaxTalents);

        PlayerRpgProfile.Basics updatedBasics = new PlayerRpgProfile.Basics(
            level,
            xp,
            profile.basics().gold(),
            profile.basics().ashenCrests(),
            profile.basics().taixuTokens(),
            profile.basics().dailyDoubleUsed(),
            profile.basics().lastDailyResetEpochDay()
        );
        PlayerRpgProfile.ClassProgress cp = profile.classProgress();
        PlayerRpgProfile.ClassProgress updatedClass = new PlayerRpgProfile.ClassProgress(
            cp.archetypeId(),
            cp.branchId(),
            cp.specializationId(),
            cp.availableTalentPoints() + talentDelta,
            cp.unlockedTalents()
        );
        PlayerRpgProfile.FlaskProgress updatedFlask = levelsGained > 0
            ? new PlayerRpgProfile.FlaskProgress(
                profile.flaskProgress().maxCharges(),
                profile.flaskProgress().maxCharges(),
                profile.flaskProgress().healRatio(),
                profile.flaskProgress().style()
            )
            : profile.flaskProgress();

        PlayerRpgProfile nextProfile = new PlayerRpgProfile(
            updatedBasics, updatedClass, updatedFlask, profile.equipmentExtras(), profile.questState()
        );
        return new XpGrantResult(nextProfile, levelsGained, talentDelta, amount);
    }

    /**
     * Server-side XP grant with full HP/stamina/flask refill, level-up audio, and profile sync.
     */
    public XpGrantResult grantXp(ServerPlayer player, long amount) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile current = repo.load(player);
        XpGrantResult result = grantXp(current, amount);
        repo.save(player, result.updatedProfile());

        if (result.levelsGained() > 0) {
            applyTalentModifiersToPlayer(player, result.updatedProfile(), RpgDataManager.getCurrent());
            RpgStatContainer stats = combatMgr.getOrCreateStats(player);
            PlayerCombatState combat = combatMgr.getOrCreateCombatState(player);
            combatMgr.rebuildAndSyncProfile(player);
            combat.refillAll(stats);
            combatMgr.rebuildAndSyncProfile(player);

            player.level().playSound(
                null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.05F
            );
            player.sendSystemMessage(Component.literal(
                "§6[星澜进阶] §f等级提升至 §eLv." + result.updatedProfile().level() + "§f！生命与药瓶充能已自动补满。"
            ));
        } else if (result.xpApplied() > 0L) {
            combatMgr.rebuildAndSyncProfile(player);
        }
        return result;
    }

    // -------------------------------------------------------------------------
    // Tier 1 / Tier 2 / Tier 3 Selection
    // -------------------------------------------------------------------------

    /**
     * Layer 1 (Lv.1): selects one of the 6 base archetypes and aligns flask visual style
     * ({@code western} vs {@code eastern}).
     */
    public ActionResult selectArchetype(PlayerRpgProfile profile, RpgDataRegistry registry, String archetypeId) {
        Optional<RpgClassData> opt = registry.findClass(archetypeId);
        if (opt.isEmpty()) {
            return ActionResult.fail("realmbridge.m2.class.not_found", archetypeId, profile);
        }
        RpgClassData cls = opt.get();
        if (!"archetype".equalsIgnoreCase(cls.layer())) {
            return ActionResult.fail("realmbridge.m2.class.invalid_layer", archetypeId, profile);
        }
        if (!cls.enabledInV1()) {
            return ActionResult.fail("realmbridge.gui.v1_1_locked", archetypeId, profile);
        }
        if (profile.level() < cls.unlockLevel()) {
            return ActionResult.fail("realmbridge.m2.class.level_too_low", "Lv." + cls.unlockLevel(), profile);
        }
        String existing = profile.classProgress().archetypeId();
        if (!existing.isBlank() && !existing.equals(cls.id())) {
            return ActionResult.fail("realmbridge.m2.class.archetype_locked", existing, profile);
        }
        if (existing.equals(cls.id())) {
            return ActionResult.ok("realmbridge.m2.class.already_selected", cls.id(), profile);
        }

        PlayerRpgProfile.ClassProgress nextCp = new PlayerRpgProfile.ClassProgress(
            cls.id(),
            "",
            "",
            totalTalentPointsForLevel(profile.level()),
            List.of()
        );
        PlayerRpgProfile updated = withFlaskStyle(
            new PlayerRpgProfile(profile.basics(), nextCp, profile.flaskProgress(), profile.equipmentExtras(), profile.questState()),
            cls.system()
        );
        return ActionResult.ok("realmbridge.m2.class.archetype_selected", cls.id(), updated);
    }

    /**
     * Layer 2 (Lv.10): advances into an enabled V1 branch under the player's archetype.
     * Switching from an already chosen branch costs {@value #SWITCH_BRANCH_GOLD_COST} gold and clears specialization/talents.
     */
    public ActionResult selectBranch(PlayerRpgProfile profile, RpgDataRegistry registry, String branchId) {
        Optional<RpgClassData> opt = registry.findClass(branchId);
        if (opt.isEmpty()) {
            return ActionResult.fail("realmbridge.m2.class.not_found", branchId, profile);
        }
        RpgClassData branch = opt.get();
        if (!"branch".equalsIgnoreCase(branch.layer())) {
            return ActionResult.fail("realmbridge.m2.class.invalid_layer", branchId, profile);
        }
        if (!branch.enabledInV1()) {
            return ActionResult.fail("realmbridge.gui.v1_1_locked", branchId, profile);
        }
        if (profile.level() < branch.unlockLevel()) {
            return ActionResult.fail("realmbridge.m2.class.level_too_low", "Lv." + branch.unlockLevel(), profile);
        }

        String currentArch = profile.classProgress().archetypeId();
        if (!currentArch.isBlank() && !currentArch.equals(branch.parentId())) {
            return ActionResult.fail("realmbridge.m2.class.parent_mismatch", branch.parentId(), profile);
        }
        String resolvedArch = currentArch.isBlank() ? branch.parentId() : currentArch;
        String currentBranch = profile.classProgress().branchId();
        if (currentBranch.equals(branch.id())) {
            return ActionResult.ok("realmbridge.m2.class.already_selected", branch.id(), profile);
        }

        long cost = currentBranch.isBlank() ? 0L : SWITCH_BRANCH_GOLD_COST;
        if (profile.basics().gold() < cost) {
            return ActionResult.fail("realmbridge.m2.class.insufficient_gold", String.valueOf(cost), profile);
        }

        PlayerRpgProfile.Basics nextBasics = withGoldDelta(profile.basics(), -cost);
        PlayerRpgProfile.ClassProgress nextCp = new PlayerRpgProfile.ClassProgress(
            resolvedArch,
            branch.id(),
            "",
            totalTalentPointsForLevel(profile.level()),
            List.of()
        );
        PlayerRpgProfile updated = withFlaskStyle(
            new PlayerRpgProfile(nextBasics, nextCp, profile.flaskProgress(), profile.equipmentExtras(), profile.questState()),
            branch.system()
        );
        return ActionResult.ok("realmbridge.m2.class.branch_selected", branch.id(), updated);
    }

    /**
     * Layer 3 (Lv.20): unlocks or switches to one of the 2 specializations under the current branch.
     * First selection is free; switching specializations costs {@value #SWITCH_SPECIALIZATION_GOLD_COST} gold
     * and refunds unlocked talent points cleanly.
     */
    public ActionResult selectSpecialization(PlayerRpgProfile profile, RpgDataRegistry registry, String specId) {
        Optional<RpgClassData> opt = registry.findClass(specId);
        if (opt.isEmpty()) {
            return ActionResult.fail("realmbridge.m2.class.not_found", specId, profile);
        }
        RpgClassData spec = opt.get();
        if (!"specialization".equalsIgnoreCase(spec.layer())) {
            return ActionResult.fail("realmbridge.m2.class.invalid_layer", specId, profile);
        }
        if (!spec.enabledInV1()) {
            return ActionResult.fail("realmbridge.gui.v1_1_locked", specId, profile);
        }
        if (profile.level() < spec.unlockLevel()) {
            return ActionResult.fail("realmbridge.m2.class.level_too_low", "Lv." + spec.unlockLevel(), profile);
        }

        String currentBranch = profile.classProgress().branchId();
        if (currentBranch.isBlank() || !currentBranch.equals(spec.parentId())) {
            return ActionResult.fail("realmbridge.m2.class.branch_required", spec.parentId(), profile);
        }
        String currentSpec = profile.classProgress().specializationId();
        if (currentSpec.equals(spec.id())) {
            return ActionResult.ok("realmbridge.m2.class.already_selected", spec.id(), profile);
        }

        long cost = currentSpec.isBlank() ? 0L : SWITCH_SPECIALIZATION_GOLD_COST;
        if (profile.basics().gold() < cost) {
            return ActionResult.fail("realmbridge.m2.class.insufficient_gold", String.valueOf(cost), profile);
        }

        PlayerRpgProfile.Basics nextBasics = withGoldDelta(profile.basics(), -cost);
        PlayerRpgProfile.ClassProgress nextCp = new PlayerRpgProfile.ClassProgress(
            profile.classProgress().archetypeId(),
            currentBranch,
            spec.id(),
            totalTalentPointsForLevel(profile.level()),
            List.of()
        );
        PlayerRpgProfile updated = new PlayerRpgProfile(
            nextBasics, nextCp, profile.flaskProgress(), profile.equipmentExtras(), profile.questState()
        );
        return ActionResult.ok("realmbridge.m2.class.spec_selected", spec.id(), updated);
    }

    // -------------------------------------------------------------------------
    // Talents & Respec
    // -------------------------------------------------------------------------

    /**
     * Parses specialization talent nodes from {@link RpgClassData#rawJson()}.
     */
    public static List<TalentDef> parseTalents(RpgClassData specData) {
        if (specData == null || specData.rawJson() == null) {
            return List.of();
        }
        JsonObject raw = specData.rawJson();
        if (!raw.has("talents") || !raw.get("talents").isJsonArray()) {
            return List.of();
        }
        JsonArray arr = raw.getAsJsonArray("talents");
        List<TalentDef> result = new ArrayList<>(arr.size());
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject obj = el.getAsJsonObject();
            String id = getStr(obj, "id", "");
            if (id.isBlank()) {
                continue;
            }
            int unlockLevel = getInt(obj, "unlock_level", 20);
            String nameKey = getStr(obj, "name_key", "realmbridge.talent." + id + ".name");
            String descKey = getStr(obj, "desc_key", "realmbridge.talent." + id + ".desc");
            Map<RpgStatKey, Double> stats = new LinkedHashMap<>();
            if (obj.has("stats") && obj.get("stats").isJsonObject()) {
                JsonObject sObj = obj.getAsJsonObject("stats");
                for (String key : sObj.keySet()) {
                    JsonElement v = sObj.get(key);
                    if (v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) {
                        RpgStatKey.fromKey(key).ifPresent(sk -> stats.put(sk, v.getAsDouble()));
                    }
                }
            }
            result.add(new TalentDef(id, unlockLevel, nameKey, descKey, Collections.unmodifiableMap(stats)));
        }
        return List.copyOf(result);
    }

    public ActionResult unlockTalent(PlayerRpgProfile profile, RpgDataRegistry registry, String talentId) {
        String specId = profile.classProgress().specializationId();
        if (specId.isBlank()) {
            return ActionResult.fail("realmbridge.m2.talent.no_spec", talentId, profile);
        }
        Optional<RpgClassData> specOpt = registry.findClass(specId);
        if (specOpt.isEmpty()) {
            return ActionResult.fail("realmbridge.m2.talent.no_spec", specId, profile);
        }

        TalentDef target = null;
        for (TalentDef def : parseTalents(specOpt.get())) {
            if (def.id().equals(talentId)) {
                target = def;
                break;
            }
        }
        if (target == null) {
            return ActionResult.fail("realmbridge.m2.talent.not_found", talentId, profile);
        }
        if (profile.level() < target.unlockLevel()) {
            return ActionResult.fail("realmbridge.m2.talent.level_too_low", "Lv." + target.unlockLevel(), profile);
        }
        if (profile.classProgress().unlockedTalents().contains(talentId)) {
            return ActionResult.fail("realmbridge.m2.talent.already_unlocked", talentId, profile);
        }
        int available = profile.classProgress().availableTalentPoints();
        if (available <= 0) {
            return ActionResult.fail("realmbridge.m2.talent.no_points", "0", profile);
        }

        List<String> nextUnlocked = new ArrayList<>(profile.classProgress().unlockedTalents());
        nextUnlocked.add(talentId);
        PlayerRpgProfile.ClassProgress nextCp = new PlayerRpgProfile.ClassProgress(
            profile.classProgress().archetypeId(),
            profile.classProgress().branchId(),
            specId,
            available - 1,
            List.copyOf(nextUnlocked)
        );
        PlayerRpgProfile updated = new PlayerRpgProfile(
            profile.basics(), nextCp, profile.flaskProgress(), profile.equipmentExtras(), profile.questState()
        );
        return ActionResult.ok("realmbridge.m2.talent.unlocked", talentId, updated);
    }

    /**
     * Zero-cost talent respec or low-gold specialization/branch respec (docs/01 §2).
     */
    public ActionResult respec(PlayerRpgProfile profile, RpgDataRegistry registry, RespecMode mode) {
        if (mode == null) {
            return ActionResult.fail("realmbridge.m2.respec.invalid_mode", "", profile);
        }
        long cost = switch (mode) {
            case TALENTS_ONLY -> RESPEC_TALENTS_GOLD_COST;
            case SPECIALIZATION -> RESPEC_SPECIALIZATION_GOLD_COST;
            case BRANCH -> RESPEC_BRANCH_GOLD_COST;
        };
        if (profile.basics().gold() < cost) {
            return ActionResult.fail("realmbridge.m2.class.insufficient_gold", String.valueOf(cost), profile);
        }

        PlayerRpgProfile.ClassProgress cp = profile.classProgress();
        int fullTalentPoints = totalTalentPointsForLevel(profile.level());

        PlayerRpgProfile.ClassProgress nextCp = switch (mode) {
            case TALENTS_ONLY -> new PlayerRpgProfile.ClassProgress(
                cp.archetypeId(), cp.branchId(), cp.specializationId(), fullTalentPoints, List.of()
            );
            case SPECIALIZATION -> new PlayerRpgProfile.ClassProgress(
                cp.archetypeId(), cp.branchId(), "", fullTalentPoints, List.of()
            );
            case BRANCH -> new PlayerRpgProfile.ClassProgress(
                cp.archetypeId(), "", "", fullTalentPoints, List.of()
            );
        };

        PlayerRpgProfile.Basics nextBasics = withGoldDelta(profile.basics(), -cost);
        PlayerRpgProfile updated = new PlayerRpgProfile(
            nextBasics, nextCp, profile.flaskProgress(), profile.equipmentExtras(), profile.questState()
        );
        return ActionResult.ok("realmbridge.m2.respec.success", mode.name().toLowerCase(Locale.ROOT), updated);
    }

    /**
     * Builds flat {@link StatModifier} entries for all unlocked specialization talents on a profile.
     */
    public static List<StatModifier> computeTalentStatModifiers(PlayerRpgProfile profile, RpgDataRegistry registry) {
        if (profile == null || registry == null) {
            return List.of();
        }
        String specId = profile.classProgress().specializationId();
        List<String> unlocked = profile.classProgress().unlockedTalents();
        if (specId.isBlank() || unlocked.isEmpty()) {
            return List.of();
        }
        Optional<RpgClassData> specOpt = registry.findClass(specId);
        if (specOpt.isEmpty()) {
            return List.of();
        }
        List<StatModifier> mods = new ArrayList<>();
        for (TalentDef talent : parseTalents(specOpt.get())) {
            if (!unlocked.contains(talent.id())) {
                continue;
            }
            for (var entry : talent.stats().entrySet()) {
                mods.add(StatModifier.flat(TALENT_STAT_SOURCE, entry.getKey(), entry.getValue()));
            }
        }
        return List.copyOf(mods);
    }

    public static void applyTalentModifiersToPlayer(
        ServerPlayer player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry
    ) {
        RpgStatContainer stats = RpgCombatManager.getInstance().getOrCreateStats(player);
        stats.setSourceModifiers(TALENT_STAT_SOURCE, computeTalentStatModifiers(profile, registry));
    }

    // -------------------------------------------------------------------------
    // ServerPlayer Action Entrypoints (called from C2S_SelectClassPacket)
    // -------------------------------------------------------------------------

    public ActionResult handleSelectArchetype(ServerPlayer player, String archetypeId) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        PlayerRpgProfile before = repo.load(player);
        boolean wasUnselected = before.classProgress().archetypeId().isBlank();

        ActionResult res = selectArchetype(before, registry, archetypeId);
        if (res.success()) {
            repo.save(player, res.updatedProfile());
            applyTalentModifiersToPlayer(player, res.updatedProfile(), registry);
            if (wasUnselected) {
                grantStarterGear(player, registry, archetypeId);
            }
            combatMgr.rebuildAndSyncProfile(player);
            player.level().playSound(
                null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.85F, 1.15F
            );
        }
        return res;
    }

    public ActionResult handleSelectBranch(ServerPlayer player, String branchId) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        ActionResult res = selectBranch(repo.load(player), registry, branchId);
        if (res.success()) {
            repo.save(player, res.updatedProfile());
            applyTalentModifiersToPlayer(player, res.updatedProfile(), registry);
            combatMgr.rebuildAndSyncProfile(player);
            player.level().playSound(
                null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.95F, 1.0F
            );
        }
        return res;
    }

    public ActionResult handleSelectSpecialization(ServerPlayer player, String specId) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        ActionResult res = selectSpecialization(repo.load(player), registry, specId);
        if (res.success()) {
            repo.save(player, res.updatedProfile());
            applyTalentModifiersToPlayer(player, res.updatedProfile(), registry);
            combatMgr.rebuildAndSyncProfile(player);
            player.level().playSound(
                null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.95F, 1.15F
            );
        }
        return res;
    }

    public ActionResult handleUnlockTalent(ServerPlayer player, String talentId) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        ActionResult res = unlockTalent(repo.load(player), registry, talentId);
        if (res.success()) {
            repo.save(player, res.updatedProfile());
            applyTalentModifiersToPlayer(player, res.updatedProfile(), registry);
            combatMgr.rebuildAndSyncProfile(player);
            player.level().playSound(
                null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.25F
            );
        }
        return res;
    }

    public ActionResult handleRespec(ServerPlayer player, RespecMode mode) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        ActionResult res = respec(repo.load(player), registry, mode);
        if (res.success()) {
            repo.save(player, res.updatedProfile());
            applyTalentModifiersToPlayer(player, res.updatedProfile(), registry);
            combatMgr.rebuildAndSyncProfile(player);
            player.level().playSound(
                null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.9F, 1.1F
            );
        }
        return res;
    }

    /**
     * Resolves the normalized flask appearance style ({@code "western"} or {@code "eastern"})
     * from a class system tag.
     */
    public static String resolveFlaskStyleForSystem(String system) {
        return "eastern".equalsIgnoreCase(system) ? "eastern" : "western";
    }

    private static void grantStarterGear(ServerPlayer player, RpgDataRegistry registry, String archetypeId) {
        Optional<RpgClassData> archOpt = registry.findClass(archetypeId);
        if (archOpt.isEmpty() || archOpt.get().rawJson() == null) {
            return;
        }
        JsonObject raw = archOpt.get().rawJson();
        Random rng = new Random(player.getRandom().nextLong());
        String starterWeapon = getStr(raw, "starter_weapon_id", "");
        String starterOffhand = getStr(raw, "starter_offhand_id", "");
        if (!starterWeapon.isBlank()) {
            ItemStack weapon = RpgEquipmentGenerator.createEquipmentStack(starterWeapon, RpgRarity.COMMON, 1, registry, rng);
            if (!weapon.isEmpty() && !player.getInventory().add(weapon)) {
                player.drop(weapon, false);
            }
        }
        if (!starterOffhand.isBlank()) {
            ItemStack offhand = RpgEquipmentGenerator.createEquipmentStack(starterOffhand, RpgRarity.COMMON, 1, registry, rng);
            if (!offhand.isEmpty() && !player.getInventory().add(offhand)) {
                player.drop(offhand, false);
            }
        }
    }

    private static PlayerRpgProfile withFlaskStyle(PlayerRpgProfile profile, String system) {
        String style = resolveFlaskStyleForSystem(system);
        PlayerRpgProfile.FlaskProgress fp = profile.flaskProgress();
        if (style.equals(fp.style())) {
            return profile;
        }
        PlayerRpgProfile.FlaskProgress updated = new PlayerRpgProfile.FlaskProgress(
            fp.charges(), fp.maxCharges(), fp.healRatio(), style
        );
        return new PlayerRpgProfile(
            profile.basics(), profile.classProgress(), updated, profile.equipmentExtras(), profile.questState()
        );
    }

    private static PlayerRpgProfile.Basics withGoldDelta(PlayerRpgProfile.Basics b, long delta) {
        long nextGold = Math.max(0L, b.gold() + delta);
        return new PlayerRpgProfile.Basics(
            b.level(), b.xp(), nextGold, b.ashenCrests(), b.taixuTokens(),
            b.dailyDoubleUsed(), b.lastDailyResetEpochDay()
        );
    }

    private static String getStr(JsonObject obj, String key, String fallback) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : fallback;
    }

    private static int getInt(JsonObject obj, String key, int fallback) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()
            ? obj.get(key).getAsInt() : fallback;
    }
}
