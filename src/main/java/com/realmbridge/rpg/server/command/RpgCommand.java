package com.realmbridge.rpg.server.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.entity.BossAlkasEntity;
import com.realmbridge.rpg.common.entity.BossMingyanEntity;
import com.realmbridge.rpg.common.entity.BossXuanxiaoEntity;
import com.realmbridge.rpg.common.entity.FlyingSwordProjEntity;
import com.realmbridge.rpg.common.entity.HolyFlamePillarEntity;
import com.realmbridge.rpg.common.entity.TaixuSteleEntity;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.registry.RpgEntities;
import com.realmbridge.rpg.server.combat.PlayerCombatState;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import com.realmbridge.rpg.server.world.M4ModuleRegistrar;
import java.util.Collection;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Registers {@code /rpg reload} and {@code /rpg debug ...} commands using MC 26.1.2 Brigadier permission checks.
 */
public final class RpgCommand {
    private RpgCommand() {}

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(
            Commands.literal("rpg")
                .then(Commands.literal("reload")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(ctx -> executeReload(ctx.getSource()))
                )
                .then(Commands.literal("admin")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("bootstrap_sample_world")
                        .executes(ctx -> executeBootstrapSampleWorld(ctx.getSource()))
                    )
                )
                .then(Commands.literal("debug")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("data")
                        .executes(ctx -> executeDebugData(ctx.getSource()))
                    )
                    .then(Commands.literal("profile")
                        .executes(ctx -> executeDebugProfile(ctx.getSource()))
                    )
                    .then(Commands.literal("refill")
                        .executes(ctx -> executeDebugRefill(ctx.getSource()))
                    )
                    .then(Commands.literal("setlevel")
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, PlayerRpgProfile.MAX_LEVEL))
                            .executes(ctx -> executeSetLevel(
                                ctx.getSource(),
                                IntegerArgumentType.getInteger(ctx, "level")
                            ))
                        )
                    )
                    .then(Commands.literal("setclass")
                        .then(Commands.argument("archetype", StringArgumentType.word())
                            .executes(ctx -> executeSetClass(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "archetype"), "", ""
                            ))
                            .then(Commands.argument("branch", StringArgumentType.word())
                                .executes(ctx -> executeSetClass(
                                    ctx.getSource(),
                                    StringArgumentType.getString(ctx, "archetype"),
                                    StringArgumentType.getString(ctx, "branch"), ""
                                ))
                                .then(Commands.argument("spec", StringArgumentType.word())
                                    .executes(ctx -> executeSetClass(
                                        ctx.getSource(),
                                        StringArgumentType.getString(ctx, "archetype"),
                                        StringArgumentType.getString(ctx, "branch"),
                                        StringArgumentType.getString(ctx, "spec")
                                    ))
                                )
                            )
                        )
                    )
                    .then(Commands.literal("damage")
                        .then(Commands.argument("baseAtk", DoubleArgumentType.doubleArg(0.0))
                            .then(Commands.argument("skillMult", DoubleArgumentType.doubleArg(0.0))
                                .then(Commands.argument("targetDef", DoubleArgumentType.doubleArg(0.0))
                                    .then(Commands.argument("targetLv", IntegerArgumentType.integer(1, 100))
                                        .then(Commands.argument("staggered", BoolArgumentType.bool())
                                            .executes(ctx -> executeDebugDamage(
                                                ctx.getSource(),
                                                DoubleArgumentType.getDouble(ctx, "baseAtk"),
                                                DoubleArgumentType.getDouble(ctx, "skillMult"),
                                                DoubleArgumentType.getDouble(ctx, "targetDef"),
                                                IntegerArgumentType.getInteger(ctx, "targetLv"),
                                                BoolArgumentType.getBool(ctx, "staggered")
                                            ))
                                        )
                                    )
                                )
                            )
                        )
                    )
                    .then(Commands.literal("spawn_alkas")
                        .executes(ctx -> executeSpawnAlkas(ctx.getSource()))
                    )
                    .then(Commands.literal("spawn_pillar")
                        .executes(ctx -> executeSpawnPillar(ctx.getSource()))
                    )
                    .then(Commands.literal("spawn_mingyan")
                        .executes(ctx -> executeSpawnMingyan(ctx.getSource()))
                    )
                    .then(Commands.literal("spawn_xuanxiao")
                        .executes(ctx -> executeSpawnXuanxiao(ctx.getSource()))
                    )
                    .then(Commands.literal("spawn_stele")
                        .executes(ctx -> executeSpawnStele(ctx.getSource()))
                    )
                    .then(Commands.literal("spawn_flying_sword")
                        .executes(ctx -> executeSpawnFlyingSword(ctx.getSource()))
                    )
                )
        );
    }

    private static int executeReload(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        Collection<String> selectedPacks = server.getPackRepository().getSelectedIds();
        source.sendSuccess(() -> Component.literal("[RealmBridge] Reloading RPG datapacks..."), true);
        server.reloadResources(selectedPacks).whenComplete((unused, err) -> {
            if (err != null) {
                source.sendFailure(Component.literal("[RealmBridge] Reload failed: " + err.getMessage()));
            } else {
                String summary = RpgDataManager.getCurrent().summaryString();
                source.sendSuccess(() -> Component.literal("[RealmBridge] Reload complete: " + summary), true);
            }
        });
        return 1;
    }

    private static int executeDebugData(CommandSourceStack source) {
        String summary = RpgDataManager.getCurrent().summaryString();
        source.sendSuccess(() -> Component.literal("[RealmBridge Data] " + summary), false);
        return 1;
    }

    private static int executeDebugProfile(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Must be run by a player."));
            return 0;
        }
        RpgCombatManager mgr = RpgCombatManager.getInstance();
        PlayerRpgProfile profile = mgr.getProfileRepository().load(player);
        RpgStatContainer stats = mgr.getOrCreateStats(player);
        PlayerCombatState combat = mgr.getOrCreateCombatState(player);

        String msg = String.format(
            "[RealmBridge Profile] Lv.%d | Class=%s/%s/%s | Solo=%s | HP=%.0f/%.0f | Stamina=%.0f/%.0f | %s=%.0f/%.0f | Flask=%d/%d | PhysAtk=%.1f MagicAtk=%.1f PhysDef=%.1f Crit=%.0f%%/%.0f%% CDR=%.0f%%",
            profile.level(),
            profile.classProgress().archetypeId(),
            profile.classProgress().branchId(),
            profile.classProgress().specializationId(),
            combat.isSoloStanceActive(),
            combat.getCurrentHp(), stats.getStat(RpgStatKey.MAX_HP),
            combat.getCurrentStamina(), stats.getStat(RpgStatKey.MAX_STAMINA),
            combat.getResourceId(), combat.getCurrentResource(), combat.getMaxResource(),
            profile.flaskProgress().charges(), profile.flaskProgress().maxCharges(),
            stats.getStat(RpgStatKey.PHYS_ATK),
            stats.getStat(RpgStatKey.MAGIC_ATK),
            stats.getStat(RpgStatKey.PHYS_DEF),
            stats.getStat(RpgStatKey.CRIT_RATE) * 100.0,
            stats.getStat(RpgStatKey.CRIT_DMG) * 100.0,
            stats.getStat(RpgStatKey.CDR) * 100.0
        );
        source.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private static int executeDebugRefill(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Must be run by a player."));
            return 0;
        }
        RpgCombatManager mgr = RpgCombatManager.getInstance();
        RpgStatContainer stats = mgr.getOrCreateStats(player);
        PlayerCombatState combat = mgr.getOrCreateCombatState(player);
        combat.refillAll(stats);
        PlayerRpgProfile updated = mgr.getProfileRepository().load(player).withRefilledFlasks();
        mgr.getProfileRepository().save(player, updated);
        mgr.rebuildAndSyncProfile(player);
        source.sendSuccess(() -> Component.literal("[RealmBridge] Refilled HP, Stamina, Resource, Cooldowns & Flasks."), false);
        return 1;
    }

    private static int executeSetLevel(CommandSourceStack source, int level) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Must be run by a player."));
            return 0;
        }
        RpgCombatManager mgr = RpgCombatManager.getInstance();
        PlayerRpgProfile updated = mgr.getProfileRepository().load(player).withLevel(level);
        mgr.getProfileRepository().save(player, updated);
        mgr.rebuildAndSyncProfile(player);
        source.sendSuccess(() -> Component.literal("[RealmBridge] Set RPG level to Lv." + level), false);
        return 1;
    }

    private static int executeSetClass(CommandSourceStack source, String archetype, String branch, String spec) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Must be run by a player."));
            return 0;
        }
        RpgCombatManager mgr = RpgCombatManager.getInstance();
        PlayerRpgProfile updated = mgr.getProfileRepository().load(player).withClassSelection(archetype, branch, spec);
        mgr.getProfileRepository().save(player, updated);
        mgr.rebuildAndSyncProfile(player);
        source.sendSuccess(() -> Component.literal(
            String.format("[RealmBridge] Class set to %s / %s / %s", archetype, branch, spec)
        ), false);
        return 1;
    }

    private static int executeDebugDamage(
        CommandSourceStack source,
        double baseAtk,
        double skillMult,
        double targetDef,
        int targetLv,
        boolean staggered
    ) {
        int attackerLv = source.getPlayer() != null
            ? RpgCombatManager.getInstance().getProfileRepository().load(source.getPlayer()).level()
            : 1;
        RpgDamageFormula.DamageResult res = RpgDamageFormula.calculateDamage(new RpgDamageFormula.DamageInput(
            baseAtk, skillMult, targetDef, 0.0, attackerLv, targetLv, 0.0, 0.0, false, 1.50, staggered, 0.0
        ));
        String msg = String.format(
            "[RealmBridge Damage] Final=%.2f (DefFactor=%.3f, Stagger=%.2fx, LevelFactor=%.2fx)",
            res.finalDamage(), res.defenseFactor(), res.staggerFactor(), res.levelFactor()
        );
        source.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private static int executeSpawnAlkas(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BossAlkasEntity boss = RpgEntities.BOSS_ALKAS.get().create(level, EntitySpawnReason.COMMAND);
        if (boss == null) {
            source.sendFailure(Component.literal("[RealmBridge] Failed to create boss_alkas entity."));
            return 0;
        }
        boss.setPos(source.getPosition().x, source.getPosition().y, source.getPosition().z);
        level.addFreshEntity(boss);
        source.sendSuccess(() -> Component.literal("[RealmBridge] Spawned Boss 1: Ashen Feather Lord Alkas."), true);
        return 1;
    }

    private static int executeSpawnPillar(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        HolyFlamePillarEntity pillar = RpgEntities.PROP_HOLY_FLAME_PILLAR.get().create(level, EntitySpawnReason.COMMAND);
        if (pillar == null) {
            source.sendFailure(Component.literal("[RealmBridge] Failed to create prop_holy_flame_pillar entity."));
            return 0;
        }
        pillar.setPos(source.getPosition().x, source.getPosition().y, source.getPosition().z);
        level.addFreshEntity(pillar);
        source.sendSuccess(() -> Component.literal("[RealmBridge] Spawned Holy Flame Pillar."), true);
        return 1;
    }

    private static int executeSpawnMingyan(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BossMingyanEntity boss = RpgEntities.BOSS_MINGYAN.get().create(level, EntitySpawnReason.COMMAND);
        if (boss == null) {
            source.sendFailure(Component.literal("[RealmBridge] Failed to create boss_mingyan entity."));
            return 0;
        }
        boss.setPos(source.getPosition().x, source.getPosition().y, source.getPosition().z);
        level.addFreshEntity(boss);
        source.sendSuccess(() -> Component.literal("[RealmBridge] Spawned Boss 2: Rift Dual-Phase Beast Mingyan."), true);
        return 1;
    }

    private static int executeSpawnXuanxiao(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BossXuanxiaoEntity boss = RpgEntities.BOSS_XUANXIAO.get().create(level, EntitySpawnReason.COMMAND);
        if (boss == null) {
            source.sendFailure(Component.literal("[RealmBridge] Failed to create boss_xuanxiao entity."));
            return 0;
        }
        boss.setPos(source.getPosition().x, source.getPosition().y, source.getPosition().z);
        level.addFreshEntity(boss);
        source.sendSuccess(() -> Component.literal("[RealmBridge] Spawned Boss 3: Taixu Sovereign Sword Spirit Xuanxiao."), true);
        return 1;
    }

    private static int executeSpawnStele(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        TaixuSteleEntity stele = RpgEntities.PROP_TAIXU_STELE.get().create(level, EntitySpawnReason.COMMAND);
        if (stele == null) {
            source.sendFailure(Component.literal("[RealmBridge] Failed to create prop_taixu_stele entity."));
            return 0;
        }
        stele.setPos(source.getPosition().x, source.getPosition().y, source.getPosition().z);
        level.addFreshEntity(stele);
        source.sendSuccess(() -> Component.literal("[RealmBridge] Spawned Taixu Sword Stele."), true);
        return 1;
    }

    private static int executeSpawnFlyingSword(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        FlyingSwordProjEntity sword = RpgEntities.PROJ_FLYING_SWORD.get().create(level, EntitySpawnReason.COMMAND);
        if (sword == null) {
            source.sendFailure(Component.literal("[RealmBridge] Failed to create proj_flying_sword entity."));
            return 0;
        }
        sword.setPos(source.getPosition().x, source.getPosition().y + 1.5, source.getPosition().z);
        level.addFreshEntity(sword);
        source.sendSuccess(() -> Component.literal("[RealmBridge] Spawned Flying Sword Projectile."), true);
        return 1;
    }

    private static int executeBootstrapSampleWorld(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos origin = BlockPos.containing(source.getPosition());
        int ops = M4ModuleRegistrar.bootstrapSampleWorld(level, origin);
        source.sendSuccess(() -> Component.literal(
            "[RealmBridge] Queued Starwave Nexus sample world generation (" + ops + " build ops) at " + origin.toShortString()
        ), true);
        return 1;
    }
}
