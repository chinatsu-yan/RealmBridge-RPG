package com.realmbridge.rpg.server.dungeon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;

/**
 * Frame-sliced procedural arena builder for the two V1 dungeons inside {@code realmbridge:dungeon_pool}:
 * - Western Gothic {@code ashen_sanctum} (Scorched Corridor -> Courtyard of Penance -> Grand Boss Nave)
 * - Eastern Xianxia {@code taixu_sword_tomb} (Cloud Sword Steps -> Zhenhun Bagua Terrace -> Taixu Sword Summit)
 *
 * Places at most {@link #DEFAULT_BLOCKS_PER_TICK} blocks per Server Tick to avoid main-thread stalls,
 * supports gate unlocking (iron portcullis gates / jade spirit seals / manifesting sky bridge),
 * and sweeps expanded slot bounds cleanly on dungeon recycle with zero floating leftover blocks.
 */
public final class DungeonArenaBuilder {
    public static final int DEFAULT_BLOCKS_PER_TICK = 1600;

    /** Strict local-offset bounding box guaranteed to be swept completely by {@link #createClearJob}. */
    public static final int CLEAR_MIN_X = 90;
    public static final int CLEAR_MAX_X = 166;
    public static final int CLEAR_MIN_Y = 56;
    public static final int CLEAR_MAX_Y = 104;
    public static final int CLEAR_MIN_Z = 10;
    public static final int CLEAR_MAX_Z = 252;

    public record BlockPlacement(int x, int y, int z, BlockState state) {}

    public static final class BuildJob {
        private final Deque<BlockPlacement> queue;
        private final BuildJob preSweep;
        private final int totalBlocks;
        private int placedBlocks = 0;

        // Streaming box-clear mode (zero heap allocation for ~917k-voxel slot sweeps)
        private final boolean boxClearMode;
        private final int minX;
        private final int maxX;
        private final int minY;
        private final int maxY;
        private final int minZ;
        private final int maxZ;
        private final BlockState fillState;
        private int curX;
        private int curY;
        private int curZ;
        private boolean clearDone;

        public BuildJob(Deque<BlockPlacement> queue) {
            this(queue, null);
        }

        private BuildJob(Deque<BlockPlacement> queue, BuildJob preSweep) {
            this.queue = queue;
            this.preSweep = preSweep;
            this.totalBlocks = queue.size();
            this.boxClearMode = false;
            this.minX = 0;
            this.maxX = 0;
            this.minY = 0;
            this.maxY = 0;
            this.minZ = 0;
            this.maxZ = 0;
            this.fillState = Blocks.AIR.defaultBlockState();
            this.clearDone = true;
        }

        private BuildJob(int minX, int maxX, int minY, int maxY, int minZ, int maxZ, BlockState fillState) {
            this.queue = null;
            this.preSweep = null;
            this.boxClearMode = true;
            this.minX = minX;
            this.maxX = maxX;
            this.minY = minY;
            this.maxY = maxY;
            this.minZ = minZ;
            this.maxZ = maxZ;
            this.fillState = fillState;
            this.curX = minX;
            this.curY = maxY;
            this.curZ = minZ;
            this.clearDone = (minX > maxX || minY > maxY || minZ > maxZ);
            this.totalBlocks = this.clearDone ? 0 : (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        }

        public boolean isComplete() {
            if (this.preSweep != null && !this.preSweep.isComplete()) {
                return false;
            }
            return this.boxClearMode ? this.clearDone : this.queue.isEmpty();
        }

        public float progress() {
            if (this.preSweep != null && !this.preSweep.isComplete()) {
                return this.preSweep.progress() * 0.25F;
            }
            float mainProg = this.totalBlocks <= 0 ? 1.0F : Math.min(1.0F, (float) this.placedBlocks / this.totalBlocks);
            return this.preSweep != null ? 0.25F + mainProg * 0.75F : mainProg;
        }

        public int step(ServerLevel level, int budget) {
            if (isComplete() || budget <= 0) {
                return 0;
            }
            if (this.preSweep != null && !this.preSweep.isComplete()) {
                return this.preSweep.step(level, budget);
            }
            int count = 0;
            int scans = 0;
            int maxScans = this.boxClearMode ? Math.max(budget, budget * 64) : Math.max(budget, budget * 24);
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

            if (this.boxClearMode) {
                boolean targetIsAir = this.fillState.isAir();
                while (count < budget && scans < maxScans && !this.clearDone) {
                    cursor.set(this.curX, this.curY, this.curZ);
                    advanceClearCursor();
                    scans++;
                    this.placedBlocks++;
                    if (targetIsAir && level.getBlockState(cursor).isAir()) {
                        continue;
                    }
                    level.setBlock(cursor, this.fillState, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
                    count++;
                }
                return count;
            }

            while (count < budget && scans < maxScans && !this.queue.isEmpty()) {
                BlockPlacement p = this.queue.pollFirst();
                scans++;
                this.placedBlocks++;
                cursor.set(p.x(), p.y(), p.z());
                if (p.state().isAir() && level.getBlockState(cursor).isAir()) {
                    continue;
                }
                level.setBlock(cursor, p.state(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
                count++;
            }
            return count;
        }

        private void advanceClearCursor() {
            this.curY--;
            if (this.curY < this.minY) {
                this.curY = this.maxY;
                this.curX++;
                if (this.curX > this.maxX) {
                    this.curX = this.minX;
                    this.curZ++;
                    if (this.curZ > this.maxZ) {
                        this.clearDone = true;
                    }
                }
            }
        }
    }

    /**
     * Deduplicating local-coordinate canvas that enforces {@link #CLEAR_MIN_X}..{@link #CLEAR_MAX_Z} bounds
     * and orders structural blocks ahead of decorative fixtures (carpets, hanging lanterns, campfires, chains).
     */
    private static final class ArenaCanvas {
        private final int ox;
        private final int oz;
        private final Map<Long, BlockState> blocks = new LinkedHashMap<>(24_576);

        private ArenaCanvas(int ox, int oz) {
            this.ox = ox;
            this.oz = oz;
        }

        void set(int localX, int y, int localZ, BlockState state) {
            if (localX < CLEAR_MIN_X || localX > CLEAR_MAX_X
                || y < CLEAR_MIN_Y || y > CLEAR_MAX_Y
                || localZ < CLEAR_MIN_Z || localZ > CLEAR_MAX_Z) {
                return;
            }
            this.blocks.put(BlockPos.asLong(this.ox + localX, y, this.oz + localZ), state);
        }

        void setIfAbsent(int localX, int y, int localZ, BlockState state) {
            if (localX < CLEAR_MIN_X || localX > CLEAR_MAX_X
                || y < CLEAR_MIN_Y || y > CLEAR_MAX_Y
                || localZ < CLEAR_MIN_Z || localZ > CLEAR_MAX_Z) {
                return;
            }
            this.blocks.putIfAbsent(BlockPos.asLong(this.ox + localX, y, this.oz + localZ), state);
        }

        Deque<BlockPlacement> toQueue() {
            Deque<BlockPlacement> queue = new ArrayDeque<>(this.blocks.size());
            List<BlockPlacement> fixtures = new ArrayList<>(1024);
            for (Map.Entry<Long, BlockState> entry : this.blocks.entrySet()) {
                long packed = entry.getKey();
                int x = BlockPos.getX(packed);
                int y = BlockPos.getY(packed);
                int z = BlockPos.getZ(packed);
                BlockState state = entry.getValue();
                BlockPlacement placement = new BlockPlacement(x, y, z, state);
                if (isFixtureBlock(state.getBlock())) {
                    fixtures.add(placement);
                } else {
                    queue.addLast(placement);
                }
            }
            for (BlockPlacement fixture : fixtures) {
                queue.addLast(fixture);
            }
            return queue;
        }

        private static boolean isFixtureBlock(Block block) {
            return block == Blocks.RED_CARPET
                || block == Blocks.SOUL_LANTERN
                || block == Blocks.LANTERN
                || block == Blocks.SOUL_CAMPFIRE
                || block == Blocks.CAMPFIRE
                || block == Blocks.IRON_CHAIN
                || block == Blocks.IRON_BARS
                || block == Blocks.END_ROD;
        }
    }

    private DungeonArenaBuilder() {}

    public static BuildJob createBuildJob(String dungeonId, int originX, int originZ) {
        ArenaCanvas canvas = new ArenaCanvas(originX, originZ);
        if ("taixu_sword_tomb".equals(dungeonId)) {
            buildTaixuSwordTomb(canvas);
        } else {
            buildAshenSanctum(canvas);
        }
        BuildJob preSweep = createClearJob(dungeonId, originX, originZ);
        return new BuildJob(canvas.toQueue(), preSweep);
    }

    public static BuildJob createClearJob(String dungeonId, int originX, int originZ) {
        return new BuildJob(
            originX + CLEAR_MIN_X,
            originX + CLEAR_MAX_X,
            CLEAR_MIN_Y,
            CLEAR_MAX_Y,
            originZ + CLEAR_MIN_Z,
            originZ + CLEAR_MAX_Z,
            Blocks.AIR.defaultBlockState()
        );
    }

    /**
     * Unlocks a progression gate or manifests the Taixu floating spirit bridge after a room clears.
     */
    public static void openGate(ServerLevel level, String dungeonId, int originX, int originZ, String gateId) {
        if (gateId == null || gateId.isBlank()) {
            return;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        if ("ashen_sanctum".equals(dungeonId)) {
            int gateZ = "gate_corridor".equals(gateId) ? 93 : 170;
            for (int x = 122; x <= 134; x++) {
                for (int y = 64; y <= 70; y++) {
                    pos.set(originX + x, y, originZ + gateZ);
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        } else if ("taixu_sword_tomb".equals(dungeonId)) {
            if ("gate_steps".equals(gateId)) {
                for (int x = 122; x <= 134; x++) {
                    for (int y = 72; y <= 78; y++) {
                        pos.set(originX + x, y, originZ + 94);
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            } else if ("bridge_taixu_summit".equals(gateId)) {
                // Manifest glowing jade-and-quartz ascending sky bridge from Terrace (z=168, y=71) to Summit (z=176, y=79)
                BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
                BlockState prismarineBricks = Blocks.PRISMARINE_BRICKS.defaultBlockState();
                BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
                BlockState smoothQuartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
                BlockState air = Blocks.AIR.defaultBlockState();
                for (int step = 0; step <= 8; step++) {
                    int z = 168 + step;
                    int y = 71 + step;
                    for (int x = 124; x <= 132; x++) {
                        BlockState bs;
                        if (x == 124 || x == 132) {
                            bs = seaLantern;
                        } else if (x >= 127 && x <= 129) {
                            bs = smoothQuartz;
                        } else {
                            bs = prismarineBricks;
                        }
                        pos.set(originX + x, y, originZ + z);
                        level.setBlock(pos, bs, Block.UPDATE_CLIENTS);
                        if (x >= 125 && x <= 131) {
                            pos.set(originX + x, y - 1, originZ + z);
                            level.setBlock(pos, darkPrismarine, Block.UPDATE_CLIENTS);
                        }
                        for (int airY = y + 1; airY <= y + 6; airY++) {
                            pos.set(originX + x, airY, originZ + z);
                            level.setBlock(pos, air, Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
        }
    }

    // ==================== Ashen Sanctum (Western Gothic Cathedral) ====================

    private static void buildAshenSanctum(ArenaCanvas c) {
        BlockState deepslateBricks = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState deepslateTiles = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState crackedDeepslate = Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState();
        BlockState blackstone = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
        BlockState blackstoneBricks = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState crackedBlackstone = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState chiseledBlackstone = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
        BlockState gildedBlackstone = Blocks.GILDED_BLACKSTONE.defaultBlockState();
        BlockState cryingObsidian = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
        BlockState carpet = Blocks.RED_CARPET.defaultBlockState();
        BlockState ironGateX = ironBarGateX();
        BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState();
        BlockState soulLanternHang = hangingLantern(Blocks.SOUL_LANTERN);
        BlockState soulCampfire = Blocks.SOUL_CAMPFIRE.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState shroomlight = Blocks.SHROOMLIGHT.defaultBlockState();
        BlockState glowstone = Blocks.GLOWSTONE.defaultBlockState();
        BlockState redGlass = Blocks.RED_STAINED_GLASS.defaultBlockState();
        BlockState orangeGlass = Blocks.ORANGE_STAINED_GLASS.defaultBlockState();
        BlockState yellowGlass = Blocks.YELLOW_STAINED_GLASS.defaultBlockState();
        BlockState purpleGlass = Blocks.PURPLE_STAINED_GLASS.defaultBlockState();
        BlockState barrier = Blocks.BARRIER.defaultBlockState();

        // -------- Room 1: Scorched Corridor (x=114..142, z=16..93, floor y=63) --------
        fillGothicFloor(c, 114, 142, 16, 93, 63, deepslateBricks, deepslateTiles, crackedDeepslate, blackstoneBricks, gildedBlackstone);

        // Tattered crimson processional carpet along center nave (x=126..130, z=20..90)
        for (int z = 20; z <= 90; z++) {
            for (int x = 126; x <= 130; x++) {
                boolean scorchedGap = ((z == 42 || z == 43) && (x == 127 || x == 128))
                    || ((z == 66 || z == 67) && (x == 128 || x == 129));
                if (!scorchedGap) {
                    c.set(x, 64, z, carpet);
                }
            }
        }

        // Ember magma floor fissures cutting dramatically across Room 1 (flat at y=63)
        carveMagmaFissure(c, 117, 34, 125, 39, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 139, 36, 131, 41, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 118, 61, 138, 65, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 121, 82, 135, 84, 63, magma, crackedBlackstone, cryingObsidian);

        // Ruined dark-oak cathedral pews along flanking outer aisles (clear of center & all mob spawns)
        int[] room1PewZ = {29, 35, 41, 51, 59, 65, 75};
        for (int pz : room1PewZ) {
            buildRuinedPew(c, 117, 120, 64, pz, Direction.NORTH);
            buildRuinedPew(c, 136, 139, 64, pz, Direction.NORTH);
        }

        // Flanking nave columns & Gothic lancet walls (x=114 & x=142, y=64..74)
        buildGothicSideWalls(c, 114, 142, 16, 93, 64, 74, 12,
            blackstone, blackstoneBricks, chiseledBlackstone, gildedBlackstone,
            redGlass, orangeGlass, shroomlight, barrier);

        // Entrance cathedral facade wall at z=16 (x=114..142, y=64..77)
        buildEntranceCathedralWall(c, 114, 142, 16, 64, 77,
            blackstone, blackstoneBricks, chiseledBlackstone, gildedBlackstone,
            redGlass, orangeGlass, shroomlight, soulLantern, barrier);

        // Overhead Gothic pointed ribbed vault arches (Room 1, apex y=78)
        int[] room1Arches = {24, 36, 48, 60, 72, 84};
        for (int az : room1Arches) {
            buildGothicVaultArch(c, 115, 141, az, 64, 71, 78,
                chiseledBlackstone, blackstoneBricks, gildedBlackstone, soulLantern);
        }
        // Longitudinal vault ridge spine & dark roof webbing over Room 1
        buildVaultRidgeAndRoof(c, 115, 141, 17, 92, 71, 78, blackstoneBricks, deepslateTiles, barrier);

        // Hanging IRON_CHAIN + SOUL_LANTERN chandeliers suspended from Room 1 arches (y=72..77)
        for (int cz : new int[]{36, 60, 84}) {
            buildHangingChandelier(c, 128, 77, 73, cz, gildedBlackstone, soulLanternHang);
        }

        // Two Holy Braziers flanking Room 1 exit at exact gameplay coordinates (120,64..65,86) & (136,64..65,86)
        buildHolyBrazier(c, 120, 64, 86, chiseledBlackstone, gildedBlackstone, soulCampfire);
        buildHolyBrazier(c, 136, 64, 86, chiseledBlackstone, gildedBlackstone, soulCampfire);

        // Ornate Gothic arched portcullis gate at z=93 (gate_corridor: x=122..134, y=64..70; spans Room 2 wings x=108..148)
        buildGothicGatehouse(c, 108, 148, 93, 64, 70, 80, 122, 134,
            blackstone, blackstoneBricks, chiseledBlackstone, gildedBlackstone,
            ironGateX, redGlass, soulLantern, soulCampfire, barrier);

        // -------- Room 2: Courtyard of Penance (x=108..148, z=94..170, floor y=63) --------
        fillGothicFloor(c, 108, 148, 94, 170, 63, deepslateBricks, deepslateTiles, crackedDeepslate, blackstoneBricks, gildedBlackstone);

        // Central Penance Obsidian/Magma Seal centered at (128, 63, 134)
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist <= 5.4) {
                    BlockState seal;
                    if (dist >= 4.4) {
                        seal = ((Math.abs(dx) + Math.abs(dz)) % 2 == 0) ? magma : gildedBlackstone;
                    } else if (Math.abs(dx) == 2 && Math.abs(dz) <= 2 || Math.abs(dz) == 2 && Math.abs(dx) <= 2) {
                        seal = magma;
                    } else if (dx == 0 && dz == 0) {
                        seal = gold;
                    } else {
                        seal = cryingObsidian;
                    }
                    c.set(128 + dx, 63, 134 + dz, seal);
                }
            }
        }
        // Four diagonal molten ember floor fissures radiating from the Penance Seal
        carveMagmaFissure(c, 124, 130, 114, 112, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 132, 130, 142, 112, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 124, 138, 114, 156, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 132, 138, 142, 156, 63, magma, crackedBlackstone, cryingObsidian);

        // Ruined pews tucked into far outer cloister aisles (well clear of (120,138) & (128,134) spawns)
        for (int pz : new int[]{106, 114, 122, 148, 156}) {
            buildRuinedPew(c, 110, 113, 64, pz, Direction.NORTH);
            buildRuinedPew(c, 143, 146, 64, pz, Direction.NORTH);
        }

        // Cloister Gothic side walls with glowing lancets (x=108 & x=148, y=64..76)
        buildGothicSideWalls(c, 108, 148, 94, 170, 64, 76, 14,
            blackstone, blackstoneBricks, chiseledBlackstone, gildedBlackstone,
            redGlass, orangeGlass, shroomlight, barrier);

        // Overhead Gothic pointed ribbed vault arches spanning Courtyard (apex y=80)
        int[] room2Arches = {104, 118, 132, 146, 160};
        for (int az : room2Arches) {
            buildGothicVaultArch(c, 109, 147, az, 64, 72, 80,
                chiseledBlackstone, blackstoneBricks, gildedBlackstone, soulLantern);
        }
        buildVaultRidgeAndRoof(c, 109, 147, 95, 169, 72, 80, blackstoneBricks, deepslateTiles, barrier);

        // Three grand hanging chandeliers down Courtyard spine (y=74..79)
        for (int cz : new int[]{118, 132, 146}) {
            buildHangingChandelier(c, 128, 79, 74, cz, gildedBlackstone, soulLanternHang);
        }

        // Ornate Gothic Boss Gate at z=170 (x=122..134, y=64..70 clearable by openGate; spans Room 3 wings x=102..154)
        buildGothicGatehouse(c, 102, 154, 170, 64, 70, 85, 122, 134,
            blackstone, blackstoneBricks, chiseledBlackstone, gildedBlackstone,
            ironGateX, redGlass, soulLantern, soulCampfire, barrier);

        // -------- Room 3: Grand Boss Nave (x=102..154, z=171..242, floor y=63) --------
        fillGothicFloor(c, 102, 154, 171, 242, 63, deepslateBricks, deepslateTiles, crackedDeepslate, blackstoneBricks, gildedBlackstone);

        // Processional crimson carpet leading from Boss Gate into Boss Alkas's arena
        for (int z = 172; z <= 199; z++) {
            for (int x = 126; x <= 130; x++) {
                if (!(z == 187 && x == 128)) {
                    c.set(x, 64, z, carpet);
                }
            }
        }

        // Boss Alkas Grand Magma Cross & Solar Ring Emblem centered at (128, 63, 214)
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist >= 11.2 && dist <= 12.4) {
                    BlockState ring = ((dx + dz) % 2 == 0) ? gildedBlackstone : cryingObsidian;
                    c.set(128 + dx, 63, 214 + dz, ring);
                } else if (dist >= 7.6 && dist <= 8.4) {
                    c.set(128 + dx, 63, 214 + dz, blackstoneBricks);
                }
            }
        }
        for (int d = -10; d <= 10; d++) {
            c.set(128 + d, 63, 214, magma);
            c.set(128, 63, 214 + d, magma);
        }
        c.set(128, 63, 214, gold);
        // Diagonal glowing magma floor fissures framing Boss Alkas's nave
        carveMagmaFissure(c, 118, 204, 107, 185, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 138, 204, 149, 185, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 118, 224, 108, 234, 63, magma, crackedBlackstone, cryingObsidian);
        carveMagmaFissure(c, 138, 224, 148, 234, 63, magma, crackedBlackstone, cryingObsidian);

        // Tall buttressed Gothic nave walls with glowing crimson/amber/gold lancet windows (x=102 & x=154)
        buildGothicSideWalls(c, 102, 154, 171, 242, 64, 78, 14,
            blackstone, blackstoneBricks, chiseledBlackstone, gildedBlackstone,
            redGlass, yellowGlass, shroomlight, barrier);

        // Monumental soaring Gothic Pointed Ribbed Vault Arches (apex y=85 for Boss Alkas's giant wings!)
        int[] room3Arches = {180, 194, 208, 222, 236};
        for (int az : room3Arches) {
            buildGothicVaultArch(c, 105, 151, az, 64, 75, 85,
                chiseledBlackstone, blackstoneBricks, gildedBlackstone, soulLantern);
            // Side-aisle transverse flying-buttress arches tying bundled nave piers to outer lancet walls
            c.set(103, 75, az, stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.TOP));
            c.set(104, 75, az, stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.TOP));
            c.set(103, 76, az, blackstoneBricks);
            c.set(104, 76, az, blackstoneBricks);
            c.set(103, 77, az, gildedBlackstone);
            c.set(104, 77, az, blackstoneBricks);

            c.set(152, 75, az, stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.TOP));
            c.set(153, 75, az, stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.TOP));
            c.set(152, 76, az, blackstoneBricks);
            c.set(153, 76, az, blackstoneBricks);
            c.set(152, 77, az, blackstoneBricks);
            c.set(153, 77, az, gildedBlackstone);
        }
        buildVaultRidgeAndRoof(c, 105, 151, 172, 241, 75, 85, blackstoneBricks, deepslateTiles, barrier);

        // Four flanking suspended nave chandeliers (placed off center at x=116 & 140, y=76..81, leaving Alkas's flight lane wide open!)
        for (int cz : new int[]{194, 222}) {
            buildHangingChandelier(c, 116, 81, 76, cz, gildedBlackstone, soulLanternHang);
            buildHangingChandelier(c, 140, 81, 76, cz, gildedBlackstone, soulLanternHang);
        }

        // Grand Backlit Stained-Glass Rose Window Wall (z=242, backlit at z=243, sealed backing at z=244)
        buildRoseWindowApseWall(c, 102, 154, 242, 64, 86,
            blackstone, blackstoneBricks, chiseledBlackstone, gildedBlackstone,
            redGlass, orangeGlass, yellowGlass, purpleGlass, glowstone, shroomlight, barrier);

        // Raised Stepped Cathedral Altar beneath the Rose Window (z=235..241, well behind Alkas at z=214)
        buildCathedralAltar(c, 128, 235, 241, 64,
            blackstoneBricks, chiseledBlackstone, gildedBlackstone, gold, carpet, soulCampfire, soulLantern);
    }

    private static void fillGothicFloor(
        ArenaCanvas c,
        int minX,
        int maxX,
        int minZ,
        int maxZ,
        int y,
        BlockState bricks,
        BlockState tiles,
        BlockState cracked,
        BlockState border,
        BlockState gilded
    ) {
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                boolean isOuter = (x == minX || x == maxX || z == minZ || z == maxZ);
                boolean isTrim = (x == minX + 1 || x == maxX - 1);
                BlockState state;
                if (isOuter) {
                    state = border;
                } else if (isTrim) {
                    state = (z % 6 == 0) ? gilded : border;
                } else {
                    int hash = Math.floorMod(x * 73 + z * 137 + x * z * 13, 19);
                    if (hash == 0 || hash == 7) {
                        state = cracked;
                    } else if (((x >> 1) + (z >> 1)) % 2 == 0) {
                        state = tiles;
                    } else {
                        state = bricks;
                    }
                }
                c.set(x, y, z, state);
            }
        }
    }

    private static void carveMagmaFissure(
        ArenaCanvas c,
        int x0,
        int z0,
        int x1,
        int z1,
        int y,
        BlockState magma,
        BlockState cracked,
        BlockState crying
    ) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        if (steps <= 0) {
            c.set(x0, y, z0, magma);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            int wiggle = (int) Math.round(Math.sin(t * Math.PI * 2.5) * 0.9);
            int x = (int) Math.round(x0 + (x1 - x0) * t);
            int z = (int) Math.round(z0 + (z1 - z0) * t);
            if (Math.abs(x1 - x0) >= Math.abs(z1 - z0)) {
                z += wiggle;
            } else {
                x += wiggle;
            }
            c.set(x, y, z, (i % 4 == 0) ? crying : magma);
            c.set(x + 1, y, z, cracked);
            if (i % 3 == 1) {
                c.set(x, y, z + 1, cracked);
            }
        }
    }

    private static void buildRuinedPew(ArenaCanvas c, int minX, int maxX, int y, int z, Direction facing) {
        BlockState pewStair = stair(Blocks.DARK_OAK_STAIRS, facing, Half.BOTTOM);
        BlockState pewSlab = slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM);
        for (int x = minX; x <= maxX; x++) {
            int hash = Math.floorMod(x * 37 + z * 53, 11);
            if (hash == 0) {
                // Intentional war-torn broken gap
                continue;
            }
            if (x == minX || x == maxX) {
                c.set(x, y, z, (hash % 3 == 0) ? pewSlab : pewStair);
            } else {
                c.set(x, y, z, (hash == 5) ? pewSlab : pewStair);
            }
        }
    }

    private static void buildGothicSideWalls(
        ArenaCanvas c,
        int minX,
        int maxX,
        int minZ,
        int maxZ,
        int minY,
        int maxY,
        int bayStride,
        BlockState wall,
        BlockState bricks,
        BlockState chiseled,
        BlockState gilded,
        BlockState glassPrimary,
        BlockState glassSecondary,
        BlockState backlight,
        BlockState barrier
    ) {
        for (int z = minZ; z <= maxZ; z++) {
            int relZ = z - minZ;
            int bayOffset = Math.floorMod(relZ, bayStride);
            boolean isButtress = (bayOffset == 0 || bayOffset == 1 || bayOffset == bayStride - 1);
            boolean isWindowCol = (bayOffset >= 4 && bayOffset <= bayStride - 4) && (bayOffset % 2 == 0);

            for (int y = minY; y <= maxY; y++) {
                BlockState s;
                if (y <= minY + 1) {
                    s = bricks;
                } else if (y == maxY - 1) {
                    s = (z % 4 == 0) ? gilded : chiseled;
                } else if (y == maxY) {
                    s = bricks;
                } else if (isButtress) {
                    s = (y % 4 == 0) ? chiseled : bricks;
                } else if (isWindowCol && y >= minY + 3 && y <= maxY - 3) {
                    s = ((y + z) % 3 == 0) ? glassSecondary : glassPrimary;
                    // Backlight lancet window from 1 block behind the wall
                    c.set(minX - 1, y, z, backlight);
                    c.set(maxX + 1, y, z, backlight);
                } else {
                    s = wall;
                }
                c.set(minX, y, z, s);
                c.set(maxX, y, z, s);
            }
            // Top barrier seal up above side walls
            for (int y = maxY + 1; y <= maxY + 5; y++) {
                c.set(minX, y, z, barrier);
                c.set(maxX, y, z, barrier);
            }
            // Interior wall buttress pilaster relief
            if (bayOffset == 0) {
                for (int y = minY; y <= maxY - 1; y++) {
                    BlockState pilaster = (y == minY || y == maxY - 2) ? gilded : bricks;
                    c.set(minX + 1, y, z, pilaster);
                    c.set(maxX - 1, y, z, pilaster);
                }
            }
        }
    }

    private static void buildEntranceCathedralWall(
        ArenaCanvas c,
        int minX,
        int maxX,
        int z,
        int minY,
        int maxY,
        BlockState wall,
        BlockState bricks,
        BlockState chiseled,
        BlockState gilded,
        BlockState redGlass,
        BlockState orangeGlass,
        BlockState backlight,
        BlockState lantern,
        BlockState barrier
    ) {
        int midX = (minX + maxX) / 2;
        for (int x = minX; x <= maxX; x++) {
            int dx = Math.abs(x - midX);
            for (int y = minY; y <= maxY; y++) {
                boolean lancet = (dx == 0 || dx == 4) && y >= minY + 3 && y <= maxY - 3;
                BlockState s;
                if (y <= minY + 1 || y == maxY) {
                    s = bricks;
                } else if (lancet) {
                    s = (y % 2 == 0) ? orangeGlass : redGlass;
                    c.set(x, y, z - 1, backlight);
                } else if (dx == 2 || dx == 6) {
                    s = (y % 4 == 0) ? gilded : chiseled;
                } else {
                    s = wall;
                }
                c.set(x, y, z, s);
            }
            for (int y = maxY + 1; y <= maxY + 3; y++) {
                c.set(x, y, z, barrier);
            }
        }
        // Flanking soul-lantern entry sconces
        c.set(midX - 5, minY + 3, z + 1, chiseled);
        c.set(midX - 5, minY + 4, z + 1, lantern);
        c.set(midX + 5, minY + 3, z + 1, chiseled);
        c.set(midX + 5, minY + 4, z + 1, lantern);
    }

    /**
     * Builds a soaring Gothic pointed ribbed vault arch anchored at {@code leftX} and {@code rightX},
     * springing upward from {@code springY} to a pointed keystone apex at {@code apexY}.
     */
    private static void buildGothicVaultArch(
        ArenaCanvas c,
        int leftX,
        int rightX,
        int z,
        int baseY,
        int springY,
        int apexY,
        BlockState pierBody,
        BlockState archStone,
        BlockState gilded,
        BlockState lantern
    ) {
        BlockState stairLeftUnder = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.TOP);
        BlockState stairRightUnder = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.TOP);
        BlockState stairLeftCap = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM);
        BlockState stairRightCap = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM);

        // Bundled Gothic column piers at leftX and rightX
        for (int y = baseY; y <= springY; y++) {
            BlockState s = (y == baseY || y == springY) ? gilded : pierBody;
            c.set(leftX, y, z, s);
            c.set(rightX, y, z, s);
        }
        // Base plinth stairs & glowing sconce brackets
        c.set(leftX + 1, baseY, z, stairLeftCap);
        c.set(rightX - 1, baseY, z, stairRightCap);
        c.set(leftX + 1, baseY + 4, z, stairLeftUnder);
        c.set(leftX + 1, baseY + 5, z, lantern);
        c.set(rightX - 1, baseY + 4, z, stairRightUnder);
        c.set(rightX - 1, baseY + 5, z, lantern);

        // Pointed Gothic ogive curve from (leftX, springY) & (rightX, springY) -> (midX, apexY)
        int midX = (leftX + rightX) / 2;
        int halfSpan = Math.max(1, midX - leftX);
        int rise = Math.max(2, apexY - springY);
        int prevY = springY;
        for (int step = 0; step <= halfSpan; step++) {
            double t = (double) step / halfSpan;
            // Pointed arch profile: steep spring, crisp ogive rise into keystone
            double curve = Math.pow(t, 0.72);
            int y = springY + (int) Math.round(curve * rise);
            int lx = leftX + step;
            int rx = rightX - step;

            // Connect vertical jumps smoothly so the rib never has diagonal gaps
            for (int fillY = Math.min(prevY, y); fillY <= y; fillY++) {
                c.set(lx, fillY, z, archStone);
                c.set(rx, fillY, z, archStone);
            }
            // Sculpted inverted stair soffit lining underside of the Gothic rib
            if (step > 0 && step < halfSpan) {
                c.set(lx, y - 1, z, stairLeftUnder);
                c.set(rx, y - 1, z, stairRightUnder);
            }
            // Upper spandrel rib backing
            if (y + 1 <= apexY) {
                c.set(lx, y + 1, z, archStone);
                c.set(rx, y + 1, z, archStone);
            }
            prevY = y;
        }
        // Gilded keystone boss at the pointed apex
        c.set(midX, apexY, z, gilded);
        c.set(midX, apexY - 1, z, archStone);
    }

    private static void buildVaultRidgeAndRoof(
        ArenaCanvas c,
        int leftX,
        int rightX,
        int minZ,
        int maxZ,
        int springY,
        int apexY,
        BlockState ribStone,
        BlockState vaultWeb,
        BlockState barrier
    ) {
        int midX = (leftX + rightX) / 2;
        BlockState topSlab = slab(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, SlabType.TOP);
        int quarterXLeft = (leftX + midX) / 2;
        int quarterXRight = (rightX + midX) / 2;
        int quarterY = springY + (int) Math.round(Math.pow(0.5, 0.72) * (apexY - springY)) + 1;

        for (int z = minZ; z <= maxZ; z++) {
            // Central longitudinal spine rib
            c.set(midX, apexY, z, ribStone);
            c.set(midX - 1, apexY, z, topSlab);
            c.set(midX + 1, apexY, z, topSlab);
            // Side purlin ribs tying arches together
            c.set(quarterXLeft, quarterY, z, ribStone);
            c.set(quarterXRight, quarterY, z, ribStone);
            // Ribbed cathedral roof canopy with dramatic open clerestory slots between bays
            if (z % 4 != 0) {
                c.setIfAbsent(midX - 2, apexY, z, vaultWeb);
                c.setIfAbsent(midX + 2, apexY, z, vaultWeb);
            }
            c.setIfAbsent(midX, apexY + 1, z, barrier);
        }
    }

    private static void buildHangingChandelier(
        ArenaCanvas c,
        int x,
        int topY,
        int ringY,
        int z,
        BlockState hubBlock,
        BlockState hangingSoulLantern
    ) {
        BlockState chainY = pillar(Blocks.IRON_CHAIN, Direction.Axis.Y);
        BlockState bars = ironBarCross();
        for (int y = topY; y >= ringY + 1; y--) {
            c.set(x, y, z, chainY);
        }
        c.set(x, ringY, z, hubBlock);
        c.set(x - 1, ringY, z, bars);
        c.set(x + 1, ringY, z, bars);
        c.set(x, ringY, z - 1, bars);
        c.set(x, ringY, z + 1, bars);
        // Four hanging soul lanterns suspended around the wrought-iron frame
        c.set(x - 1, ringY - 1, z, hangingSoulLantern);
        c.set(x + 1, ringY - 1, z, hangingSoulLantern);
        c.set(x, ringY - 1, z - 1, hangingSoulLantern);
        c.set(x, ringY - 1, z + 1, hangingSoulLantern);
    }

    private static void buildHolyBrazier(
        ArenaCanvas c,
        int x,
        int y,
        int z,
        BlockState pillar,
        BlockState gilded,
        BlockState soulCampfire
    ) {
        c.set(x, y - 1, z, gilded);
        c.set(x, y, z, pillar);
        c.set(x, y + 1, z, soulCampfire);
    }

    private static void buildGothicGatehouse(
        ArenaCanvas c,
        int minX,
        int maxX,
        int z,
        int minY,
        int gateMaxY,
        int archTopY,
        int gateMinX,
        int gateMaxX,
        BlockState wall,
        BlockState bricks,
        BlockState chiseled,
        BlockState gilded,
        BlockState ironGateX,
        BlockState redGlass,
        BlockState lantern,
        BlockState campfire,
        BlockState barrier
    ) {
        int midX = (gateMinX + gateMaxX) / 2;
        BlockState stairLeftUnder = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.TOP);
        BlockState stairRightUnder = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.TOP);

        for (int x = minX; x <= maxX; x++) {
            boolean inGateX = (x >= gateMinX && x <= gateMaxX);
            boolean isPier = (x == gateMinX - 1 || x == gateMinX - 2 || x == gateMaxX + 1 || x == gateMaxX + 2);
            for (int y = minY; y <= archTopY; y++) {
                if (inGateX && y <= gateMaxY) {
                    // Exact clearable portcullis aperture for openGate(...)
                    c.set(x, y, z, ironGateX);
                } else if (isPier) {
                    c.set(x, y, z, (y % 4 == 0) ? gilded : chiseled);
                } else if (inGateX) {
                    // Carved Gothic pointed tympanum above the portcullis (y > gateMaxY)
                    int distFromCenter = Math.abs(x - midX);
                    int archRimY = gateMaxY + 1 + Math.max(0, 4 - distFromCenter / 2);
                    if (y == gateMaxY + 1 && distFromCenter >= 4) {
                        c.set(x, y, z, x < midX ? stairLeftUnder : stairRightUnder);
                    } else if (distFromCenter <= 1 && y >= gateMaxY + 2 && y <= gateMaxY + 4) {
                        c.set(x, y, z, redGlass);
                    } else if (y == archRimY) {
                        c.set(x, y, z, gilded);
                    } else {
                        c.set(x, y, z, bricks);
                    }
                } else {
                    c.set(x, y, z, (y == minY || y == archTopY) ? bricks : wall);
                }
            }
            // Overhead containment above gate wall
            for (int y = archTopY + 1; y <= archTopY + 3; y++) {
                c.set(x, y, z, barrier);
            }
        }
        // Buttressed gatehouse sconces & twin elevated braziers flanking the portcullis
        c.set(gateMinX - 2, minY + 4, z - 1, bricks);
        c.set(gateMinX - 2, minY + 5, z - 1, lantern);
        c.set(gateMaxX + 2, minY + 4, z - 1, bricks);
        c.set(gateMaxX + 2, minY + 5, z - 1, lantern);

        c.set(gateMinX - 2, gateMaxY + 1, z - 1, gilded);
        c.set(gateMinX - 2, gateMaxY + 2, z - 1, campfire);
        c.set(gateMaxX + 2, gateMaxY + 1, z - 1, gilded);
        c.set(gateMaxX + 2, gateMaxY + 2, z - 1, campfire);
    }

    private static void buildRoseWindowApseWall(
        ArenaCanvas c,
        int minX,
        int maxX,
        int z,
        int minY,
        int maxY,
        BlockState wall,
        BlockState bricks,
        BlockState chiseled,
        BlockState gilded,
        BlockState redGlass,
        BlockState orangeGlass,
        BlockState yellowGlass,
        BlockState purpleGlass,
        BlockState glowstone,
        BlockState shroomlight,
        BlockState barrier
    ) {
        int centerX = (minX + maxX) / 2; // 128
        int roseCenterY = 75;

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                double dx = x - centerX;
                double dy = y - roseCenterY;
                double r = Math.hypot(dx, dy);

                if (r <= 7.8) {
                    // Grand Stained-Glass Rose Window mandala
                    double angle = Math.atan2(dy, dx);
                    int sector = Math.floorMod((int) Math.round((angle + Math.PI) / (Math.PI / 4.0)), 8);
                    boolean onSpoke = (r > 1.8 && r < 7.4) && (Math.abs(dx) < 0.55 || Math.abs(dy) < 0.55
                        || Math.abs(Math.abs(dx) - Math.abs(dy)) < 0.65);

                    BlockState glass;
                    if (r <= 1.6) {
                        glass = yellowGlass;
                    } else if (onSpoke && r >= 2.2 && r <= 6.8 && ((int) Math.round(r) % 2 == 0)) {
                        glass = bricks;
                    } else if (r <= 3.6) {
                        glass = (sector % 2 == 0) ? orangeGlass : yellowGlass;
                    } else if (r <= 6.0) {
                        glass = (sector % 2 == 0) ? redGlass : purpleGlass;
                    } else {
                        glass = (sector % 2 == 0) ? orangeGlass : redGlass;
                    }
                    c.set(x, y, z, glass);
                    // Radiant backlight chamber behind Rose Window
                    c.set(x, y, z + 1, (r <= 4.2) ? glowstone : shroomlight);
                    c.set(x, y, z + 2, wall);
                } else if (r <= 9.1) {
                    // Sculpted circular Gothic tracery frame
                    c.set(x, y, z, (((x + y) & 1) == 0) ? gilded : bricks);
                    c.set(x, y, z + 1, wall);
                } else {
                    // Flanking tall Gothic apse lancet windows at x=111..114 and x=142..145
                    boolean leftLancet = (x >= 111 && x <= 114 && y >= 67 && y <= 78);
                    boolean rightLancet = (x >= 142 && x <= 145 && y >= 67 && y <= 78);
                    if (leftLancet || rightLancet) {
                        int localX = leftLancet ? (x - 111) : (x - 142);
                        boolean lancetArchTip = (y == 78 && (localX == 0 || localX == 3));
                        if (lancetArchTip) {
                            c.set(x, y, z, bricks);
                        } else {
                            BlockState g = (y >= 75) ? yellowGlass : ((y + x) % 2 == 0 ? redGlass : purpleGlass);
                            c.set(x, y, z, g);
                            c.set(x, y, z + 1, shroomlight);
                            c.set(x, y, z + 2, wall);
                        }
                    } else if (y <= minY + 1 || y == maxY || x == minX + 1 || x == maxX - 1) {
                        c.set(x, y, z, bricks);
                    } else if (x == 117 || x == 139) {
                        c.set(x, y, z, (y % 4 == 0) ? gilded : chiseled);
                    } else {
                        c.set(x, y, z, wall);
                    }
                }
            }
            c.set(x, maxY + 1, z, barrier);
            c.set(x, maxY + 2, z, barrier);
        }
    }

    private static void buildCathedralAltar(
        ArenaCanvas c,
        int centerX,
        int frontZ,
        int backZ,
        int floorY,
        BlockState bricks,
        BlockState chiseled,
        BlockState gilded,
        BlockState gold,
        BlockState carpet,
        BlockState soulCampfire,
        BlockState soulLantern
    ) {
        BlockState stepNorth = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
        BlockState stepWest = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM);
        BlockState stepEast = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM);

        // Tier 1 stepped dais (y=64, x=119..137, z=235..241)
        for (int z = frontZ; z <= backZ; z++) {
            for (int x = centerX - 9; x <= centerX + 9; x++) {
                if (z == frontZ) {
                    c.set(x, floorY, z, stepNorth);
                } else if (x == centerX - 9) {
                    c.set(x, floorY, z, stepWest);
                } else if (x == centerX + 9) {
                    c.set(x, floorY, z, stepEast);
                } else {
                    c.set(x, floorY, z, bricks);
                }
            }
        }
        // Tier 2 upper sanctuary platform (y=65, x=122..134, z=237..241)
        for (int z = frontZ + 2; z <= backZ; z++) {
            for (int x = centerX - 6; x <= centerX + 6; x++) {
                if (z == frontZ + 2) {
                    c.set(x, floorY + 1, z, stepNorth);
                } else if (x == centerX - 6) {
                    c.set(x, floorY + 1, z, stepWest);
                } else if (x == centerX + 6) {
                    c.set(x, floorY + 1, z, stepEast);
                } else {
                    c.set(x, floorY + 1, z, ((x + z) % 3 == 0) ? chiseled : bricks);
                }
            }
        }
        // Carpet runner climbing up to the High Altar
        for (int x = centerX - 1; x <= centerX + 1; x++) {
            c.set(x, floorY + 1, frontZ + 1, carpet);
            c.set(x, floorY + 2, frontZ + 3, carpet);
        }
        // High Altar Table (x=125..131, y=66, z=239..240)
        for (int z = backZ - 2; z <= backZ - 1; z++) {
            for (int x = centerX - 3; x <= centerX + 3; x++) {
                BlockState altarBlock = (x == centerX) ? gold : ((x == centerX - 3 || x == centerX + 3) ? gilded : chiseled);
                c.set(x, floorY + 2, z, altarBlock);
                if (z == backZ - 2 && x >= centerX - 2 && x <= centerX + 2) {
                    c.set(x, floorY + 3, z, carpet);
                }
            }
        }
        c.set(centerX, floorY + 3, backZ - 1, soulLantern);

        // Twin Sanctuary Braziers & Towering Altar Candelabras
        c.set(centerX - 7, floorY + 1, frontZ + 2, gilded);
        c.set(centerX - 7, floorY + 2, frontZ + 2, soulCampfire);
        c.set(centerX + 7, floorY + 1, frontZ + 2, gilded);
        c.set(centerX + 7, floorY + 2, frontZ + 2, soulCampfire);

        for (int side : new int[]{-5, 5}) {
            int cx = centerX + side;
            c.set(cx, floorY + 2, backZ - 1, gilded);
            c.set(cx, floorY + 3, backZ - 1, chiseled);
            c.set(cx, floorY + 4, backZ - 1, chiseled);
            c.set(cx, floorY + 5, backZ - 1, soulLantern);
        }
    }

    // ==================== Taixu Sword Tomb (Eastern Xianxia Cloud Sanctuary) ====================

    private static void buildTaixuSwordTomb(ArenaCanvas c) {
        BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
        BlockState prismarineBricks = Blocks.PRISMARINE_BRICKS.defaultBlockState();
        BlockState smoothQuartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState quartzBricks = Blocks.QUARTZ_BRICKS.defaultBlockState();
        BlockState chiseledQuartz = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
        BlockState quartzPillarY = pillar(Blocks.QUARTZ_PILLAR, Direction.Axis.Y);
        BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState();
        BlockState soulLanternHang = hangingLantern(Blocks.SOUL_LANTERN);
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState iron = Blocks.IRON_BLOCK.defaultBlockState();
        BlockState whiteGlass = Blocks.WHITE_STAINED_GLASS.defaultBlockState();
        BlockState lightBlueGlass = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
        BlockState cyanGlass = Blocks.CYAN_STAINED_GLASS.defaultBlockState();
        BlockState barrier = Blocks.BARRIER.defaultBlockState();

        // -------- 0. Layered Floating Cloud-Sea Mist Strata (strictly within clear bounds) --------
        buildCloudSeaStrata(c, whiteGlass, lightBlueGlass, cyanGlass, seaLantern);

        // -------- Room 1: Cloud-Sea Ascending Sword Steps (x=116..140, z=16..93, rising y=63 -> y=71) --------
        BlockState underCorbelLeft = stair(Blocks.PRISMARINE_BRICK_STAIRS, Direction.EAST, Half.TOP);
        BlockState underCorbelRight = stair(Blocks.PRISMARINE_BRICK_STAIRS, Direction.WEST, Half.TOP);
        BlockState wallNS = wallRun(Blocks.PRISMARINE_WALL, true, true, false, false, false);
        BlockState wallEW = wallRun(Blocks.PRISMARINE_WALL, false, false, true, true, false);

        for (int z = 16; z <= 93; z++) {
            int y = 63 + Math.min(8, Math.max(0, (z - 22) / 8));
            for (int x = 116; x <= 140; x++) {
                boolean edge = (x == 116 || x == 140);
                boolean innerTrim = (x == 124 || x == 132);
                BlockState floor;
                if (edge) {
                    floor = (z % 4 == 0) ? seaLantern : prismarineBricks;
                } else if (x >= 125 && x <= 131) {
                    floor = (x == 128 && z % 8 == 0) ? seaLantern : smoothQuartz;
                } else if (innerTrim) {
                    floor = prismarineBricks;
                } else {
                    floor = darkPrismarine;
                }
                c.set(x, y, z, floor);

                // Sculpted jade underside so the ascending stairway reads as a monumental floating viaduct
                if (edge) {
                    c.set(x, y - 1, z, x == 116 ? underCorbelLeft : underCorbelRight);
                } else if (x == 117 || x == 139 || x == 125 || x == 131) {
                    c.set(x, y - 1, z, darkPrismarine);
                }

                // Carved stone balustrades + invisible void-fall guardrails
                if (edge) {
                    if (z % 8 == 4) {
                        c.set(x, y + 1, z, quartzPillarY);
                        c.set(x, y + 2, z, soulLantern);
                        c.set(x, y + 3, z, barrier);
                    } else {
                        c.set(x, y + 1, z, wallNS);
                        c.set(x, y + 2, z, barrier);
                        c.set(x, y + 3, z, barrier);
                    }
                }
            }
        }
        // Entrance parapet behind Checkpoint 0 (z=16, x=116..140)
        for (int x = 116; x <= 140; x++) {
            boolean isPost = (x == 116 || x == 122 || x == 134 || x == 140);
            c.set(x, 64, 16, isPost ? quartzPillarY : wallEW);
            c.set(x, 65, 16, isPost ? soulLantern : barrier);
            c.set(x, 66, 16, barrier);
        }

        // Three Upturned Eastern Torii Sword Archways framing the Ascending Steps (z=28, 56, 84)
        for (int toriiZ : new int[]{28, 56, 84}) {
            int floorY = 63 + Math.min(8, Math.max(0, (toriiZ - 22) / 8));
            buildEasternToriiArchway(c, 128, floorY, toriiZ,
                darkPrismarine, prismarineBricks, quartzPillarY, chiseledQuartz,
                gold, seaLantern, soulLanternHang);
        }

        // Step Exit Spirit Seal Gate at z=94 (gate_steps clears x=122..134, y=72..78)
        buildTaixuExitSealGate(c, 94, 71, darkPrismarine, prismarineBricks, quartzPillarY, gold, seaLantern, cyanGlass, soulLantern, barrier);

        // -------- Room 2: Zhenhun Bagua Array Terrace (x=108..148, z=95..168, floor y=71) --------
        for (int z = 95; z <= 168; z++) {
            for (int x = 108; x <= 148; x++) {
                boolean border = (x == 108 || x == 148 || z == 95 || z == 168);
                c.set(x, 71, z, border ? prismarineBricks : darkPrismarine);
                // Stepped floating foundation underside
                if (x >= 110 && x <= 146 && z >= 97 && z <= 166) {
                    if (x == 110 || x == 146 || z == 97 || z == 166 || (x == 128 && z == 134)) {
                        c.set(x, 70, z, darkPrismarine);
                    }
                }
            }
        }
        // Thickened carved underside rim along the Bagua Terrace edges
        for (int z = 96; z <= 167; z++) {
            c.set(109, 70, z, darkPrismarine);
            c.set(147, 70, z, darkPrismarine);
            c.set(108, 70, z, underCorbelLeft);
            c.set(148, 70, z, underCorbelRight);
        }

        // True Curved Yin-Yang Bagua Mosaic centered at (128, 71, 134)
        // NOTE: Keeps (128, 72..82, 134) 100% OPEN AIR so @m3-mobs-dungeons's TaixuSteleEntity stands cleanly on top!
        buildYinYangBaguaMosaic(c, 128, 71, 134, darkPrismarine, prismarineBricks, smoothQuartz, quartzBricks, chiseledQuartz, gold, seaLantern);

        // Four Corner Xianxia Stone Lantern Pavilions on the Terrace (well outside all spawns)
        for (int[] corner : new int[][]{{112, 102}, {144, 102}, {112, 162}, {144, 162}}) {
            buildTerraceCornerLanternTower(c, corner[0], 72, corner[1], darkPrismarine, prismarineBricks, quartzPillarY, gold, seaLantern, soulLantern);
        }

        // Carved Stone-Lantern Balustrades & Perimeter Containment around Room 2 (open at gate z=95 and bridge z=168 x=124..132)
        buildTerraceBalustrades(c, 108, 148, 95, 168, 72, 76, 122, 134, 124, 132,
            quartzPillarY, prismarineBricks, gold, seaLantern, soulLantern, barrier);

        // -------- Room 3: Taixu Sword Summit (x=100..156, z=176..244, circular r=27.5 at (128, 79, 214)) --------
        for (int x = 100; x <= 156; x++) {
            for (int z = 176; z <= 244; z++) {
                double dx = x - 128.0;
                double dz = z - 214.0;
                double dist = Math.hypot(dx, dz);
                boolean onCauseway = (z <= 188 && Math.abs(dx) <= 10.0);
                if (dist <= 27.5 || onCauseway) {
                    BlockState bs;
                    if (dist <= 3.6) {
                        // Central Boss Xuanxiao Sword-Array Focal Seal
                        bs = (dist <= 1.2) ? gold : (((x + z) % 2 == 0) ? seaLantern : smoothQuartz);
                    } else if (dist >= 25.6) {
                        bs = ((x + z) % 3 == 0) ? seaLantern : prismarineBricks;
                    } else if (Math.abs(dist - 9.0) < 0.85 || Math.abs(dist - 16.5) < 0.85 || Math.abs(dist - 22.5) < 0.85) {
                        bs = smoothQuartz;
                    } else if (dist < 25.6 && (Math.abs(dx) <= 0.6 || Math.abs(dz) <= 0.6 || Math.abs(Math.abs(dx) - Math.abs(dz)) <= 0.7)) {
                        bs = (Math.abs(dist - 12.8) < 1.0) ? gold : prismarineBricks;
                    } else if (onCauseway && Math.abs(dx) <= 2.5) {
                        bs = smoothQuartz;
                    } else {
                        bs = darkPrismarine;
                    }
                    c.set(x, 79, z, bs);

                    // Floating stepped lotus-stone underside foundation (y=78, y=77, glowing core at y=76)
                    if (dist <= 25.8 || (onCauseway && Math.abs(dx) <= 9.0)) {
                        if (dist >= 23.8 || dist <= 6.0 || ((x + z) % 4 == 0 && dist <= 22.0)) {
                            c.set(x, 78, z, darkPrismarine);
                        }
                    }
                    if (dist <= 18.0 && (dist >= 16.5 || dist <= 4.0)) {
                        c.set(x, 77, z, (dist <= 2.5) ? seaLantern : prismarineBricks);
                    }

                    // Perimeter rim guardrails & void-fall barriers (leaving bridge arrival z=176 x=124..132 open)
                    boolean isRim = (dist >= 26.5) || (onCauseway && (Math.abs(dx) >= 9.5 || (z == 176 && Math.abs(dx) > 4.5)));
                    if (isRim) {
                        if (((x + z) % 6 == 0) && dist >= 26.5) {
                            c.set(x, 80, z, quartzPillarY);
                            c.set(x, 81, z, soulLantern);
                            c.set(x, 82, z, barrier);
                        } else {
                            c.set(x, 80, z, barrier);
                            c.set(x, 81, z, barrier);
                            c.set(x, 82, z, barrier);
                        }
                    }
                }
            }
        }
        // Central glowing levitation crystal beneath the summit
        c.set(128, 76, 214, seaLantern);

        // Twin guardian entry lanterns welcoming players off the spirit bridge onto the Summit
        buildSummitEntryPillar(c, 119, 80, 179, darkPrismarine, prismarineBricks, quartzPillarY, gold, soulLanternHang);
        buildSummitEntryPillar(c, 137, 80, 179, darkPrismarine, prismarineBricks, quartzPillarY, gold, soulLanternHang);

        // Six Colossal Tilted Ancient Swords (14-16 blocks tall) plunged dramatically around Xuanxiao's Summit!
        double[] swordAnglesDeg = {35.0, 72.0, 108.0, 145.0, 198.0, 342.0};
        int[] swordLengths = {14, 16, 16, 14, 14, 14};
        for (int i = 0; i < swordAnglesDeg.length; i++) {
            buildColossalTiltedSword(
                c,
                128.0,
                78.0,
                214.0,
                24.5,
                Math.toRadians(swordAnglesDeg[i]),
                swordLengths[i],
                darkPrismarine,
                prismarineBricks,
                quartzPillarY,
                chiseledQuartz,
                iron,
                gold,
                seaLantern
            );
        }
    }

    /**
     * Generates sweeping multi-layered Eastern ink-painting cloud banks floating beneath and beside the sanctuary.
     * All placements stay strictly inside {@link #CLEAR_MIN_X}..{@link #CLEAR_MAX_Z} and never clip walkways.
     */
    private static void buildCloudSeaStrata(
        ArenaCanvas c,
        BlockState whiteGlass,
        BlockState lightBlueGlass,
        BlockState cyanGlass,
        BlockState seaLantern
    ) {
        // Layer A: Deep Cloud Sea (y=58..60) drifting across the void below all 3 zones
        for (int z = 14; z <= 248; z++) {
            for (int x = 92; x <= 164; x++) {
                double n1 = Math.sin(x * 0.13 + z * 0.055) + Math.cos(z * 0.095 - x * 0.07);
                double n2 = Math.sin((x + z) * 0.17) * 0.55;
                double density = n1 + n2;
                if (density > 0.72) {
                    c.set(x, 58, z, (density > 1.75 && ((x + z) % 7 == 0)) ? seaLantern : cyanGlass);
                }
                if (density > 1.05) {
                    c.set(x, 59, z, (density > 1.45) ? whiteGlass : lightBlueGlass);
                }
                if (density > 1.55) {
                    c.set(x, 60, z, whiteGlass);
                }
            }
        }

        // Layer B: Mid-altitude billowing mist ribbons (y=66..68) outside walkways and under the Summit
        for (int z = 20; z <= 246; z++) {
            for (int x = 92; x <= 164; x++) {
                // Keep clear of Room 1 steps, Room 2 terrace, and bridge corridor
                boolean insideRoom1 = (z <= 94 && x >= 113 && x <= 143);
                boolean insideRoom2 = (z >= 94 && z <= 169 && x >= 106 && x <= 150);
                boolean insideBridge = (z >= 166 && z <= 178 && x >= 121 && x <= 135);
                if (insideRoom1 || insideRoom2 || insideBridge) {
                    continue;
                }
                double wave = Math.sin(x * 0.11 - z * 0.075) + Math.cos(z * 0.12 + x * 0.06);
                if (wave > 0.95) {
                    c.set(x, 66, z, cyanGlass);
                }
                if (wave > 1.25) {
                    c.set(x, 67, z, lightBlueGlass);
                }
                if (wave > 1.58) {
                    c.set(x, 68, z, whiteGlass);
                }
            }
        }
    }

    /**
     * Builds an ornate upturned Eastern Xianxia Torii Sword Archway framing the ascending steps.
     * Clear span between inner piers is 19 blocks (x=119..137), leaving every mob spawn unobstructed.
     */
    private static void buildEasternToriiArchway(
        ArenaCanvas c,
        int centerX,
        int floorY,
        int z,
        BlockState darkPrismarine,
        BlockState prismarineBricks,
        BlockState quartzPillarY,
        BlockState chiseledQuartz,
        BlockState gold,
        BlockState seaLantern,
        BlockState hangingSoulLantern
    ) {
        int leftPier = centerX - 10;  // 118
        int rightPier = centerX + 10; // 138
        int beamY = floorY + 7;
        int roofY = floorY + 9;
        BlockState chainY = pillar(Blocks.IRON_CHAIN, Direction.Axis.Y);
        BlockState corbelLeft = stair(Blocks.DARK_PRISMARINE_STAIRS, Direction.EAST, Half.TOP);
        BlockState corbelRight = stair(Blocks.DARK_PRISMARINE_STAIRS, Direction.WEST, Half.TOP);
        BlockState hornLeft = stair(Blocks.PRISMARINE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM);
        BlockState hornRight = stair(Blocks.PRISMARINE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM);
        BlockState slabTop = slab(Blocks.DARK_PRISMARINE_SLAB, SlabType.TOP);
        BlockState slabBottom = slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.BOTTOM);
        BlockState braceLeft = stair(Blocks.SMOOTH_QUARTZ_STAIRS, Direction.WEST, Half.BOTTOM);
        BlockState braceRight = stair(Blocks.SMOOTH_QUARTZ_STAIRS, Direction.EAST, Half.BOTTOM);

        // Twin primary quartz piers + plinths
        for (int y = floorY + 1; y <= floorY + 8; y++) {
            BlockState s = (y == floorY + 1) ? chiseledQuartz : (y == beamY ? gold : quartzPillarY);
            c.set(leftPier, y, z, s);
            c.set(rightPier, y, z, s);
        }
        // Decorative base braces along z-1 / z+1 (keeps interior walkway wide)
        c.set(leftPier, floorY + 1, z - 1, braceLeft);
        c.set(leftPier, floorY + 1, z + 1, braceLeft);
        c.set(rightPier, floorY + 1, z - 1, braceRight);
        c.set(rightPier, floorY + 1, z + 1, braceRight);

        // Secondary outer buttress posts at x=116 & x=140
        for (int y = floorY + 1; y <= floorY + 6; y++) {
            c.set(leftPier - 2, y, z, prismarineBricks);
            c.set(rightPier + 2, y, z, prismarineBricks);
        }

        // Lower tie-beam (Nuki) with golden end-caps
        for (int x = leftPier - 3; x <= rightPier + 3; x++) {
            BlockState b = (x == leftPier - 3 || x == rightPier + 3) ? gold : prismarineBricks;
            c.set(x, beamY, z, b);
        }
        // Central glowing sword-tablet plaque between lower beam and upper roof
        c.set(centerX, beamY + 1, z, seaLantern);
        c.set(centerX - 1, beamY + 1, z, gold);
        c.set(centerX + 1, beamY + 1, z, gold);

        // Upper sweeping kasagi roof beam with upturned wing eaves
        for (int x = leftPier - 1; x <= rightPier + 1; x++) {
            c.set(x, roofY, z, darkPrismarine);
            c.set(x, roofY + 1, z, (x == centerX) ? gold : slabBottom);
        }
        // Upturned sweeping left wing (x=112..116)
        c.set(leftPier - 2, roofY, z, corbelLeft);
        c.set(leftPier - 3, roofY, z, corbelLeft);
        c.set(leftPier - 2, roofY + 1, z, darkPrismarine);
        c.set(leftPier - 3, roofY + 1, z, darkPrismarine);
        c.set(leftPier - 4, roofY + 1, z, slabTop);
        c.set(leftPier - 5, roofY + 1, z, slabTop);
        c.set(leftPier - 4, roofY + 2, z, slabBottom);
        c.set(leftPier - 5, roofY + 2, z, darkPrismarine);
        c.set(leftPier - 6, roofY + 2, z, hornLeft);

        // Upturned sweeping right wing (x=140..144)
        c.set(rightPier + 2, roofY, z, corbelRight);
        c.set(rightPier + 3, roofY, z, corbelRight);
        c.set(rightPier + 2, roofY + 1, z, darkPrismarine);
        c.set(rightPier + 3, roofY + 1, z, darkPrismarine);
        c.set(rightPier + 4, roofY + 1, z, slabTop);
        c.set(rightPier + 5, roofY + 1, z, slabTop);
        c.set(rightPier + 4, roofY + 2, z, slabBottom);
        c.set(rightPier + 5, roofY + 2, z, darkPrismarine);
        c.set(rightPier + 6, roofY + 2, z, hornRight);

        // Central ascending sword finial spire atop the Torii ridge
        c.set(centerX, roofY + 2, z, endRod(Direction.UP));
        c.set(centerX, roofY + 3, z, endRod(Direction.UP));

        // Twin hanging soul lanterns suspended symmetrically under the tie-beam
        for (int lx : new int[]{centerX - 6, centerX + 6}) {
            c.set(lx, beamY - 1, z, chainY);
            c.set(lx, beamY - 2, z, hangingSoulLantern);
        }
    }

    private static void buildTaixuExitSealGate(
        ArenaCanvas c,
        int z,
        int floorY,
        BlockState darkPrismarine,
        BlockState prismarineBricks,
        BlockState quartzPillarY,
        BlockState gold,
        BlockState seaLantern,
        BlockState cyanGlass,
        BlockState soulLantern,
        BlockState barrier
    ) {
        // Solid jade-and-quartz threshold floor at z=94 bridging Room 1 (z=93) and Room 2 (z=95) cleanly
        for (int x = 116; x <= 140; x++) {
            BlockState threshold = (x >= 125 && x <= 131) ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : prismarineBricks;
            c.set(x, floorY, z, threshold);
            c.set(x, floorY - 1, z, darkPrismarine);
        }
        // Seal aperture x=122..134, y=72..78 cleared cleanly by openGate("gate_steps")
        for (int x = 122; x <= 134; x++) {
            for (int y = floorY + 1; y <= floorY + 7; y++) {
                boolean rim = (x == 122 || x == 134 || y == floorY + 1 || y == floorY + 7);
                boolean glyph = (x == 128 && y >= floorY + 3 && y <= floorY + 5) || (y == floorY + 4 && x >= 126 && x <= 130);
                BlockState s = rim ? prismarineBricks : (glyph ? seaLantern : cyanGlass);
                c.set(x, y, z, s);
            }
        }
        // Flanking jade gate piers & upturned lintel arch above y=78
        for (int y = floorY + 1; y <= floorY + 9; y++) {
            BlockState p = (y == floorY + 8) ? gold : quartzPillarY;
            c.set(120, y, z, p);
            c.set(121, y, z, darkPrismarine);
            c.set(135, y, z, darkPrismarine);
            c.set(136, y, z, p);
        }
        c.set(120, floorY + 10, z, soulLantern);
        c.set(136, floorY + 10, z, soulLantern);
        for (int x = 119; x <= 137; x++) {
            c.set(x, floorY + 8, z, darkPrismarine);
            c.set(x, floorY + 9, z, (x == 128) ? gold : prismarineBricks);
        }
        c.set(118, floorY + 10, z, stair(Blocks.PRISMARINE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM));
        c.set(138, floorY + 10, z, stair(Blocks.PRISMARINE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM));
        // Wing walls preventing players from walking around the seal before Room 1 clears
        for (int x = 116; x <= 119; x++) {
            for (int y = floorY + 1; y <= floorY + 5; y++) {
                c.set(x, y, z, barrier);
            }
        }
        for (int x = 137; x <= 140; x++) {
            for (int y = floorY + 1; y <= floorY + 5; y++) {
                c.set(x, y, z, barrier);
            }
        }
    }

    /**
     * Inlays a true curved S-curve Yin-Yang Taiji and outer 8-Trigram Bagua ring flush into floor {@code y=71}.
     * Keeps the entire airspace {@code y >= 72} at {@code (128, 134)} completely open for {@code TaixuSteleEntity}.
     */
    private static void buildYinYangBaguaMosaic(
        ArenaCanvas c,
        int cx,
        int y,
        int cz,
        BlockState darkPrismarine,
        BlockState prismarineBricks,
        BlockState smoothQuartz,
        BlockState quartzBricks,
        BlockState chiseledQuartz,
        BlockState gold,
        BlockState seaLantern
    ) {
        double taijiRadius = 13.6;
        double halfR = taijiRadius * 0.5;

        for (int dx = -19; dx <= 19; dx++) {
            for (int dz = -19; dz <= 19; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > 19.2) {
                    continue;
                }
                BlockState bs;
                if (dist >= 15.6 && dist <= 18.8) {
                    // Outer Bagua Octagonal Trigram Ring (8 glowing gold/sea-lantern trigram sectors)
                    double angle = Math.atan2(dz, dx);
                    double sectorAngle = Math.floorMod((int) Math.round(Math.toDegrees(angle + Math.PI) * 10), 450) / 10.0;
                    boolean inTrigram = (sectorAngle >= 8.0 && sectorAngle <= 37.0);
                    int band = (int) Math.round(dist - 16.0);
                    if (inTrigram && (band == 0 || band == 2)) {
                        bs = (Math.abs(sectorAngle - 22.5) < 2.2) ? seaLantern : gold;
                    } else if (dist >= 18.2 || dist <= 16.1) {
                        bs = prismarineBricks;
                    } else {
                        bs = darkPrismarine;
                    }
                } else if (dist >= taijiRadius && dist <= 14.7) {
                    // Golden Taiji containment ring
                    bs = (((dx + dz) & 1) == 0) ? gold : seaLantern;
                } else if (dist < taijiRadius) {
                    // True curved Yin-Yang S-curve partition
                    double distNorthLobe = Math.hypot(dx, dz + halfR);
                    double distSouthLobe = Math.hypot(dx, dz - halfR);
                    if (distNorthLobe <= 2.15) {
                        // Dark Yin eye inside bright Yang lobe
                        bs = (distNorthLobe <= 0.85) ? seaLantern : darkPrismarine;
                    } else if (distSouthLobe <= 2.15) {
                        // Bright Yang eye inside dark Yin lobe
                        bs = (distSouthLobe <= 0.85) ? seaLantern : smoothQuartz;
                    } else {
                        boolean isYang = (distNorthLobe <= halfR) || (dx > 0 && distSouthLobe > halfR);
                        if (isYang) {
                            bs = (((dx + dz) & 3) == 0) ? quartzBricks : smoothQuartz;
                        } else {
                            bs = (((dx + dz) & 3) == 0) ? prismarineBricks : darkPrismarine;
                        }
                    }
                } else {
                    bs = prismarineBricks;
                }
                c.set(cx + dx, y, cz + dz, bs);
            }
        }

        // Flush golden trial-stele focal socket at (cx, y, cz) — airspace y>=72 remains 100% open for TaixuSteleEntity
        c.set(cx, y, cz, seaLantern);
        c.set(cx - 1, y, cz, gold);
        c.set(cx + 1, y, cz, gold);
        c.set(cx, y, cz - 1, gold);
        c.set(cx, y, cz + 1, gold);
        c.set(cx - 1, y, cz - 1, chiseledQuartz);
        c.set(cx + 1, y, cz - 1, chiseledQuartz);
        c.set(cx - 1, y, cz + 1, chiseledQuartz);
        c.set(cx + 1, y, cz + 1, chiseledQuartz);
    }

    private static void buildTerraceCornerLanternTower(
        ArenaCanvas c,
        int x,
        int baseY,
        int z,
        BlockState darkPrismarine,
        BlockState prismarineBricks,
        BlockState quartzPillarY,
        BlockState gold,
        BlockState seaLantern,
        BlockState soulLantern
    ) {
        c.set(x, baseY, z, prismarineBricks);
        c.set(x, baseY + 1, z, quartzPillarY);
        c.set(x, baseY + 2, z, quartzPillarY);
        c.set(x, baseY + 3, z, gold);
        c.set(x, baseY + 4, z, seaLantern);
        c.set(x, baseY + 5, z, darkPrismarine);
        c.set(x, baseY + 6, z, endRod(Direction.UP));
        // Miniature upturned jade eaves around lantern head
        c.set(x - 1, baseY + 5, z, stair(Blocks.DARK_PRISMARINE_STAIRS, Direction.EAST, Half.BOTTOM));
        c.set(x + 1, baseY + 5, z, stair(Blocks.DARK_PRISMARINE_STAIRS, Direction.WEST, Half.BOTTOM));
        c.set(x, baseY + 5, z - 1, stair(Blocks.DARK_PRISMARINE_STAIRS, Direction.SOUTH, Half.BOTTOM));
        c.set(x, baseY + 5, z + 1, stair(Blocks.DARK_PRISMARINE_STAIRS, Direction.NORTH, Half.BOTTOM));
        // Corner plinth accents
        c.set(x - 1, baseY, z, slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.BOTTOM));
        c.set(x + 1, baseY, z, slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.BOTTOM));
        c.set(x, baseY, z - 1, slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.BOTTOM));
        c.set(x, baseY, z + 1, slab(Blocks.PRISMARINE_BRICK_SLAB, SlabType.BOTTOM));
        c.set(x, baseY + 1, z - 1, soulLantern);
    }

    private static void buildTerraceBalustrades(
        ArenaCanvas c,
        int minX,
        int maxX,
        int minZ,
        int maxZ,
        int minY,
        int maxY,
        int southOpenMinX,
        int southOpenMaxX,
        int northOpenMinX,
        int northOpenMaxX,
        BlockState quartzPillarY,
        BlockState prismarineBricks,
        BlockState gold,
        BlockState seaLantern,
        BlockState soulLantern,
        BlockState barrier
    ) {
        BlockState wallNS = wallRun(Blocks.PRISMARINE_WALL, true, true, false, false, false);
        BlockState wallEW = wallRun(Blocks.PRISMARINE_WALL, false, false, true, true, false);

        for (int z = minZ; z <= maxZ; z++) {
            boolean post = (z == minZ || z == maxZ || (z - minZ) % 8 == 0);
            for (int bx : new int[]{minX, maxX}) {
                if (post) {
                    c.set(bx, minY, z, quartzPillarY);
                    c.set(bx, minY + 1, z, (z == minZ || z == maxZ) ? gold : soulLantern);
                } else {
                    c.set(bx, minY, z, wallNS);
                }
                for (int y = minY + (post ? 2 : 1); y <= maxY; y++) {
                    c.set(bx, y, z, barrier);
                }
            }
        }
        for (int x = minX + 1; x <= maxX - 1; x++) {
            boolean post = ((x - minX) % 6 == 0);
            if (x < southOpenMinX || x > southOpenMaxX) {
                c.set(x, minY, minZ, post ? quartzPillarY : wallEW);
                if (post) {
                    c.set(x, minY + 1, minZ, soulLantern);
                }
                for (int y = minY + (post ? 2 : 1); y <= maxY; y++) {
                    c.set(x, y, minZ, barrier);
                }
            }
            if (x < northOpenMinX || x > northOpenMaxX) {
                c.set(x, minY, maxZ, post ? quartzPillarY : wallEW);
                if (post) {
                    c.set(x, minY + 1, maxZ, soulLantern);
                }
                for (int y = minY + (post ? 2 : 1); y <= maxY; y++) {
                    c.set(x, y, maxZ, barrier);
                }
            }
        }
        // Twin glowing bridgehead beacons flanking bridge_taixu_summit (x=123 & x=133, z=168)
        for (int bx : new int[]{northOpenMinX - 1, northOpenMaxX + 1}) {
            c.set(bx, minY, maxZ, prismarineBricks);
            c.set(bx, minY + 1, maxZ, quartzPillarY);
            c.set(bx, minY + 2, maxZ, gold);
            c.set(bx, minY + 3, maxZ, seaLantern);
        }
    }

    private static void buildSummitEntryPillar(
        ArenaCanvas c,
        int x,
        int baseY,
        int z,
        BlockState darkPrismarine,
        BlockState prismarineBricks,
        BlockState quartzPillarY,
        BlockState gold,
        BlockState hangingSoulLantern
    ) {
        c.set(x, baseY, z, prismarineBricks);
        for (int y = baseY + 1; y <= baseY + 5; y++) {
            c.set(x, y, z, (y == baseY + 5) ? gold : quartzPillarY);
        }
        c.set(x, baseY + 6, z, darkPrismarine);
        c.set(x, baseY + 7, z, endRod(Direction.UP));
        // Inward lantern arm greeting players arriving from the spirit bridge
        int dir = (x < 128) ? 1 : -1;
        c.set(x + dir, baseY + 6, z, darkPrismarine);
        c.set(x + dir, baseY + 5, z, pillar(Blocks.IRON_CHAIN, Direction.Axis.Y));
        c.set(x + dir, baseY + 4, z, hangingSoulLantern);
    }

    /**
     * Forges a colossal 14–16 block tilted ancient Xianxia sword plunged blade-first into the summit perimeter,
     * leaning dramatically outward with quartz/iron/prismarine blade bevels, glowing sea-lantern fuller runes,
     * a sweeping 7-block golden crossguard, and a spirit-lit pommel finial.
     */
    private static void buildColossalTiltedSword(
        ArenaCanvas c,
        double centerX,
        double baseY,
        double centerZ,
        double baseRadius,
        double angleRad,
        int totalLength,
        BlockState darkPrismarine,
        BlockState prismarineBricks,
        BlockState quartzPillarY,
        BlockState chiseledQuartz,
        BlockState iron,
        BlockState gold,
        BlockState seaLantern
    ) {
        double rx = Math.cos(angleRad);
        double rz = Math.sin(angleRad);
        // Horizontal tangent vector perpendicular to radial direction (for blade width & crossguard)
        double tx = -rz;
        double tz = rx;

        double startX = centerX + rx * baseRadius;
        double startZ = centerZ + rz * baseRadius;

        // Outward-leaning unit axis (~21 degrees tilt away from arena center)
        double radialTilt = 0.35;
        double verticalRise = 0.936;

        // 1. Fractured impact collar stones where the colossal blade plunges into the summit rock
        int baseIx = (int) Math.round(startX);
        int baseIz = (int) Math.round(startZ);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                c.set(baseIx + dx, (int) baseY + 1, baseIz + dz, (dx == 0 && dz == 0) ? prismarineBricks : darkPrismarine);
            }
        }

        int guardStep = totalLength - 5; // e.g., 9 for 14-block, 11 for 16-block

        // 2. Oversample along blade axis (0.4 step) so slanted voxel geometry stays crisp & hole-free
        for (double s = 0.0; s <= totalLength; s += 0.4) {
            double px = startX + rx * (s * radialTilt);
            double py = baseY + s * verticalRise;
            double pz = startZ + rz * (s * radialTilt);

            if (s < guardStep) {
                // Colossal 3-block-wide ancient rune blade
                int halfWidth = (s < 1.2) ? 0 : 1;
                for (int w = -halfWidth; w <= halfWidth; w++) {
                    int bx = (int) Math.round(px + tx * w);
                    int by = (int) Math.round(py);
                    int bz = (int) Math.round(pz + tz * w);
                    BlockState bs;
                    if (w == 0) {
                        // Glowing sea-lantern fuller runes inlaid down the quartz/iron center spine
                        int seg = (int) Math.floor(s);
                        bs = (seg % 2 == 1) ? seaLantern : quartzPillarY;
                    } else {
                        bs = (((int) Math.floor(s) % 3) == 0) ? prismarineBricks : iron;
                    }
                    c.set(bx, by, bz, bs);
                }
            } else if (s <= guardStep + 1.2) {
                // Wide 7-block sweeping golden Xianxia crossguard with upturned wing tips
                for (int w = -3; w <= 3; w++) {
                    double wingLift = (Math.abs(w) >= 2) ? 0.55 * (Math.abs(w) - 1) : 0.0;
                    int bx = (int) Math.round(px + tx * w);
                    int by = (int) Math.round(py + wingLift);
                    int bz = (int) Math.round(pz + tz * w);
                    BlockState bs;
                    if (w == 0) {
                        bs = seaLantern;
                    } else if (Math.abs(w) == 1) {
                        bs = chiseledQuartz;
                    } else {
                        bs = gold;
                    }
                    c.set(bx, by, bz, bs);
                }
            } else if (s < totalLength - 0.8) {
                // Bound ancient hilt grip
                int bx = (int) Math.round(px);
                int by = (int) Math.round(py);
                int bz = (int) Math.round(pz);
                int seg = (int) Math.floor(s - guardStep);
                c.set(bx, by, bz, (seg % 2 == 0) ? darkPrismarine : gold);
            } else {
                // Radiant spirit pommel & finial
                int bx = (int) Math.round(px);
                int by = (int) Math.round(py);
                int bz = (int) Math.round(pz);
                c.set(bx, by, bz, gold);
                c.set(bx, by + 1, bz, seaLantern);
            }
        }
    }

    // ==================== MC 26.1.2 BlockState Helpers ====================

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

    private static BlockState ironBarGateX() {
        return Blocks.IRON_BARS.defaultBlockState()
            .setValue(CrossCollisionBlock.EAST, true)
            .setValue(CrossCollisionBlock.WEST, true);
    }

    private static BlockState ironBarCross() {
        return Blocks.IRON_BARS.defaultBlockState()
            .setValue(CrossCollisionBlock.NORTH, true)
            .setValue(CrossCollisionBlock.SOUTH, true)
            .setValue(CrossCollisionBlock.EAST, true)
            .setValue(CrossCollisionBlock.WEST, true);
    }

    private static BlockState wallRun(
        Block block,
        boolean north,
        boolean south,
        boolean east,
        boolean west,
        boolean up
    ) {
        return block.defaultBlockState()
            .setValue(WallBlock.UP, up)
            .setValue(WallBlock.NORTH, north ? WallSide.LOW : WallSide.NONE)
            .setValue(WallBlock.SOUTH, south ? WallSide.LOW : WallSide.NONE)
            .setValue(WallBlock.EAST, east ? WallSide.LOW : WallSide.NONE)
            .setValue(WallBlock.WEST, west ? WallSide.LOW : WallSide.NONE);
    }

    private static BlockState endRod(Direction facing) {
        return Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, facing);
    }
}
