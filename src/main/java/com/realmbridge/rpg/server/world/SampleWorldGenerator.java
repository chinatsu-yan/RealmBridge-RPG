package com.realmbridge.rpg.server.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgWorldModels.NpcProfileData;
import com.realmbridge.rpg.common.entity.npc.RpgNpcEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Zero-config out-of-the-box singleplayer & admin sample adventure world generator.
 * Stagger-builds the dramatic East-meets-West Starwave Nexus (星澜交界城):
 * - Central Starwave Astrolabe Fountain with interlocking gilded Western & prismarine Eastern celestial arches
 * - Western Quarter: Gothic Paladin Mentor Sanctum + Pitched-roof Gothic Forge Hall with smoking chimney
 * - Eastern Quarter: Two-tier upturned-eave Qinglan Pagoda with blooming Cherry Blossoms + Lotus Spirit Spring Pavilion
 * - Ornate Dual-Realm Guild Bounty Pavilion
 * - Towering 11-block Twin Dungeon Portals (Ashen Sanctum Gothic Cathedral Arch & Taixu Cloud-Jade Torii Sword Gate)
 * - 3 Themed Wild Outposts, World Boss Mingyan Dual-Phase Crater Altar, and all 9 core NPCs.
 * Persists completion state via {@link SampleWorldData} so existing builds are never overwritten unintentionally.
 */
public final class SampleWorldGenerator {
    private static final int MAX_OPS_PER_TICK = 1024;
    private static final int PLAZA_RADIUS = 46;
    private static final int PLAZA_CLEAR_HEIGHT = 22;

    private static final SampleWorldGenerator INSTANCE = new SampleWorldGenerator();

    private record BlockOp(BlockPos pos, BlockState state) {}

    private record PendingBuild(
        ServerLevel level,
        BlockPos hubOrigin,
        Queue<BlockOp> blockOps,
        List<Runnable> postActions
    ) {}

    private final Map<String, PendingBuild> activeBuilds = new ConcurrentHashMap<>();

    public static SampleWorldGenerator getInstance() {
        return INSTANCE;
    }

    /**
     * Public static entrypoint for {@code /rpg admin bootstrap_sample_world} (clean forced rebuild).
     */
    public static int bootstrapSampleWorld(ServerLevel level, BlockPos origin) {
        return INSTANCE.startBootstrap(level, origin, true);
    }

    /**
     * Starts staggered sample world construction around {@code origin}.
     * Returns the number of queued block operations (0 if already generated and {@code forceRebuild == false}).
     */
    public int startBootstrap(ServerLevel level, BlockPos origin, boolean forceRebuild) {
        if (level == null || origin == null) {
            return 0;
        }
        SampleWorldData data = SampleWorldData.get(level);
        if (data.isGenerated() && !forceRebuild) {
            ensureCityNpcsPresent(level, data.getHubOrigin());
            return 0;
        }

        BlockPos safeOrigin = new BlockPos(
            origin.getX(),
            Math.max(level.getMinY() + 16, Math.min(level.getMaxY() - 36, origin.getY())),
            origin.getZ()
        );

        // Build immediate 15x19 center landing pad synchronously so players never fall
        buildImmediateLandingPad(level, safeOrigin);

        Queue<BlockOp> ops = new ArrayDeque<>(32768);
        List<Runnable> postActions = new ArrayList<>();

        // 1. Plaza ground + full y+22 airspace clear (prevents any floating debris on rebuild)
        enqueueStarwavePlaza(ops, safeOrigin);
        // 2. Central Astrolabe Fountain + Main Waystone + Interlocking Celestial Arches
        enqueueCenterAstrolabeFountain(ops, safeOrigin);
        // 3. Western Quarter: Paladin Mentor Sanctum + Gothic Forge Hall
        enqueueWesternQuarter(ops, safeOrigin);
        // 4. Eastern Quarter: Qinglan Two-Tier Pagoda + Cherry Blossoms + Lotus Spirit Spring Pavilion
        enqueueEasternQuarter(ops, safeOrigin);
        // 5. Dual-Realm Bounty Pavilion ([0, 0, 24])
        enqueueBountyPavilion(ops, safeOrigin.offset(0, 0, 24));
        // 6. Towering Twin Dungeon Portals & Quartermaster Dais
        enqueueDungeonPortalPlaza(ops, safeOrigin);
        // 7. Cardinal Gateways & Roadway Signposts
        enqueueCardinalGateways(level, ops, postActions, safeOrigin);

        // Spawn all 9 core NPCs, themed wild outposts & World Boss Mingyan Dual-Phase Crater after plaza completes
        postActions.add(() -> ensureAllNpcsAndOutposts(level, safeOrigin));

        data.markGenerated(safeOrigin, level.getGameTime());
        if (level.dimension().equals(Level.OVERWORLD)) {
            BlockPos spawnPos = safeOrigin.offset(0, 1, 6);
            level.setRespawnData(new LevelData.RespawnData(GlobalPos.of(level.dimension(), spawnPos), 180.0F, 0.0F));
        }

        String key = level.dimension().identifier().toString();
        this.activeBuilds.put(key, new PendingBuild(level, safeOrigin, ops, postActions));
        RpgMod.LOGGER.info("Queued Starwave Nexus sample world build at {} ({} block ops)", safeOrigin, ops.size());
        return ops.size();
    }

    /**
     * Zero-config singleplayer auto-bootstrap on very first login to a new Overworld save.
     */
    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        ServerLevel overworld = level.getServer().getLevel(Level.OVERWORLD);
        if (overworld == null) {
            return;
        }

        SampleWorldData data = SampleWorldData.get(overworld);
        if (!data.isGenerated()) {
            int surfaceY = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            int hubY = Math.max(64, Math.min(108, surfaceY));
            BlockPos hubOrigin = new BlockPos(0, hubY, 0);
            startBootstrap(overworld, hubOrigin, false);

            // Place brand-new adventurer safely onto Starwave Nexus Plaza facing the Astrolabe Fountain
            player.teleportTo(overworld, hubOrigin.getX() + 0.5, hubOrigin.getY() + 1.1, hubOrigin.getZ() + 6.5,
                Set.of(), 180.0F, 0.0F, false);
            player.sendSystemMessage(Component.literal("══════════════════════════════════════").withStyle(ChatFormatting.GOLD));
            player.sendSystemMessage(Component.literal("✦ 欢迎来到《交汇边界 · 星澜交界城》（单机零配置示例世界）")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            player.sendSystemMessage(Component.literal("• 广场正在分帧生成星仪喷泉、哥特锻造厅、青岚重檐阁、双副本巨门与 9 位核心 NPC。")
                .withStyle(ChatFormatting.AQUA));
            player.sendSystemMessage(Component.literal("• 按 [J] 打开任务日志与传送碑，右键导师/商人开启主线与单机悬赏循环！")
                .withStyle(ChatFormatting.YELLOW));
            player.sendSystemMessage(Component.literal("══════════════════════════════════════").withStyle(ChatFormatting.GOLD));
        } else {
            ensureCityNpcsPresent(overworld, data.getHubOrigin());
        }
    }

    @SubscribeEvent
    public void onServerTickPost(ServerTickEvent.Post event) {
        if (this.activeBuilds.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }
        List<String> finished = new ArrayList<>();
        for (Map.Entry<String, PendingBuild> entry : this.activeBuilds.entrySet()) {
            PendingBuild build = entry.getValue();
            int processed = 0;
            while (processed < MAX_OPS_PER_TICK && !build.blockOps().isEmpty()) {
                BlockOp op = build.blockOps().poll();
                if (op != null) {
                    build.level().setBlock(op.pos(), op.state(), 2);
                    processed++;
                }
            }
            if (build.blockOps().isEmpty()) {
                for (Runnable action : build.postActions()) {
                    try {
                        action.run();
                    } catch (Exception ex) {
                        RpgMod.LOGGER.error("Error running sample world post-build action", ex);
                    }
                }
                finished.add(entry.getKey());
            }
        }
        for (String key : finished) {
            this.activeBuilds.remove(key);
        }
    }

    // -------------------------------------------------------------------------
    // 1. Immediate Safe Pad & Starwave Grand Plaza (East-Meets-West Paving)
    // -------------------------------------------------------------------------

    private void buildImmediateLandingPad(ServerLevel level, BlockPos origin) {
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 11; dz++) {
                level.setBlock(origin.offset(dx, -2, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                level.setBlock(origin.offset(dx, -1, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                boolean accent = (dx == 0 || dz == 0 || Math.abs(dx) == 7);
                level.setBlock(origin.offset(dx, 0, dz),
                    accent ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 2);
                for (int dy = 1; dy <= 12; dy++) {
                    level.setBlock(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    private void enqueueStarwavePlaza(Queue<BlockOp> ops, BlockPos origin) {
        BlockState darkStone = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState deepslateBrick = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState deepslateTile = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState prismarine = Blocks.PRISMARINE_BRICKS.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState wall = Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        int clearRadius = PLAZA_RADIUS + 2;
        for (int dx = -clearRadius; dx <= clearRadius; dx++) {
            for (int dz = -clearRadius; dz <= clearRadius; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq > clearRadius * clearRadius) {
                    continue;
                }
                double dist = Math.sqrt(distSq);

                // Clear airspace up to y+22 over the plaza & rim buffer so tall spires never clip into terrain
                int clearTop = dist <= PLAZA_RADIUS ? PLAZA_CLEAR_HEIGHT : 16;
                for (int dy = 1; dy <= clearTop; dy++) {
                    ops.add(new BlockOp(origin.offset(dx, dy, dz), air));
                }

                if (distSq > PLAZA_RADIUS * PLAZA_RADIUS) {
                    continue;
                }

                // Deep foundation skirt (3 layers below floor)
                ops.add(new BlockOp(origin.offset(dx, -3, dz), deepslateBrick));
                ops.add(new BlockOp(origin.offset(dx, -2, dz), deepslateBrick));
                ops.add(new BlockOp(origin.offset(dx, -1, dz), deepslateBrick));

                // East-meets-West patterned plaza paving
                BlockState floor = ((dx + dz) & 1) == 0 ? darkStone : deepslateTile;
                boolean onCardinalRoad = Math.abs(dx) <= 2 || Math.abs(dz) <= 2;
                boolean onDiagonal = Math.abs(Math.abs(dx) - Math.abs(dz)) <= 1 && dist > 8 && dist < 40;
                boolean onInnerRing = Math.abs(dist - 14.0) < 0.85 || Math.abs(dist - 30.0) < 0.85;
                boolean onOuterRim = dist >= PLAZA_RADIUS - 1.5;

                if (onOuterRim) {
                    floor = deepslateBrick;
                } else if (onInnerRing) {
                    if (dx % 4 == 0 || dz % 4 == 0) {
                        floor = seaLantern;
                    } else {
                        floor = dx < 0 ? gold : prismarine;
                    }
                } else if (onCardinalRoad) {
                    if (dx == 0 || dz == 0) {
                        floor = (Math.abs(dx + dz) % 6 == 0) ? seaLantern : quartz;
                    } else {
                        floor = deepslateBrick;
                    }
                } else if (onDiagonal) {
                    floor = dx < 0 ? Blocks.STONE_BRICKS.defaultBlockState() : quartz;
                }
                ops.add(new BlockOp(origin.offset(dx, 0, dz), floor));

                // Perimeter balustrade with open N/S/E/W 9-block grand roads and open North Dungeon Portal Vista
                boolean inNorthPortalVista = dz <= -39 && Math.abs(dx) <= 19;
                if (onOuterRim && Math.abs(dx) > 4 && Math.abs(dz) > 4 && !inNorthPortalVista) {
                    ops.add(new BlockOp(origin.offset(dx, 1, dz), wall));
                    if (Math.floorMod(dx + dz, 7) == 0) {
                        ops.add(new BlockOp(origin.offset(dx, 1, dz),
                            dx < 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.QUARTZ_PILLAR.defaultBlockState()));
                        ops.add(new BlockOp(origin.offset(dx, 2, dz),
                            dx < 0 ? Blocks.STONE_BRICK_WALL.defaultBlockState() : Blocks.PRISMARINE_WALL.defaultBlockState()));
                        ops.add(new BlockOp(origin.offset(dx, 3, dz),
                            dx < 0 ? Blocks.LANTERN.defaultBlockState() : Blocks.SOUL_LANTERN.defaultBlockState()));
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 2. Central Starwave Astrolabe Fountain ([0, 0, 0])
    // -------------------------------------------------------------------------

    private void enqueueCenterAstrolabeFountain(Queue<BlockOp> ops, BlockPos origin) {
        BlockState prismarine = Blocks.PRISMARINE_BRICKS.defaultBlockState();
        BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
        BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState quartzPillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        BlockState chiseledQuartz = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState amethyst = Blocks.AMETHYST_BLOCK.defaultBlockState();
        BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState glowstone = Blocks.GLOWSTONE.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState chain = Blocks.IRON_CHAIN.defaultBlockState();
        BlockState endRodUp = Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP);

        // Multi-tier circular water basin (radius 5) with stepped prismarine/quartz rim
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 > 29) {
                    continue;
                }
                if (r2 >= 20) {
                    // Outer stepped coping rim (radius ~4.5..5.4)
                    Block rimStairBlock = dx < 0 ? Blocks.STONE_BRICK_STAIRS : Blocks.PRISMARINE_BRICK_STAIRS;
                    ops.add(new BlockOp(origin.offset(dx, 0, dz), dx < 0 ? Blocks.STONE_BRICKS.defaultBlockState() : prismarine));
                    if (Math.abs(dx) == 5 || Math.abs(dz) == 5) {
                        Direction outDir = outwardHorizontal(dx, dz);
                        ops.add(new BlockOp(origin.offset(dx, 1, dz), stair(rimStairBlock, outDir.getOpposite(), Half.BOTTOM)));
                    } else {
                        ops.add(new BlockOp(origin.offset(dx, 1, dz), slab(Blocks.SMOOTH_QUARTZ_SLAB, SlabType.BOTTOM)));
                    }
                } else if (r2 >= 13) {
                    // Inner basin wall ring
                    BlockState wallTile = (dx == 0 || dz == 0) ? gold : (dx < 0 ? quartz : prismarine);
                    ops.add(new BlockOp(origin.offset(dx, 0, dz), darkPrismarine));
                    ops.add(new BlockOp(origin.offset(dx, 1, dz), wallTile));
                    if (Math.abs(dx) == 4 || Math.abs(dz) == 4) {
                        ops.add(new BlockOp(origin.offset(dx, 2, dz), slab(Blocks.SMOOTH_QUARTZ_SLAB, SlabType.BOTTOM)));
                    }
                } else if (r2 >= 3) {
                    // Backlit water basin floor + sparkling water
                    boolean lightSpot = ((dx + dz) & 1) == 0;
                    ops.add(new BlockOp(origin.offset(dx, 0, dz), lightSpot ? seaLantern : darkPrismarine));
                    ops.add(new BlockOp(origin.offset(dx, 1, dz), water));
                } else {
                    // Center stepped pedestal island (r2 <= 2)
                    ops.add(new BlockOp(origin.offset(dx, 0, dz), quartz));
                    if (dx != 0 || dz != 0) {
                        Direction outDir = outwardHorizontal(dx, dz);
                        ops.add(new BlockOp(origin.offset(dx, 1, dz),
                            (dx == 0 || dz == 0)
                                ? stair(Blocks.SMOOTH_QUARTZ_STAIRS, outDir.getOpposite(), Half.BOTTOM)
                                : slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.BOTTOM)));
                    }
                }
            }
        }

        // Central Starwave Main Waystone Spire rising cleanly to y+12 (Lodestone preserved at [0, 2, 0]!)
        ops.add(new BlockOp(origin.offset(0, 1, 0), chiseledQuartz));
        ops.add(new BlockOp(origin.offset(0, 2, 0), Blocks.LODESTONE.defaultBlockState()));
        ops.add(new BlockOp(origin.offset(0, 3, 0), gold));
        ops.add(new BlockOp(origin.offset(0, 4, 0), quartzPillar));
        ops.add(new BlockOp(origin.offset(0, 5, 0), chiseledQuartz));
        ops.add(new BlockOp(origin.offset(0, 6, 0), seaLantern));
        ops.add(new BlockOp(origin.offset(0, 7, 0), amethyst));
        ops.add(new BlockOp(origin.offset(0, 8, 0), amethyst));
        ops.add(new BlockOp(origin.offset(0, 9, 0), seaLantern));
        ops.add(new BlockOp(origin.offset(0, 10, 0), amethyst));
        ops.add(new BlockOp(origin.offset(0, 11, 0), endRodUp));
        ops.add(new BlockOp(origin.offset(0, 12, 0), endRodUp));

        // Floating celestial End Rod prongs orbiting the Amethyst crystal core at y+7..8
        ops.add(new BlockOp(origin.offset(1, 7, 0), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST)));
        ops.add(new BlockOp(origin.offset(-1, 7, 0), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.WEST)));
        ops.add(new BlockOp(origin.offset(0, 7, 1), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH)));
        ops.add(new BlockOp(origin.offset(0, 7, -1), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH)));

        // Four Corner Astrolabe Piers at (±6, ±6) supporting TWO interlocking diagonal celestial arches!
        int[][] westernPiers = {{-6, -6}, {6, 6}};
        for (int[] c : westernPiers) {
            ops.add(new BlockOp(origin.offset(c[0], 1, c[1]), Blocks.CHISELED_STONE_BRICKS.defaultBlockState()));
            ops.add(new BlockOp(origin.offset(c[0], 2, c[1]), quartzPillar));
            ops.add(new BlockOp(origin.offset(c[0], 3, c[1]), gold));
            ops.add(new BlockOp(origin.offset(c[0], 4, c[1]), quartzPillar));
            ops.add(new BlockOp(origin.offset(c[0], 5, c[1]), quartzPillar));
            ops.add(new BlockOp(origin.offset(c[0], 6, c[1]), gold));
            // Hanging lantern bracket facing inward
            int inX = c[0] > 0 ? c[0] - 1 : c[0] + 1;
            ops.add(new BlockOp(origin.offset(inX, 6, c[1]), slab(Blocks.SMOOTH_QUARTZ_SLAB, SlabType.TOP)));
            ops.add(new BlockOp(origin.offset(inX, 5, c[1]), chain));
            ops.add(new BlockOp(origin.offset(inX, 4, c[1]), hangingLantern(Blocks.LANTERN)));
        }

        int[][] easternPiers = {{6, -6}, {-6, 6}};
        for (int[] c : easternPiers) {
            ops.add(new BlockOp(origin.offset(c[0], 1, c[1]), darkPrismarine));
            ops.add(new BlockOp(origin.offset(c[0], 2, c[1]), prismarine));
            ops.add(new BlockOp(origin.offset(c[0], 3, c[1]), amethyst));
            ops.add(new BlockOp(origin.offset(c[0], 4, c[1]), prismarine));
            ops.add(new BlockOp(origin.offset(c[0], 5, c[1]), prismarine));
            ops.add(new BlockOp(origin.offset(c[0], 6, c[1]), seaLantern));
            int inX = c[0] > 0 ? c[0] - 1 : c[0] + 1;
            ops.add(new BlockOp(origin.offset(inX, 6, c[1]), slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.TOP)));
            ops.add(new BlockOp(origin.offset(inX, 5, c[1]), chain));
            ops.add(new BlockOp(origin.offset(inX, 4, c[1]), hangingLantern(Blocks.SOUL_LANTERN)));
        }

        // Arch 1: Warm Gilded Western Celestial Arc (NW [-6,-6] -> SE [+6,+6], peaks at y+11)
        for (int t = -5; t <= 5; t++) {
            int ay = (int) Math.round(11.0 - 0.145 * t * t);
            BlockState archTile = (Math.abs(t) == 3) ? glowstone : ((t % 2 == 0) ? gold : quartz);
            ops.add(new BlockOp(origin.offset(t, ay, t), archTile));
            if (Math.abs(t) <= 4 && t != 0) {
                ops.add(new BlockOp(origin.offset(t, ay - 1, t), slab(Blocks.SMOOTH_QUARTZ_SLAB, SlabType.TOP)));
            }
            if (Math.abs(t) == 4) {
                ops.add(new BlockOp(origin.offset(t, ay + 1, t), endRodUp));
            }
        }

        // Arch 2: Glowing Prismarine/Amethyst Eastern Celestial Arc (NE [+6,-6] -> SW [-6,+6], peaks at y+13)
        for (int t = -5; t <= 5; t++) {
            int ay = (int) Math.round(13.0 - 0.195 * t * t);
            BlockState archTile = (t == 0) ? seaLantern : ((Math.abs(t) == 2 || Math.abs(t) == 4) ? amethyst : prismarine);
            ops.add(new BlockOp(origin.offset(t, ay, -t), archTile));
            if (Math.abs(t) <= 4 && t != 0) {
                ops.add(new BlockOp(origin.offset(t, ay - 1, -t), slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.TOP)));
            }
            if (Math.abs(t) == 3 || t == 0) {
                ops.add(new BlockOp(origin.offset(t, ay + 1, -t), endRodUp));
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Western Quarter: Paladin Mentor Sanctum & Gothic Forge Hall
    // -------------------------------------------------------------------------

    private void enqueueWesternQuarter(Queue<BlockOp> ops, BlockPos origin) {
        enqueuePaladinMentorSanctum(ops, origin.offset(-28, 0, 12));
        enqueueGothicForgeHall(ops, origin.offset(-18, 0, -22));
    }

    private void enqueuePaladinMentorSanctum(Queue<BlockOp> ops, BlockPos base) {
        BlockState stoneBrick = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState chiseledStone = Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState wall = Blocks.STONE_BRICK_WALL.defaultBlockState();
        BlockState chain = Blocks.IRON_CHAIN.defaultBlockState();

        // Stepped stone-brick dais & royal red/gold carpet (NPC stands cleanly at base + (0, 1, 0))
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                boolean outerStep = Math.abs(dx) == 5 || Math.abs(dz) == 5;
                boolean goldRim = !outerStep && (Math.abs(dx) == 4 || Math.abs(dz) == 4);
                if (outerStep) {
                    if (Math.abs(dx) == 5 && Math.abs(dz) == 5) {
                        ops.add(new BlockOp(base.offset(dx, 0, dz), chiseledStone));
                    } else {
                        Direction out = outwardHorizontal(dx, dz);
                        ops.add(new BlockOp(base.offset(dx, 0, dz), stair(Blocks.STONE_BRICK_STAIRS, out.getOpposite(), Half.BOTTOM)));
                    }
                } else {
                    ops.add(new BlockOp(base.offset(dx, 0, dz), goldRim ? gold : stoneBrick));
                    if (!goldRim && Math.abs(dx) <= 2 && Math.abs(dz) <= 2) {
                        boolean borderCarpet = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        ops.add(new BlockOp(base.offset(dx, 1, dz),
                            borderCarpet ? Blocks.YELLOW_CARPET.defaultBlockState() : Blocks.RED_CARPET.defaultBlockState()));
                    }
                }
            }
        }
        // Royal red runner extending East toward the plaza entrance
        for (int dx = 3; dx <= 4; dx++) {
            ops.add(new BlockOp(base.offset(dx, 1, 0), Blocks.RED_CARPET.defaultBlockState()));
        }

        // 4 Tall Gothic Corner Piers (y = 1..9) + Royal Wall Banners
        int[][] piers = {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}};
        for (int[] c : piers) {
            ops.add(new BlockOp(base.offset(c[0], 1, c[1]), chiseledStone));
            for (int dy = 2; dy <= 5; dy++) {
                ops.add(new BlockOp(base.offset(c[0], dy, c[1]), stoneBrick));
            }
            ops.add(new BlockOp(base.offset(c[0], 6, c[1]), gold));
            ops.add(new BlockOp(base.offset(c[0], 7, c[1]), chiseledStone));
            ops.add(new BlockOp(base.offset(c[0], 8, c[1]), wall));
            ops.add(new BlockOp(base.offset(c[0], 9, c[1]), Blocks.LANTERN.defaultBlockState()));

            // Crimson & gold banners on inward faces
            Direction inwardX = c[0] < 0 ? Direction.EAST : Direction.WEST;
            ops.add(new BlockOp(base.offset(c[0] + inwardX.getStepX(), 4, c[1]), wallBanner(Blocks.RED_WALL_BANNER, inwardX)));
            Direction inwardZ = c[1] < 0 ? Direction.SOUTH : Direction.NORTH;
            ops.add(new BlockOp(base.offset(c[0], 4, c[1] + inwardZ.getStepZ()), wallBanner(Blocks.YELLOW_WALL_BANNER, inwardZ)));
        }

        // 4 Gothic Pointed Stone-Brick Arches spanning N/S/E/W between corner piers + hanging lanterns on chains
        for (int side : new int[]{-4, 4}) {
            // North & South arches (along X)
            ops.add(new BlockOp(base.offset(-3, 5, side), stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST, Half.TOP)));
            ops.add(new BlockOp(base.offset(3, 5, side), stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST, Half.TOP)));
            ops.add(new BlockOp(base.offset(-3, 6, side), stoneBrick));
            ops.add(new BlockOp(base.offset(3, 6, side), stoneBrick));
            ops.add(new BlockOp(base.offset(-2, 6, side), stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST, Half.TOP)));
            ops.add(new BlockOp(base.offset(2, 6, side), stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST, Half.TOP)));
            ops.add(new BlockOp(base.offset(-2, 7, side), stoneBrick));
            ops.add(new BlockOp(base.offset(2, 7, side), stoneBrick));
            ops.add(new BlockOp(base.offset(-1, 7, side), stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST, Half.TOP)));
            ops.add(new BlockOp(base.offset(1, 7, side), stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST, Half.TOP)));
            ops.add(new BlockOp(base.offset(-1, 8, side), stoneBrick));
            ops.add(new BlockOp(base.offset(1, 8, side), stoneBrick));
            ops.add(new BlockOp(base.offset(0, 8, side), gold));
            ops.add(new BlockOp(base.offset(0, 9, side), slab(Blocks.STONE_BRICK_SLAB, SlabType.BOTTOM)));
            ops.add(new BlockOp(base.offset(0, 7, side), chain));
            ops.add(new BlockOp(base.offset(0, 6, side), hangingLantern(Blocks.LANTERN)));

            // West & East arches (along Z)
            ops.add(new BlockOp(base.offset(side, 5, -3), stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, Half.TOP)));
            ops.add(new BlockOp(base.offset(side, 5, 3), stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.TOP)));
            ops.add(new BlockOp(base.offset(side, 6, -3), stoneBrick));
            ops.add(new BlockOp(base.offset(side, 6, 3), stoneBrick));
            ops.add(new BlockOp(base.offset(side, 6, -2), stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, Half.TOP)));
            ops.add(new BlockOp(base.offset(side, 6, 2), stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.TOP)));
            ops.add(new BlockOp(base.offset(side, 7, -2), stoneBrick));
            ops.add(new BlockOp(base.offset(side, 7, 2), stoneBrick));
            ops.add(new BlockOp(base.offset(side, 7, -1), stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, Half.TOP)));
            ops.add(new BlockOp(base.offset(side, 7, 1), stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.TOP)));
            ops.add(new BlockOp(base.offset(side, 8, -1), stoneBrick));
            ops.add(new BlockOp(base.offset(side, 8, 1), stoneBrick));
            ops.add(new BlockOp(base.offset(side, 8, 0), gold));
            ops.add(new BlockOp(base.offset(side, 9, 0), slab(Blocks.STONE_BRICK_SLAB, SlabType.BOTTOM)));
            ops.add(new BlockOp(base.offset(side, 7, 0), chain));
            ops.add(new BlockOp(base.offset(side, 6, 0), hangingLantern(Blocks.LANTERN)));
        }

        // Cross-ribbed Gothic canopy vault meeting at central glowing boss + chain chandelier
        for (int i = -3; i <= 3; i++) {
            int ribY = (Math.abs(i) <= 1) ? 9 : 8;
            ops.add(new BlockOp(base.offset(i, ribY, 0), stoneBrick));
            ops.add(new BlockOp(base.offset(0, ribY, i), stoneBrick));
        }
        ops.add(new BlockOp(base.offset(0, 9, 0), Blocks.GLOWSTONE.defaultBlockState()));
        ops.add(new BlockOp(base.offset(0, 10, 0), gold));
        ops.add(new BlockOp(base.offset(0, 11, 0), wall));
        ops.add(new BlockOp(base.offset(0, 8, 0), chain));
        ops.add(new BlockOp(base.offset(0, 7, 0), chain));
        ops.add(new BlockOp(base.offset(0, 6, 0), hangingLantern(Blocks.LANTERN)));
    }

    private void enqueueGothicForgeHall(Queue<BlockOp> ops, BlockPos base) {
        BlockState blackstoneBrick = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState deepslateBrick = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState chiseledDeepslate = Blocks.CHISELED_DEEPSLATE.defaultBlockState();
        BlockState darkPlank = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState darkLog = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
        BlockState chain = Blocks.IRON_CHAIN.defaultBlockState();
        BlockState ironBars = Blocks.IRON_BARS.defaultBlockState();

        // Heavy forge stone floor (NPC stands cleanly at base + (0, 1, 0))
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                boolean rim = Math.abs(dx) == 5 || Math.abs(dz) == 5;
                ops.add(new BlockOp(base.offset(dx, 0, dz), rim ? deepslateBrick : blackstoneBrick));
            }
        }

        // 4 Heavy Corner Columns (y = 1..5) + Timber Crossbeams
        for (int[] c : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) {
            ops.add(new BlockOp(base.offset(c[0], 1, c[1]), chiseledDeepslate));
            for (int dy = 2; dy <= 4; dy++) {
                ops.add(new BlockOp(base.offset(c[0], dy, c[1]), deepslateBrick));
            }
            ops.add(new BlockOp(base.offset(c[0], 5, c[1]), darkLog));
        }

        // Arched open bays on South (+4), East (+4), West (-4)
        for (int dx = -3; dx <= 3; dx++) {
            ops.add(new BlockOp(base.offset(dx, 5, 4), pillar(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X)));
            ops.add(new BlockOp(base.offset(dx, 5, -4), pillar(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X)));
        }
        for (int dz = -3; dz <= 3; dz++) {
            ops.add(new BlockOp(base.offset(-4, 5, dz), pillar(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z)));
            ops.add(new BlockOp(base.offset(4, 5, dz), pillar(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z)));
        }
        // Decorative arch spandrels framing open bays
        ops.add(new BlockOp(base.offset(-3, 4, 4), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.WEST, Half.TOP)));
        ops.add(new BlockOp(base.offset(3, 4, 4), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.EAST, Half.TOP)));
        ops.add(new BlockOp(base.offset(4, 4, -3), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH, Half.TOP)));
        ops.add(new BlockOp(base.offset(4, 4, 3), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH, Half.TOP)));
        ops.add(new BlockOp(base.offset(-4, 4, -3), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH, Half.TOP)));
        ops.add(new BlockOp(base.offset(-4, 4, 3), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH, Half.TOP)));

        // Low forge balustrade & iron grate along West wall
        for (int dz = -2; dz <= 2; dz++) {
            ops.add(new BlockOp(base.offset(-4, 1, dz), Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState()));
            if (Math.abs(dz) == 1) {
                ops.add(new BlockOp(base.offset(-4, 2, dz), ironBars));
            }
        }

        // North Hearth Back Wall (dz = -4) with glowing recessed forge & functional crafting stations
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = 1; dy <= 4; dy++) {
                if (dx == -2 && dy <= 2) {
                    continue; // open hearth mouth
                }
                ops.add(new BlockOp(base.offset(dx, dy, -4), (dy == 1) ? chiseledDeepslate : deepslateBrick));
            }
        }
        // Glowing forge hearth fire + iron grate
        ops.add(new BlockOp(base.offset(-2, 0, -4), Blocks.MAGMA_BLOCK.defaultBlockState()));
        ops.add(new BlockOp(base.offset(-2, 1, -4), Blocks.CAMPFIRE.defaultBlockState()));
        ops.add(new BlockOp(base.offset(-2, 2, -4), ironBars));
        ops.add(new BlockOp(base.offset(2, 2, -4), Blocks.GLOWSTONE.defaultBlockState()));
        ops.add(new BlockOp(base.offset(2, 2, -3), ironBars));

        // Working Blacksmith Stations (dz = -3)
        ops.add(new BlockOp(base.offset(-3, 1, -3),
            Blocks.BLAST_FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH)));
        ops.add(new BlockOp(base.offset(-1, 1, -3),
            Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, Direction.EAST)));
        ops.add(new BlockOp(base.offset(1, 1, -3), Blocks.SMITHING_TABLE.defaultBlockState()));
        ops.add(new BlockOp(base.offset(3, 1, -3), Blocks.BARREL.defaultBlockState()));
        ops.add(new BlockOp(base.offset(3, 2, -3), Blocks.LANTERN.defaultBlockState()));

        // Pitched Gable Roof (ridge runs East-West along dz = 0, overhanging dx in [-6..6], dz in [-5..5])
        for (int dx = -6; dx <= 6; dx++) {
            boolean gableEdge = Math.abs(dx) == 6;
            Block slopeBlock = gableEdge ? Blocks.DARK_OAK_STAIRS : Blocks.DEEPSLATE_TILE_STAIRS;
            for (int step = 0; step <= 4; step++) {
                int ry = 5 + step;
                int northZ = -5 + step;
                int southZ = 5 - step;
                ops.add(new BlockOp(base.offset(dx, ry, northZ), stair(slopeBlock, Direction.SOUTH, Half.BOTTOM)));
                ops.add(new BlockOp(base.offset(dx, ry, southZ), stair(slopeBlock, Direction.NORTH, Half.BOTTOM)));
                // Gable infill triangles on East/West ends (dx = ±4)
                if (Math.abs(dx) == 4 && step >= 1) {
                    for (int gz = northZ + 1; gz <= southZ - 1; gz++) {
                        ops.add(new BlockOp(base.offset(dx, ry, gz),
                            (gz == 0 && step == 2) ? Blocks.GLOWSTONE.defaultBlockState() : darkPlank));
                    }
                }
            }
            // Overhanging Ridge Spine at dz = 0, y = 10
            ops.add(new BlockOp(base.offset(dx, 10, 0),
                gableEdge ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM)));
        }

        // Tall Stone Chimney rising through the North roof slope at (-2, 3..13, -4) with active rising smoke!
        for (int dy = 3; dy <= 11; dy++) {
            ops.add(new BlockOp(base.offset(-2, dy, -4), deepslateBrick));
            ops.add(new BlockOp(base.offset(-2, dy, -5), deepslateBrick));
            if (dy >= 8) {
                ops.add(new BlockOp(base.offset(-3, dy, -4), Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState()));
                ops.add(new BlockOp(base.offset(-1, dy, -4), Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState()));
            }
        }
        ops.add(new BlockOp(base.offset(-2, 11, -4), Blocks.HAY_BLOCK.defaultBlockState()));
        ops.add(new BlockOp(base.offset(-2, 12, -4), Blocks.CAMPFIRE.defaultBlockState()));
        ops.add(new BlockOp(base.offset(-2, 12, -5), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM)));
        ops.add(new BlockOp(base.offset(-3, 12, -4), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM)));
        ops.add(new BlockOp(base.offset(-1, 12, -4), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM)));
        ops.add(new BlockOp(base.offset(-2, 12, -3), stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM)));

        // Hanging forge lanterns on iron chains
        for (int[] lpos : new int[][]{{0, 0}, {-3, 3}, {3, 3}}) {
            ops.add(new BlockOp(base.offset(lpos[0], 7, lpos[1]), chain));
            ops.add(new BlockOp(base.offset(lpos[0], 6, lpos[1]), chain));
            ops.add(new BlockOp(base.offset(lpos[0], 5, lpos[1]), hangingLantern(Blocks.LANTERN)));
        }
    }

    // -------------------------------------------------------------------------
    // 4. Eastern Quarter: Two-Tier Qinglan Pagoda, Cherry Blossoms & Spirit Spring
    // -------------------------------------------------------------------------

    private void enqueueEasternQuarter(Queue<BlockOp> ops, BlockPos origin) {
        enqueueQinglanMentorPagoda(ops, origin.offset(28, 0, 12));
        enqueueSpiritSpringAlchemyPavilion(ops, origin.offset(18, 0, -22));
    }

    private void enqueueQinglanMentorPagoda(Queue<BlockOp> ops, BlockPos base) {
        BlockState bambooMosaic = Blocks.BAMBOO_MOSAIC.defaultBlockState();
        BlockState prismarine = Blocks.PRISMARINE_BRICKS.defaultBlockState();
        BlockState lacquerPillar = Blocks.RED_NETHER_BRICKS.defaultBlockState();
        BlockState bambooPillar = Blocks.BAMBOO_BLOCK.defaultBlockState();
        BlockState quartzPillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();

        // Stepped jade-and-bamboo terrace (NPC stands cleanly at base + (0, 1, 0))
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                boolean outerStep = Math.abs(dx) == 5 || Math.abs(dz) == 5;
                boolean jadeRim = !outerStep && (Math.abs(dx) == 4 || Math.abs(dz) == 4);
                if (outerStep) {
                    if (Math.abs(dx) == 5 && Math.abs(dz) == 5) {
                        ops.add(new BlockOp(base.offset(dx, 0, dz), prismarine));
                    } else {
                        Direction out = outwardHorizontal(dx, dz);
                        ops.add(new BlockOp(base.offset(dx, 0, dz), stair(Blocks.PRISMARINE_BRICK_STAIRS, out.getOpposite(), Half.BOTTOM)));
                    }
                } else {
                    ops.add(new BlockOp(base.offset(dx, 0, dz), jadeRim ? prismarine : bambooMosaic));
                    if (!jadeRim && Math.abs(dx) <= 2 && Math.abs(dz) <= 2) {
                        boolean border = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        ops.add(new BlockOp(base.offset(dx, 1, dz),
                            border ? Blocks.LIGHT_BLUE_CARPET.defaultBlockState() : Blocks.CYAN_CARPET.defaultBlockState()));
                    }
                }
            }
        }

        // Vermilion lacquer + bamboo columns at (±4, ±4) rising y = 1..5
        for (int[] c : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) {
            ops.add(new BlockOp(base.offset(c[0], 1, c[1]), prismarine));
            for (int dy = 2; dy <= 4; dy++) {
                ops.add(new BlockOp(base.offset(c[0], dy, c[1]), lacquerPillar));
            }
            ops.add(new BlockOp(base.offset(c[0], 5, c[1]), bambooPillar));
            // Ornamental lattice brackets under the eaves
            int sx = c[0] > 0 ? -1 : 1;
            int sz = c[1] > 0 ? -1 : 1;
            ops.add(new BlockOp(base.offset(c[0] + sx, 4, c[1]), Blocks.WARPED_FENCE.defaultBlockState()));
            ops.add(new BlockOp(base.offset(c[0], 4, c[1] + sz), Blocks.WARPED_FENCE.defaultBlockState()));
        }

        // TIER 1 UPTURNED EASTERN PAGODA ROOF ([-6..6] at y = 5..7 with dramatic flying upturned corner tips!)
        enqueueUpturnedPagodaRoofTier(ops, base.offset(0, 5, 0), 6, true);

        // Upper Pagoda Lantern Clerestory (y = 8..10, [-2..2])
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                if (corner) {
                    ops.add(new BlockOp(base.offset(dx, 8, dz), quartzPillar));
                    ops.add(new BlockOp(base.offset(dx, 9, dz), quartzPillar));
                } else if (edge) {
                    ops.add(new BlockOp(base.offset(dx, 8, dz), Blocks.CYAN_STAINED_GLASS.defaultBlockState()));
                    ops.add(new BlockOp(base.offset(dx, 9, dz), Blocks.WARPED_FENCE.defaultBlockState()));
                }
            }
        }
        ops.add(new BlockOp(base.offset(0, 8, 0), seaLantern));

        // TIER 2 UPPER UPTURNED PAGODA ROOF ([-4..4] at y = 10..12) + Golden Spire Finial
        enqueueUpturnedPagodaRoofTier(ops, base.offset(0, 10, 0), 4, false);
        ops.add(new BlockOp(base.offset(0, 12, 0), prismarine));
        ops.add(new BlockOp(base.offset(0, 13, 0), gold));
        ops.add(new BlockOp(base.offset(0, 14, 0), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP)));
        ops.add(new BlockOp(base.offset(0, 15, 0), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP)));

        // Two Full Blooming Cherry Blossom Trees framing the Eastern Pagoda (clear of upturned eaves & East signpost)
        enqueueCherryBlossomTree(ops, base.offset(8, 0, 7), true);
        enqueueCherryBlossomTree(ops, base.offset(8, 0, -7), false);
    }

    private void enqueueSpiritSpringAlchemyPavilion(Queue<BlockOp> ops, BlockPos base) {
        BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState quartzPillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        BlockState prismarine = Blocks.PRISMARINE_BRICKS.defaultBlockState();
        BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();

        // Smooth Quartz Pavilion Floor (NPC stands cleanly at base + (0, 1, 0); signpost preserved at (0, 1, 4))
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                boolean rim = Math.abs(dx) == 5 || Math.abs(dz) == 5;
                ops.add(new BlockOp(base.offset(dx, 0, dz), rim ? prismarine : quartz));
            }
        }

        // Recessed Lotus-Pool Spirit Spring along North side (dz in [-4..-2], dx in [-3..3])
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -4; dz <= -2; dz++) {
                if (dz == -3 && (dx == 0 || dx == -2 || dx == 2)) {
                    // Functional pedestals for Water Cauldron, Brewing Stand, Enchanting Table
                    ops.add(new BlockOp(base.offset(dx, 0, dz), quartz));
                } else if (dz == -4 && dx == 0) {
                    ops.add(new BlockOp(base.offset(dx, 0, dz), prismarine));
                } else {
                    ops.add(new BlockOp(base.offset(dx, -1, dz), seaLantern));
                    ops.add(new BlockOp(base.offset(dx, 0, dz), water));
                    if ((dx == -3 && dz == -2) || (dx == 3 && dz == -2) || (dx == -1 && dz == -4) || (dx == 1 && dz == -4)) {
                        ops.add(new BlockOp(base.offset(dx, 1, dz), Blocks.LILY_PAD.defaultBlockState()));
                    }
                }
            }
        }

        // Interactive Spirit Spring & Alchemy Stations (exact coordinates preserved for RpgRegionManager!)
        ops.add(new BlockOp(base.offset(0, 1, -3),
            Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3)));
        ops.add(new BlockOp(base.offset(-2, 1, -3), Blocks.BREWING_STAND.defaultBlockState()));
        ops.add(new BlockOp(base.offset(2, 1, -3), Blocks.ENCHANTING_TABLE.defaultBlockState()));
        ops.add(new BlockOp(base.offset(0, 1, -4), Blocks.SOUL_CAMPFIRE.defaultBlockState()));
        ops.add(new BlockOp(base.offset(0, 1, -5), Blocks.AMETHYST_BLOCK.defaultBlockState()));
        ops.add(new BlockOp(base.offset(0, 2, -5), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP)));

        // 4 Slender Quartz Columns at (±4, ±4) + Eastern brackets
        for (int[] c : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) {
            ops.add(new BlockOp(base.offset(c[0], 1, c[1]), prismarine));
            for (int dy = 2; dy <= 5; dy++) {
                ops.add(new BlockOp(base.offset(c[0], dy, c[1]), quartzPillar));
            }
            int sx = c[0] > 0 ? -1 : 1;
            int sz = c[1] > 0 ? -1 : 1;
            ops.add(new BlockOp(base.offset(c[0] + sx, 4, c[1]), Blocks.BAMBOO_FENCE.defaultBlockState()));
            ops.add(new BlockOp(base.offset(c[0], 4, c[1] + sz), Blocks.BAMBOO_FENCE.defaultBlockState()));
        }

        // Upturned Jade & Warped Pagoda Roof (y = 5..10) + Hanging Soul Lanterns
        enqueueUpturnedPagodaRoofTier(ops, base.offset(0, 5, 0), 6, true);
        enqueueUpturnedPagodaRoofTier(ops, base.offset(0, 8, 0), 3, false);
        ops.add(new BlockOp(base.offset(0, 10, 0), seaLantern));
        ops.add(new BlockOp(base.offset(0, 11, 0), Blocks.AMETHYST_BLOCK.defaultBlockState()));
        ops.add(new BlockOp(base.offset(0, 12, 0), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP)));

        // Central hanging Soul Lantern on chain
        ops.add(new BlockOp(base.offset(0, 6, 0), Blocks.IRON_CHAIN.defaultBlockState()));
        ops.add(new BlockOp(base.offset(0, 5, 0), hangingLantern(Blocks.SOUL_LANTERN)));

        // Ornamental Cherry Blossom tree on the NE side of the Alchemy Pavilion (clear of upturned eaves)
        enqueueCherryBlossomTree(ops, base.offset(8, 0, -4), true);
    }

    /**
     * Builds a classic Eastern upturned-eave pagoda roof tier using layered {@code PRISMARINE_BRICK_SLAB}
     * and {@code WARPED_SLAB}, with sweeping upturned corner tips and hanging {@code SOUL_LANTERN}s.
     */
    private void enqueueUpturnedPagodaRoofTier(Queue<BlockOp> ops, BlockPos roofBase, int radius, boolean hangLanterns) {
        BlockState prismarineSlabBot = slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.BOTTOM);
        BlockState prismarineSlabTop = slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.TOP);
        BlockState warpedSlabBot = slab(Blocks.WARPED_SLAB, SlabType.BOTTOM);
        BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int cheb = Math.max(Math.abs(dx), Math.abs(dz));
                boolean isCorner = Math.abs(dx) == radius && Math.abs(dz) == radius;
                boolean isNearCorner = (Math.abs(dx) >= radius - 1 && Math.abs(dz) >= radius - 1) && cheb == radius;

                if (isCorner) {
                    // Dramatic upturned flying corner tip (+1 block higher!)
                    ops.add(new BlockOp(roofBase.offset(dx, 1, dz), prismarineSlabBot));
                    if (hangLanterns) {
                        ops.add(new BlockOp(roofBase.offset(dx, 0, dz), hangingLantern(Blocks.SOUL_LANTERN)));
                    }
                } else if (isNearCorner) {
                    ops.add(new BlockOp(roofBase.offset(dx, 0, dz), prismarineSlabTop));
                } else if (cheb == radius) {
                    ops.add(new BlockOp(roofBase.offset(dx, 0, dz), prismarineSlabBot));
                } else if (cheb == radius - 1) {
                    ops.add(new BlockOp(roofBase.offset(dx, 0, dz), darkPrismarine));
                    ops.add(new BlockOp(roofBase.offset(dx, 1, dz), warpedSlabBot));
                } else if (cheb == radius - 2) {
                    ops.add(new BlockOp(roofBase.offset(dx, 1, dz), darkPrismarine));
                    if (radius >= 5) {
                        ops.add(new BlockOp(roofBase.offset(dx, 2, dz), prismarineSlabBot));
                    }
                } else {
                    ops.add(new BlockOp(roofBase.offset(dx, Math.min(2, radius - 2), dz), darkPrismarine));
                }
            }
        }
    }

    /**
     * Builds a lush blooming Cherry Blossom tree with curved {@code CHERRY_LOG} trunk,
     * persistent {@code CHERRY_LEAVES} multi-block canopy, and hanging {@code SOUL_LANTERN}s.
     */
    private void enqueueCherryBlossomTree(Queue<BlockOp> ops, BlockPos base, boolean leanNorth) {
        BlockState logY = Blocks.CHERRY_LOG.defaultBlockState();
        BlockState leaves = persistentLeaves(Blocks.CHERRY_LEAVES);
        int leanZ = leanNorth ? -1 : 1;

        ops.add(new BlockOp(base.offset(0, 0, 0), Blocks.MOSS_BLOCK.defaultBlockState()));
        ops.add(new BlockOp(base.offset(0, 1, 0), logY));
        ops.add(new BlockOp(base.offset(0, 2, 0), logY));
        ops.add(new BlockOp(base.offset(0, 3, 0), logY));
        ops.add(new BlockOp(base.offset(0, 4, leanZ), logY));
        ops.add(new BlockOp(base.offset(0, 5, leanZ), logY));

        // Lush asymmetric multi-block cherry blossom cloud canopy (y = 4..7)
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 <= 6) {
                    ops.add(new BlockOp(base.offset(dx, 5, leanZ + dz), leaves));
                }
                if (r2 <= 4) {
                    ops.add(new BlockOp(base.offset(dx, 6, leanZ + dz), leaves));
                }
                if (r2 <= 2) {
                    ops.add(new BlockOp(base.offset(dx, 7, leanZ + dz), leaves));
                }
                // Trailing blossom petals on outer rim at y = 4
                if (r2 >= 4 && r2 <= 5 && ((dx + dz) & 1) == 0) {
                    ops.add(new BlockOp(base.offset(dx, 4, leanZ + dz), leaves));
                }
            }
        }
        // Hanging soul lantern beneath the blossom canopy
        ops.add(new BlockOp(base.offset(-2, 4, leanZ), hangingLantern(Blocks.SOUL_LANTERN)));
        ops.add(new BlockOp(base.offset(2, 4, leanZ), hangingLantern(Blocks.SOUL_LANTERN)));
    }

    // -------------------------------------------------------------------------
    // 5. Ornate Dual-Realm Bounty Pavilion ([0, 0, 24])
    // -------------------------------------------------------------------------

    private void enqueueBountyPavilion(Queue<BlockOp> ops, BlockPos base) {
        BlockState darkPlank = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState darkLog = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
        BlockState deepslateBrick = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState chiseledDeepslate = Blocks.CHISELED_DEEPSLATE.defaultBlockState();
        BlockState deepslateTile = Blocks.DEEPSLATE_TILES.defaultBlockState();

        // Pavilion floor (NPC stands cleanly at base + (0, 1, 0))
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -3; dz <= 4; dz++) {
                boolean border = Math.abs(dx) == 5 || dz == -3 || dz == 4;
                ops.add(new BlockOp(base.offset(dx, 0, dz), border ? chiseledDeepslate : deepslateTile));
                if (!border && Math.abs(dx) <= 2 && dz >= -1 && dz <= 1) {
                    ops.add(new BlockOp(base.offset(dx, 0, dz), darkPlank));
                }
            }
        }

        // 4 Timber-and-Deepslate Corner Piers at (±4, -2) and (±4, 3)
        for (int[] c : new int[][]{{-4, -2}, {4, -2}, {-4, 3}, {4, 3}}) {
            ops.add(new BlockOp(base.offset(c[0], 1, c[1]), chiseledDeepslate));
            for (int dy = 2; dy <= 4; dy++) {
                ops.add(new BlockOp(base.offset(c[0], dy, c[1]), darkLog));
            }
        }

        // Carved Chiseled Guild Notice Backdrop Wall at dz = +3 (behind the Bounty Herald NPC)
        for (int dx = -3; dx <= 3; dx++) {
            ops.add(new BlockOp(base.offset(dx, 1, 3), chiseledDeepslate));
            ops.add(new BlockOp(base.offset(dx, 2, 3), Math.abs(dx) == 3 ? darkLog : darkPlank));
            ops.add(new BlockOp(base.offset(dx, 3, 3), Math.abs(dx) == 3 ? darkLog : chiseledDeepslate));
            ops.add(new BlockOp(base.offset(dx, 4, 3), deepslateBrick));
        }
        // West (Crimson) & East (Cyan) Guild Banners + Guild Lecterns
        ops.add(new BlockOp(base.offset(-2, 3, 2), wallBanner(Blocks.RED_WALL_BANNER, Direction.NORTH)));
        ops.add(new BlockOp(base.offset(2, 3, 2), wallBanner(Blocks.CYAN_WALL_BANNER, Direction.NORTH)));
        ops.add(new BlockOp(base.offset(0, 3, 2), Blocks.GLOWSTONE.defaultBlockState()));
        ops.add(new BlockOp(base.offset(-3, 1, 2), Blocks.LECTERN.defaultBlockState()));
        ops.add(new BlockOp(base.offset(3, 1, 2), Blocks.LECTERN.defaultBlockState()));

        // Welcoming Open Front Arch (dz = -2, facing North toward center plaza)
        for (int dx = -3; dx <= 3; dx++) {
            ops.add(new BlockOp(base.offset(dx, 5, -2), pillar(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X)));
        }
        ops.add(new BlockOp(base.offset(-3, 4, -2), stair(Blocks.DARK_OAK_STAIRS, Direction.WEST, Half.TOP)));
        ops.add(new BlockOp(base.offset(3, 4, -2), stair(Blocks.DARK_OAK_STAIRS, Direction.EAST, Half.TOP)));

        // Pitched Shingle Gable Roof (ridge along East-West at dz = 0..1, y = 5..8)
        for (int dx = -5; dx <= 5; dx++) {
            boolean edge = Math.abs(dx) == 5;
            Block roofStair = edge ? Blocks.DARK_OAK_STAIRS : Blocks.DEEPSLATE_TILE_STAIRS;
            for (int step = 0; step <= 2; step++) {
                int ry = 5 + step;
                ops.add(new BlockOp(base.offset(dx, ry, -3 + step), stair(roofStair, Direction.SOUTH, Half.BOTTOM)));
                ops.add(new BlockOp(base.offset(dx, ry, 4 - step), stair(roofStair, Direction.NORTH, Half.BOTTOM)));
            }
            ops.add(new BlockOp(base.offset(dx, 8, 0), slab(Blocks.DEEPSLATE_BRICK_SLAB, SlabType.BOTTOM)));
            ops.add(new BlockOp(base.offset(dx, 8, 1), slab(Blocks.DEEPSLATE_BRICK_SLAB, SlabType.BOTTOM)));
            if (dx == 0) {
                ops.add(new BlockOp(base.offset(0, 8, 0), Blocks.GOLD_BLOCK.defaultBlockState()));
                ops.add(new BlockOp(base.offset(0, 8, 1), Blocks.GOLD_BLOCK.defaultBlockState()));
            }
        }

        // West Warm Lanterns vs East Soul Lanterns symbolizing the Dual-Realm Guild
        ops.add(new BlockOp(base.offset(-5, 4, -3), hangingLantern(Blocks.LANTERN)));
        ops.add(new BlockOp(base.offset(-5, 4, 4), hangingLantern(Blocks.LANTERN)));
        ops.add(new BlockOp(base.offset(5, 4, -3), hangingLantern(Blocks.SOUL_LANTERN)));
        ops.add(new BlockOp(base.offset(5, 4, 4), hangingLantern(Blocks.SOUL_LANTERN)));
    }

    // -------------------------------------------------------------------------
    // 6. Towering 11-Block Twin Dungeon Portals & Quartermaster Dais
    // -------------------------------------------------------------------------

    private void enqueueDungeonPortalPlaza(Queue<BlockOp> ops, BlockPos origin) {
        // Quartermaster Command Dais around [0, 0, -36] (NPC stands cleanly at (0, 1, -36))
        BlockPos qm = origin.offset(0, 0, -36);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean rim = Math.abs(dx) == 3 || Math.abs(dz) == 2;
                ops.add(new BlockOp(qm.offset(dx, 0, dz),
                    rim ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState()));
                if (!rim && Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
                    ops.add(new BlockOp(qm.offset(dx, 1, dz), Blocks.PURPLE_CARPET.defaultBlockState()));
                }
            }
        }
        ops.add(new BlockOp(qm.offset(-3, 1, -2), Blocks.GILDED_BLACKSTONE.defaultBlockState()));
        ops.add(new BlockOp(qm.offset(-3, 2, -2), Blocks.LANTERN.defaultBlockState()));
        ops.add(new BlockOp(qm.offset(3, 1, -2), Blocks.PRISMARINE_BRICKS.defaultBlockState()));
        ops.add(new BlockOp(qm.offset(3, 2, -2), Blocks.SOUL_LANTERN.defaultBlockState()));

        // Left Portal [-12, 0, -42]: 11-Block Gothic Cathedral Portal Arch (《灰烬圣堂》 Ashen Sanctum)
        enqueueAshenSanctumPortal(ops, origin.offset(-12, 0, -42));

        // Right Portal [+12, 0, -42]: 11-Block Eastern Cloud-Jade Torii Sword Gate (《太虚剑冢》 Taixu Sword Tomb)
        enqueueTaixuSwordTombPortal(ops, origin.offset(12, 0, -42));
    }

    private void enqueueAshenSanctumPortal(Queue<BlockOp> ops, BlockPos arch) {
        BlockState blackstoneBrick = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState gilded = Blocks.GILDED_BLACKSTONE.defaultBlockState();
        BlockState cryingObsidian = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
        BlockState wall = Blocks.POLISHED_BLACKSTONE_BRICK_WALL.defaultBlockState();
        BlockState redPane = paneEW(Blocks.RED_STAINED_GLASS_PANE);
        BlockState orangePane = paneEW(Blocks.ORANGE_STAINED_GLASS_PANE);

        // Stepped fiery threshold dais
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -1; dz <= 2; dz++) {
                boolean centerFire = Math.abs(dx) <= 2 && dz == 0;
                ops.add(new BlockOp(arch.offset(dx, 0, dz), centerFire ? magma : blackstoneBrick));
            }
        }

        // Outer Stepped Gothic Buttresses (dx = ±4..±5, rising y = 1..9)
        for (int side : new int[]{-1, 1}) {
            Direction towardCenter = side < 0 ? Direction.EAST : Direction.WEST;
            // Outer buttress wing (dx = ±5)
            for (int dy = 1; dy <= 4; dy++) {
                ops.add(new BlockOp(arch.offset(side * 5, dy, 0), blackstoneBrick));
            }
            ops.add(new BlockOp(arch.offset(side * 5, 5, 0), stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, towardCenter, Half.BOTTOM)));
            ops.add(new BlockOp(arch.offset(side * 5, 6, 0), wall));

            // Main cathedral pier (dx = ±4, y = 1..9)
            for (int dy = 1; dy <= 8; dy++) {
                ops.add(new BlockOp(arch.offset(side * 4, dy, 0), (dy == 1 || dy == 5 || dy == 8) ? gilded : blackstoneBrick));
                if (dy <= 5) {
                    ops.add(new BlockOp(arch.offset(side * 4, dy, 1), wall));
                    ops.add(new BlockOp(arch.offset(side * 4, dy, -1), wall));
                }
            }
            ops.add(new BlockOp(arch.offset(side * 4, 9, 0), wall));
            ops.add(new BlockOp(arch.offset(side * 4, 10, 0), Blocks.LANTERN.defaultBlockState()));

            // Inner Gothic Crying-Obsidian & Gilded Arch Rib (dx = ±3, y = 1..7)
            for (int dy = 1; dy <= 7; dy++) {
                ops.add(new BlockOp(arch.offset(side * 3, dy, 0), (dy % 2 == 0) ? cryingObsidian : gilded));
            }
        }

        // Pointed Gothic Arch Crown (y = 8..11)
        ops.add(new BlockOp(arch.offset(-3, 8, 0), gilded));
        ops.add(new BlockOp(arch.offset(3, 8, 0), gilded));
        ops.add(new BlockOp(arch.offset(-2, 8, 0), stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.TOP)));
        ops.add(new BlockOp(arch.offset(2, 8, 0), stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.TOP)));
        ops.add(new BlockOp(arch.offset(-2, 9, 0), cryingObsidian));
        ops.add(new BlockOp(arch.offset(2, 9, 0), cryingObsidian));
        ops.add(new BlockOp(arch.offset(-1, 9, 0), stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.TOP)));
        ops.add(new BlockOp(arch.offset(1, 9, 0), stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.TOP)));
        ops.add(new BlockOp(arch.offset(-1, 10, 0), gilded));
        ops.add(new BlockOp(arch.offset(1, 10, 0), gilded));
        ops.add(new BlockOp(arch.offset(0, 10, 0), cryingObsidian));
        ops.add(new BlockOp(arch.offset(0, 11, 0), gilded));
        ops.add(new BlockOp(arch.offset(0, 12, 0), wall));
        ops.add(new BlockOp(arch.offset(0, 13, 0), Blocks.LANTERN.defaultBlockState()));

        // Glowing Fiery Stained-Glass Portal Curtain
        for (int dx = -2; dx <= 2; dx++) {
            int maxY = (Math.abs(dx) == 2) ? 7 : ((Math.abs(dx) == 1) ? 8 : 9);
            for (int dy = 1; dy <= maxY; dy++) {
                ops.add(new BlockOp(arch.offset(dx, dy, 0), ((dx + dy) & 1) == 0 ? redPane : orangePane));
            }
        }

        // Twin Flaming Soul-Campfire Braziers on Gilded Pedestals flanking the entrance
        for (int side : new int[]{-5, 5}) {
            ops.add(new BlockOp(arch.offset(side, 1, 2), gilded));
            ops.add(new BlockOp(arch.offset(side, 2, 2), Blocks.SOUL_CAMPFIRE.defaultBlockState()));
        }
    }

    private void enqueueTaixuSwordTombPortal(Queue<BlockOp> ops, BlockPos arch) {
        BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState quartzPillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        BlockState prismarine = Blocks.PRISMARINE_BRICKS.defaultBlockState();
        BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
        BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState iron = Blocks.IRON_BLOCK.defaultBlockState();
        BlockState endRodUp = Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP);
        BlockState cyanPane = paneEW(Blocks.CYAN_STAINED_GLASS_PANE);
        BlockState lightBluePane = paneEW(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);

        // Luminous Cloud-Jade Terrace Threshold
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -1; dz <= 2; dz++) {
                boolean glow = Math.abs(dx) <= 2 && dz == 0;
                ops.add(new BlockOp(arch.offset(dx, 0, dz), glow ? seaLantern : ((Math.abs(dx) >= 4) ? prismarine : quartz)));
            }
        }

        // Torii Gate Columns (dx = ±3, y = 1..9) + Glowing End-Rod Inner Ribs (dx = ±2)
        for (int side : new int[]{-1, 1}) {
            ops.add(new BlockOp(arch.offset(side * 3, 1, 0), darkPrismarine));
            for (int dy = 2; dy <= 8; dy++) {
                ops.add(new BlockOp(arch.offset(side * 3, dy, 0), (dy == 5) ? prismarine : quartzPillar));
            }
            ops.add(new BlockOp(arch.offset(side * 3, 9, 0), prismarine));
            for (int dy = 1; dy <= 7; dy++) {
                ops.add(new BlockOp(arch.offset(side * 2, dy, 0), endRodUp));
            }
        }

        // Lower Torii Crossbeam (y = 8, dx in [-4..4])
        for (int dx = -4; dx <= 4; dx++) {
            ops.add(new BlockOp(arch.offset(dx, 8, 0), (dx == 0) ? seaLantern : prismarine));
        }

        // Upper Grand Upturned Torii Lintel (y = 10..11, spanning dx in [-6..6])
        for (int dx = -5; dx <= 5; dx++) {
            ops.add(new BlockOp(arch.offset(dx, 10, 0), (Math.abs(dx) == 5) ? prismarine : quartz));
            ops.add(new BlockOp(arch.offset(dx, 11, 0), slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.BOTTOM)));
        }
        // Sweeping Upturned Torii Wing Tips at (±6, 11, 0) + Hanging Soul Lanterns
        ops.add(new BlockOp(arch.offset(-6, 11, 0), stair(Blocks.PRISMARINE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM)));
        ops.add(new BlockOp(arch.offset(6, 11, 0), stair(Blocks.PRISMARINE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM)));
        ops.add(new BlockOp(arch.offset(-5, 9, 0), hangingLantern(Blocks.SOUL_LANTERN)));
        ops.add(new BlockOp(arch.offset(5, 9, 0), hangingLantern(Blocks.SOUL_LANTERN)));

        // Central Sword Plaque Crest (y = 9..13)
        ops.add(new BlockOp(arch.offset(0, 9, 0), gold));
        ops.add(new BlockOp(arch.offset(0, 11, 0), seaLantern));
        ops.add(new BlockOp(arch.offset(0, 12, 0), quartzPillar));
        ops.add(new BlockOp(arch.offset(0, 13, 0), endRodUp));

        // Glowing Cyan / Light-Blue Spirit Veil Curtain (dx in [-1..1], y = 1..7)
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 1; dy <= 7; dy++) {
                ops.add(new BlockOp(arch.offset(dx, dy, 0), ((dx + dy) & 1) == 0 ? cyanPane : lightBluePane));
            }
        }

        // Twin Tall Stone-and-Quartz Sword Statues flanking the gate at (±5, 1..9, +2)
        for (int side : new int[]{-5, 5}) {
            ops.add(new BlockOp(arch.offset(side, 1, 2), darkPrismarine));
            ops.add(new BlockOp(arch.offset(side, 2, 2), quartzPillar));
            ops.add(new BlockOp(arch.offset(side, 3, 2), iron));
            ops.add(new BlockOp(arch.offset(side, 4, 2), seaLantern));
            ops.add(new BlockOp(arch.offset(side, 5, 2), quartzPillar));
            // Golden Sword Crossguard at y = 6
            ops.add(new BlockOp(arch.offset(side, 6, 2), gold));
            ops.add(new BlockOp(arch.offset(side - 1, 6, 2), slab(Blocks.SMOOTH_QUARTZ_SLAB, SlabType.TOP)));
            ops.add(new BlockOp(arch.offset(side + 1, 6, 2), slab(Blocks.SMOOTH_QUARTZ_SLAB, SlabType.TOP)));
            // Hilt & Glowing Spirit Pommel
            ops.add(new BlockOp(arch.offset(side, 7, 2), Blocks.PRISMARINE_WALL.defaultBlockState()));
            ops.add(new BlockOp(arch.offset(side, 8, 2), endRodUp));
        }
    }

    // -------------------------------------------------------------------------
    // 7. Cardinal Road Signposts (exact coordinates preserved)
    // -------------------------------------------------------------------------

    private void enqueueCardinalGateways(ServerLevel level, Queue<BlockOp> ops, List<Runnable> postActions, BlockPos origin) {
        // Roadway Signposts at West (-38, 3), East (+38, 3), North (3, -33), Spirit Spring (18, -18)
        placeSignpost(level, ops, postActions, origin.offset(-38, 1, 3),
            "← 暮光林野", "Lv.1 - Lv.10", "西幻边陲前哨", "[-210, 12]");
        placeSignpost(level, ops, postActions, origin.offset(38, 1, 3),
            "青岚竹林 →", "Lv.11 - Lv.20", "东方雾隐古道", "[215, -10]");
        placeSignpost(level, ops, postActions, origin.offset(3, 1, -33),
            "↑ 裂界荒原", "Lv.21 - Lv.30", "溟炎魔尊祭坛", "[0, -480]");
        placeSignpost(level, ops, postActions, origin.offset(18, 1, -18),
            "✦ 灵泉休整", "右键灵泉/炼丹台", "满血满瓶", "单机刷新悬赏");
    }

    private void placeSignpost(
        ServerLevel level,
        Queue<BlockOp> ops,
        List<Runnable> postActions,
        BlockPos pos,
        String l1,
        String l2,
        String l3,
        String l4
    ) {
        ops.add(new BlockOp(pos, Blocks.OAK_SIGN.defaultBlockState()));
        postActions.add(() -> {
            if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
                SignText text = sign.getFrontText()
                    .setMessage(0, Component.literal(l1))
                    .setMessage(1, Component.literal(l2))
                    .setMessage(2, Component.literal(l3))
                    .setMessage(3, Component.literal(l4));
                sign.setText(text, true);
            }
        });
    }

    // -------------------------------------------------------------------------
    // 8. 9 Core NPCs, 3 Themed Wild Outposts & World Boss Mingyan Dual-Phase Crater
    // -------------------------------------------------------------------------

    private void ensureAllNpcsAndOutposts(ServerLevel level, BlockPos hubOrigin) {
        ensureCityNpcsPresent(level, hubOrigin);

        // Build 3 distinct themed wild outposts and record their exact floor Y so roofed pavilions never trap NPCs on rooftops
        Map<String, Integer> regionFloorY = new HashMap<>();
        regionFloorY.put("region_twilight_wilds", buildWesternWildOutpost(level, -210, 12));
        regionFloorY.put("region_qinglan_bamboo", buildEasternWildOutpost(level, 215, -10));
        regionFloorY.put("region_rift_wasteland", buildRiftWildOutpost(level, 0, -236));

        // Build World Boss Mingyan Dual-Phase Crater Altar at [0, surfaceY, -480]
        buildMingyanDualPhaseCrater(level, 0, -480);

        // Spawn the 3 wild-zone NPCs cleanly on their outpost floor at exact JSON (x, z) coordinates
        for (NpcProfileData npc : RpgDataManager.getCurrent().npcProfiles().values()) {
            if (!"city_xinglan".equals(npc.regionId())) {
                int[] jsonPos = readNpcPos(npc);
                int sy = regionFloorY.getOrDefault(
                    npc.regionId(),
                    Math.max(64, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, jsonPos[0], jsonPos[2]))
                );
                spawnOrUpdateNpc(level, npc, new BlockPos(jsonPos[0], sy, jsonPos[2]));
            }
        }
    }

    public void ensureCityNpcsPresent(ServerLevel level, BlockPos hubOrigin) {
        for (NpcProfileData npc : RpgDataManager.getCurrent().npcProfiles().values()) {
            if ("city_xinglan".equals(npc.regionId())) {
                int[] jsonPos = readNpcPos(npc);
                BlockPos targetPos = new BlockPos(
                    hubOrigin.getX() + jsonPos[0],
                    hubOrigin.getY() + 1,
                    hubOrigin.getZ() + jsonPos[2]
                );
                spawnOrUpdateNpc(level, npc, targetPos);
            }
        }
    }

    private void spawnOrUpdateNpc(ServerLevel level, NpcProfileData profile, BlockPos pos) {
        AABB search = new AABB(pos).inflate(16.0);
        List<RpgNpcEntity> existing = level.getEntitiesOfClass(
            RpgNpcEntity.class, search, e -> profile.id().equals(e.getNpcId())
        );
        if (!existing.isEmpty()) {
            RpgNpcEntity npc = existing.get(0);
            npc.configureFromProfile(profile);
            npc.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            npc.setAnchorPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            return;
        }

        RpgNpcEntity entity = M4ModuleRegistrar.RPG_NPC.get().create(level, EntitySpawnReason.STRUCTURE);
        if (entity == null) {
            return;
        }
        entity.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        entity.configureFromProfile(profile);
        level.addFreshEntity(entity);
        SampleWorldData.get(level).markNpcSpawned(profile.id());
    }

    /**
     * Wild Outpost 1 (Twilight Wilds `[-210, 12]`): Western timber watchtower tent, stone courtyard,
     * Waystone Lodestone shrine at `(0, 1, 0)`, and open standing spot at `(0, 1, 6)` for Captain Gareth.
     */
    private int buildWesternWildOutpost(ServerLevel level, int cx, int cz) {
        int cy = resolveSafeWildSurfaceY(level, cx, cz);
        BlockPos base = new BlockPos(cx, cy - 1, cz);

        // Clear airspace up to y+14 & lay stone-brick courtyard (extends South to dz=+8 for Captain Gareth at dz=+6)
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 8; dz++) {
                level.setBlock(base.offset(dx, -2, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                level.setBlock(base.offset(dx, -1, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                BlockState floor = ((dx * 3 + dz) % 5 == 0)
                    ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState()
                    : Blocks.STONE_BRICKS.defaultBlockState();
                level.setBlock(base.offset(dx, 0, dz), floor, 2);
                for (int dy = 1; dy <= 14; dy++) {
                    level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }

        // Waystone Lodestone Shrine at [0, 1, 0]
        level.setBlock(base.offset(0, 1, 0), Blocks.LODESTONE.defaultBlockState(), 2);
        level.setBlock(base.offset(0, 2, 0), Blocks.SEA_LANTERN.defaultBlockState(), 2);
        level.setBlock(base.offset(0, 3, 0), slab(Blocks.STONE_BRICK_SLAB, SlabType.BOTTOM), 2);

        // Western Timber Watchtower Tent Shelter on North side (dx in [-4..4], dz in [-5..-2])
        for (int[] post : new int[][]{{-4, -5}, {4, -5}, {-4, -2}, {4, -2}}) {
            for (int dy = 1; dy <= 4; dy++) {
                level.setBlock(base.offset(post[0], dy, post[1]), Blocks.SPRUCE_LOG.defaultBlockState(), 2);
            }
        }
        // Sloped green-and-white canvas patrol tent roof
        for (int dx = -4; dx <= 4; dx++) {
            BlockState stripe = (Math.abs(dx) % 2 == 0) ? Blocks.GREEN_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState();
            level.setBlock(base.offset(dx, 4, -5), stripe, 2);
            level.setBlock(base.offset(dx, 4, -2), stripe, 2);
            level.setBlock(base.offset(dx, 5, -4), stripe, 2);
            level.setBlock(base.offset(dx, 5, -3), stripe, 2);
        }
        level.setBlock(base.offset(-3, 1, -4), Blocks.CRAFTING_TABLE.defaultBlockState(), 2);
        level.setBlock(base.offset(-2, 1, -4), Blocks.BARREL.defaultBlockState(), 2);
        level.setBlock(base.offset(2, 1, -4), Blocks.CAMPFIRE.defaultBlockState(), 2);
        level.setBlock(base.offset(3, 1, -4), Blocks.BARREL.defaultBlockState(), 2);
        level.setBlock(base.offset(0, 4, -3), hangingLantern(Blocks.LANTERN), 2);

        // Timber palisade corners & lanterns framing the outpost
        for (int[] c : new int[][]{{-5, -5}, {5, -5}, {-5, 7}, {5, 7}}) {
            level.setBlock(base.offset(c[0], 1, c[1]), Blocks.SPRUCE_LOG.defaultBlockState(), 2);
            level.setBlock(base.offset(c[0], 2, c[1]), Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
            level.setBlock(base.offset(c[0], 3, c[1]), Blocks.LANTERN.defaultBlockState(), 2);
        }
        return cy;
    }

    /**
     * Wild Outpost 2 (Qinglan Bamboo `[215, -10]`): Eastern upturned-eave Bamboo Pavilion
     * with Waystone Lodestone at `(0, 1, 0)` and sheltered open interior at `(0, 1, -4)` for Qinglan Hermit.
     */
    private int buildEasternWildOutpost(ServerLevel level, int cx, int cz) {
        int cy = resolveSafeWildSurfaceY(level, cx, cz);
        BlockPos base = new BlockPos(cx, cy - 1, cz);

        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 > 76) {
                    continue;
                }
                for (int dy = 1; dy <= 15; dy++) {
                    level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
                if (r2 <= 42) {
                    level.setBlock(base.offset(dx, -2, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                    level.setBlock(base.offset(dx, -1, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                    BlockState tile = r2 >= 30
                        ? Blocks.PRISMARINE_BRICKS.defaultBlockState()
                        : Blocks.BAMBOO_MOSAIC.defaultBlockState();
                    level.setBlock(base.offset(dx, 0, dz), tile, 2);
                }
            }
        }

        // Waystone Lodestone at [0, 1, 0]
        level.setBlock(base.offset(0, 1, 0), Blocks.LODESTONE.defaultBlockState(), 2);
        level.setBlock(base.offset(0, 2, 0), Blocks.SEA_LANTERN.defaultBlockState(), 2);

        // 4 Bamboo Pavilion Pillars at (±4, ±4) + Upturned Eave Roof
        for (int[] c : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) {
            level.setBlock(base.offset(c[0], 1, c[1]), Blocks.PRISMARINE_BRICKS.defaultBlockState(), 2);
            for (int dy = 2; dy <= 5; dy++) {
                level.setBlock(base.offset(c[0], dy, c[1]), Blocks.BAMBOO_BLOCK.defaultBlockState(), 2);
            }
        }
        Queue<BlockOp> roofOps = new ArrayDeque<>();
        enqueueUpturnedPagodaRoofTier(roofOps, base.offset(0, 5, 0), 5, true);
        enqueueCherryBlossomTree(roofOps, base.offset(6, 0, 6), true);
        while (!roofOps.isEmpty()) {
            BlockOp op = roofOps.poll();
            level.setBlock(op.pos(), op.state(), 2);
        }
        level.setBlock(base.offset(0, 8, 0), Blocks.SEA_LANTERN.defaultBlockState(), 2);
        level.setBlock(base.offset(0, 9, 0), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP), 2);
        return cy;
    }

    /**
     * Wild Outpost 3 (Rift Wasteland `[0, -236]`): Rift Obsidian Obelisk Circle
     * with Waystone Lodestone at `(0, 1, 0)` and open inner ring at `(0, 1, -4)` for Rift Observer.
     */
    private int buildRiftWildOutpost(ServerLevel level, int cx, int cz) {
        int cy = resolveSafeWildSurfaceY(level, cx, cz);
        BlockPos base = new BlockPos(cx, cy - 1, cz);

        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 > 66) {
                    continue;
                }
                for (int dy = 1; dy <= 14; dy++) {
                    level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
                if (r2 <= 54) {
                    level.setBlock(base.offset(dx, -2, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                    level.setBlock(base.offset(dx, -1, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                    BlockState tile = r2 >= 40
                        ? Blocks.CRYING_OBSIDIAN.defaultBlockState()
                        : ((dx + dz) % 4 == 0 ? Blocks.AMETHYST_BLOCK.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    level.setBlock(base.offset(dx, 0, dz), tile, 2);
                }
            }
        }

        // Waystone Lodestone Rift Anchor at [0, 1, 0]
        level.setBlock(base.offset(0, 1, 0), Blocks.LODESTONE.defaultBlockState(), 2);
        level.setBlock(base.offset(0, 2, 0), Blocks.AMETHYST_BLOCK.defaultBlockState(), 2);
        level.setBlock(base.offset(0, 3, 0), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP), 2);

        // 6 Standing Obsidian & Crying-Obsidian Rift Obelisks ringing the outpost
        int[][] obelisks = {{-6, 0}, {6, 0}, {-4, -5}, {4, -5}, {-4, 5}, {4, 5}};
        for (int i = 0; i < obelisks.length; i++) {
            int ox = obelisks[i][0];
            int oz = obelisks[i][1];
            int h = 5 + (i % 2) * 2;
            for (int dy = 1; dy <= h; dy++) {
                BlockState b = (dy == h)
                    ? Blocks.AMETHYST_BLOCK.defaultBlockState()
                    : ((dy % 2 == 0) ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : Blocks.OBSIDIAN.defaultBlockState());
                level.setBlock(base.offset(ox, dy, oz), b, 2);
            }
            level.setBlock(base.offset(ox, h + 1, oz), Blocks.SOUL_LANTERN.defaultBlockState(), 2);
        }
        return cy;
    }

    /**
     * World Boss Mingyan Dual-Phase Crater (`[0, -480]`):
     * Dramatic half-volcanic obsidian/magma (+X) vs half-jade prismarine/quartz (-X) shattered arena,
     * central magma/sea-lantern fault-line rift, 6 jagged fractured dual-element obelisks,
     * and a raised Dual-Crystal Summoning Dais.
     */
    private void buildMingyanDualPhaseCrater(ServerLevel level, int cx, int cz) {
        int cy = resolveSafeWildSurfaceY(level, cx, cz);
        BlockPos center = new BlockPos(cx, cy - 1, cz);

        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 > 196) {
                    continue;
                }
                // Clear airspace up to y+18 so Mingyan & tall fractured obelisks never clip
                for (int dy = 1; dy <= 18; dy++) {
                    level.setBlock(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
                if (r2 > 169) {
                    continue;
                }

                level.setBlock(center.offset(dx, -2, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                level.setBlock(center.offset(dx, -1, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);

                // Jagged fault-line rift zig-zagging down center (dx == riftOffset(dz))
                int riftX = ((Math.abs(dz) / 3) % 2 == 0) ? 0 : ((dz > 0) ? 1 : -1);
                boolean inFaultLine = Math.abs(dx - riftX) == 0 && r2 > 10 && r2 < 144;

                if (inFaultLine) {
                    level.setBlock(center.offset(dx, -1, dz),
                        (dz & 1) == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.SEA_LANTERN.defaultBlockState(), 2);
                    level.setBlock(center.offset(dx, 0, dz),
                        (dz & 1) == 0 ? Blocks.ORANGE_STAINED_GLASS.defaultBlockState() : Blocks.CYAN_STAINED_GLASS.defaultBlockState(), 2);
                    continue;
                }

                boolean westernVolcanic = dx >= riftX;
                BlockState tile;
                if (r2 >= 132) {
                    // Raised crater rim
                    tile = westernVolcanic
                        ? (((dx + dz) & 1) == 0 ? Blocks.GILDED_BLACKSTONE.defaultBlockState() : Blocks.BASALT.defaultBlockState())
                        : (((dx + dz) & 1) == 0 ? Blocks.DARK_PRISMARINE.defaultBlockState() : Blocks.PRISMARINE_BRICKS.defaultBlockState());
                    level.setBlock(center.offset(dx, 0, dz), tile, 2);
                    if (r2 >= 148 && Math.floorMod(dx * 5 + dz * 3, 3) == 0) {
                        level.setBlock(center.offset(dx, 1, dz),
                            westernVolcanic ? Blocks.BLACKSTONE_WALL.defaultBlockState() : Blocks.PRISMARINE_WALL.defaultBlockState(), 2);
                    }
                } else {
                    if (westernVolcanic) {
                        tile = (Math.floorMod(dx * 3 + dz, 7) == 0)
                            ? Blocks.MAGMA_BLOCK.defaultBlockState()
                            : (((dx + dz) & 1) == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.POLISHED_BASALT.defaultBlockState());
                    } else {
                        tile = (Math.floorMod(dx * 3 - dz, 7) == 0)
                            ? Blocks.SEA_LANTERN.defaultBlockState()
                            : (((dx + dz) & 1) == 0 ? Blocks.PRISMARINE_BRICKS.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState());
                    }
                    level.setBlock(center.offset(dx, 0, dz), tile, 2);
                }
            }
        }

        // Raised Dual-Crystal Summoning Dais at center (r <= 3)
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 > 9) {
                    continue;
                }
                if (r2 >= 5) {
                    Direction out = outwardHorizontal(dx, dz);
                    Block stairBlock = dx >= 0 ? Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS : Blocks.PRISMARINE_BRICK_STAIRS;
                    level.setBlock(center.offset(dx, 1, dz), stair(stairBlock, out.getOpposite(), Half.BOTTOM), 2);
                } else {
                    level.setBlock(center.offset(dx, 1, dz),
                        dx >= 0 ? Blocks.GILDED_BLACKSTONE.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState(), 2);
                }
            }
        }
        // Central Twin Split Crystals + Rift Core Spire
        level.setBlock(center.offset(1, 2, 0), Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
        level.setBlock(center.offset(1, 3, 0), Blocks.RED_STAINED_GLASS.defaultBlockState(), 2);
        level.setBlock(center.offset(-1, 2, 0), Blocks.SEA_LANTERN.defaultBlockState(), 2);
        level.setBlock(center.offset(-1, 3, 0), Blocks.CYAN_STAINED_GLASS.defaultBlockState(), 2);
        level.setBlock(center.offset(0, 2, 0), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
        level.setBlock(center.offset(0, 3, 0), Blocks.AMETHYST_BLOCK.defaultBlockState(), 2);
        level.setBlock(center.offset(0, 4, 0), Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP), 2);

        // 6 Jagged Slanted Dual-Phase Fractured Obelisks ringing the crater
        int[][] volcanicObelisks = {{9, 0}, {6, 7}, {6, -7}};
        for (int i = 0; i < volcanicObelisks.length; i++) {
            buildFracturedObelisk(level, center.offset(volcanicObelisks[i][0], 0, volcanicObelisks[i][1]), 1, 7 + (i % 2) * 2, true);
        }
        int[][] jadeObelisks = {{-9, 0}, {-6, 7}, {-6, -7}};
        for (int i = 0; i < jadeObelisks.length; i++) {
            buildFracturedObelisk(level, center.offset(jadeObelisks[i][0], 0, jadeObelisks[i][1]), -1, 7 + (i % 2) * 2, false);
        }
    }

    private void buildFracturedObelisk(ServerLevel level, BlockPos base, int leanDirX, int height, boolean volcanic) {
        BlockState primary = volcanic ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.PRISMARINE_BRICKS.defaultBlockState();
        BlockState accent = volcanic ? Blocks.GILDED_BLACKSTONE.defaultBlockState() : Blocks.QUARTZ_PILLAR.defaultBlockState();
        BlockState core = volcanic ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.SEA_LANTERN.defaultBlockState();
        BlockState tipGlass = volcanic ? Blocks.ORANGE_STAINED_GLASS.defaultBlockState() : Blocks.CYAN_STAINED_GLASS.defaultBlockState();
        BlockState flame = volcanic ? Blocks.LANTERN.defaultBlockState() : Blocks.SOUL_LANTERN.defaultBlockState();

        for (int dy = 1; dy <= height; dy++) {
            int ox = (dy >= 4) ? leanDirX : 0;
            int ox2 = (dy >= 7) ? leanDirX * 2 : ox;
            BlockState block = (dy == 2 || dy == 5) ? accent : ((dy == 4) ? core : primary);
            level.setBlock(base.offset(ox2, dy, 0), block, 2);
            if (dy <= 3) {
                level.setBlock(base.offset(0, dy, 1), primary, 2);
                level.setBlock(base.offset(0, dy, -1), primary, 2);
            }
        }
        int tipX = (height >= 7) ? leanDirX * 2 : leanDirX;
        level.setBlock(base.offset(tipX, height + 1, 0), tipGlass, 2);
        level.setBlock(base.offset(tipX, height + 2, 0), flame, 2);
    }

    private static int resolveSafeWildSurfaceY(ServerLevel level, int cx, int cz) {
        int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
        return Math.max(64, Math.min(110, h));
    }

    // -------------------------------------------------------------------------
    // MC 26.1.2 BlockState Property Helpers
    // -------------------------------------------------------------------------

    private static BlockState stair(Block block, Direction facing, Half half) {
        return block.defaultBlockState()
            .setValue(StairBlock.FACING, facing)
            .setValue(StairBlock.HALF, half);
    }

    private static BlockState slab(Block block, SlabType type) {
        return block.defaultBlockState().setValue(SlabBlock.TYPE, type);
    }

    private static BlockState pillar(Block block, Direction.Axis axis) {
        return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState hangingLantern(Block block) {
        return block.defaultBlockState().setValue(LanternBlock.HANGING, true);
    }

    private static BlockState paneEW(Block block) {
        return block.defaultBlockState()
            .setValue(CrossCollisionBlock.EAST, true)
            .setValue(CrossCollisionBlock.WEST, true);
    }

    private static BlockState wallBanner(Block block, Direction facing) {
        return block.defaultBlockState().setValue(WallBannerBlock.FACING, facing);
    }

    private static BlockState persistentLeaves(Block block) {
        return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    private static Direction outwardHorizontal(int dx, int dz) {
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0 ? Direction.EAST : Direction.WEST;
        }
        return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private static int[] readNpcPos(NpcProfileData profile) {
        int[] out = {0, 64, 0};
        JsonObject raw = profile.rawJson();
        if (raw != null && raw.has("pos") && raw.get("pos").isJsonArray()) {
            JsonArray arr = raw.getAsJsonArray("pos");
            for (int i = 0; i < Math.min(3, arr.size()); i++) {
                if (arr.get(i).isJsonPrimitive()) {
                    out[i] = arr.get(i).getAsInt();
                }
            }
        }
        return out;
    }
}
