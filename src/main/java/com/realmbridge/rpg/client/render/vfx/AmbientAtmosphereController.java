package com.realmbridge.rpg.client.render.vfx;

import com.realmbridge.rpg.common.network.m3.ClientM3State;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Lightweight, Esc-pause-safe client ambient atmosphere particle controller for all
 * Starwave Overworld regions and both instanced V1 dungeons ({@code realmbridge:dungeon_pool}).
 *
 * <p>Strictly gated on {@code ClientLevel.getGameTime() % 3 == 0} (max 2-4 subtle particles per burst),
 * respects vanilla {@link ParticleStatus}, uses zero wall-clock timers, and stays 100% client-only.
 */
public final class AmbientAtmosphereController {
    private static final String DIM_DUNGEON_POOL = "realmbridge:dungeon_pool";
    private static final String DIM_OVERWORLD = "minecraft:overworld";

    private static final double MIN_RADIUS = 4.0;
    private static final double MAX_RADIUS = 14.0;
    private static final double FORGE_X = -18.0;
    private static final double FORGE_Z = -22.0;

    private AmbientAtmosphereController() {}

    public static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (mc.isPaused() || level == null || player == null) {
            return;
        }

        ParticleStatus particleSetting = mc.options.particles().get();
        if (particleSetting == ParticleStatus.MINIMAL) {
            return;
        }

        long gameTime = level.getGameTime();
        long cadence = (particleSetting == ParticleStatus.DECREASED) ? 6L : 3L;
        if (gameTime % cadence != 0L) {
            return;
        }

        String dimId = level.dimension().identifier().toString();
        RandomSource rng = level.getRandom();

        if (DIM_DUNGEON_POOL.equals(dimId)) {
            if (isTaixuSwordTomb(level, player)) {
                emitTaixuSwordTomb(level, player, rng);
            } else {
                emitAshenSanctum(level, player, rng);
            }
        } else if (DIM_OVERWORLD.equals(dimId)) {
            emitOverworldRegion(level, player, rng);
        }
    }

    private static void emitAshenSanctum(ClientLevel level, LocalPlayer player, RandomSource rng) {
        // Drifting volcanic ash (2 particles)
        for (int i = 0; i < 2; i++) {
            ParticleOptions ash = rng.nextFloat() < 0.72F ? ParticleTypes.ASH : ParticleTypes.WHITE_ASH;
            spawnRingParticle(
                level, player, rng, ash,
                MIN_RADIUS, MAX_RADIUS, 0.5, 6.0,
                (rng.nextDouble() - 0.5) * 0.015, -0.018, (rng.nextDouble() - 0.5) * 0.015
            );
        }
        // Rising ember / soul-fire motes (1-2 particles)
        int emberCount = rng.nextBoolean() ? 2 : 1;
        for (int i = 0; i < emberCount; i++) {
            ParticleOptions ember = rng.nextFloat() < 0.65F ? ParticleTypes.FLAME : ParticleTypes.SOUL_FIRE_FLAME;
            spawnRingParticle(
                level, player, rng, ember,
                MIN_RADIUS, MAX_RADIUS - 2.0, -0.8, 3.0,
                (rng.nextDouble() - 0.5) * 0.012, 0.025 + rng.nextDouble() * 0.020, (rng.nextDouble() - 0.5) * 0.012
            );
        }
    }

    private static void emitTaixuSwordTomb(ClientLevel level, LocalPlayer player, RandomSource rng) {
        // Serene drifting cloud-sea mist near cliff altitude (1-2 particles)
        int mistCount = rng.nextFloat() < 0.65F ? 2 : 1;
        for (int i = 0; i < mistCount; i++) {
            spawnRingParticle(
                level, player, rng, ParticleTypes.CLOUD,
                7.0, MAX_RADIUS, -1.0, 1.5,
                0.018 + rng.nextDouble() * 0.012, 0.002, (rng.nextDouble() - 0.5) * 0.010
            );
        }
        // Rising cyan jade spirit / sword-qi motes (2 particles)
        spawnRingParticle(
            level, player, rng, ParticleTypes.GLOW,
            MIN_RADIUS, MAX_RADIUS - 1.5, -0.5, 5.0,
            (rng.nextDouble() - 0.5) * 0.012, 0.020 + rng.nextDouble() * 0.018, (rng.nextDouble() - 0.5) * 0.012
        );
        spawnRingParticle(
            level, player, rng, ParticleTypes.END_ROD,
            MIN_RADIUS, MAX_RADIUS - 2.0, 0.0, 5.5,
            (rng.nextDouble() - 0.5) * 0.010, 0.016 + rng.nextDouble() * 0.016, (rng.nextDouble() - 0.5) * 0.010
        );
    }

    private static void emitOverworldRegion(ClientLevel level, LocalPlayer player, RandomSource rng) {
        double px = player.getX();
        double pz = player.getZ();
        double hubDist = Math.hypot(px, pz);

        // 1. Starwave Nexus Hub (r <= 52)
        if (hubDist <= 52.0) {
            if (hubDist <= 14.0) {
                // Central Astrolabe Fountain: gentle starlight motes
                spawnRingParticle(
                    level, player, rng, ParticleTypes.END_ROD,
                    MIN_RADIUS, 11.0, 0.2, 5.5,
                    (rng.nextDouble() - 0.5) * 0.010, 0.014 + rng.nextDouble() * 0.014, (rng.nextDouble() - 0.5) * 0.010
                );
                spawnRingParticle(
                    level, player, rng, ParticleTypes.ENCHANT,
                    MIN_RADIUS, 10.0, 0.5, 4.5,
                    (rng.nextDouble() - 0.5) * 0.020, 0.025, (rng.nextDouble() - 0.5) * 0.020
                );
                if (rng.nextBoolean()) {
                    spawnRingParticle(
                        level, player, rng, ParticleTypes.END_ROD,
                        MIN_RADIUS, 12.0, 1.0, 6.0,
                        0.0, 0.010, 0.0
                    );
                }
            } else if (px < -8.0) {
                // Western Half: warm forge embers near [-18, -22] + golden starlight glint
                double forgeDist = Math.hypot(px - FORGE_X, pz - FORGE_Z);
                if (forgeDist <= 18.0) {
                    for (int i = 0; i < 2; i++) {
                        double ex = FORGE_X + (rng.nextDouble() - 0.5) * 10.0;
                        double ey = player.getY() + rng.nextDouble() * 4.5;
                        double ez = FORGE_Z + (rng.nextDouble() - 0.5) * 10.0;
                        level.addParticle(
                            ParticleTypes.FLAME, ex, ey, ez,
                            (rng.nextDouble() - 0.5) * 0.012, 0.022 + rng.nextDouble() * 0.018, (rng.nextDouble() - 0.5) * 0.012
                        );
                    }
                } else {
                    spawnRingParticle(
                        level, player, rng, ParticleTypes.FLAME,
                        MIN_RADIUS, MAX_RADIUS - 2.0, 0.0, 4.5,
                        (rng.nextDouble() - 0.5) * 0.010, 0.018, (rng.nextDouble() - 0.5) * 0.010
                    );
                }
                spawnRingParticle(
                    level, player, rng, ParticleTypes.END_ROD,
                    MIN_RADIUS, MAX_RADIUS, 0.5, 5.5,
                    (rng.nextDouble() - 0.5) * 0.010, 0.012, (rng.nextDouble() - 0.5) * 0.010
                );
            } else if (px > 8.0) {
                // Eastern Half: drifting cherry blossom petals + soft jade spirit motes
                for (int i = 0; i < 2; i++) {
                    spawnRingParticle(
                        level, player, rng, ParticleTypes.CHERRY_LEAVES,
                        MIN_RADIUS, MAX_RADIUS, 2.0, 6.0,
                        -0.012 + (rng.nextDouble() - 0.5) * 0.014, -0.015, (rng.nextDouble() - 0.5) * 0.014
                    );
                }
                spawnRingParticle(
                    level, player, rng, ParticleTypes.GLOW,
                    MIN_RADIUS, MAX_RADIUS - 2.0, 0.0, 4.5,
                    (rng.nextDouble() - 0.5) * 0.012, 0.016, (rng.nextDouble() - 0.5) * 0.012
                );
            } else if (pz <= -26.0) {
                // Twin Dungeon Portals corridor: portal shimmer + starlight
                spawnRingParticle(
                    level, player, rng, ParticleTypes.PORTAL,
                    MIN_RADIUS, 12.0, 0.0, 5.0,
                    (rng.nextDouble() - 0.5) * 0.04, 0.02, (rng.nextDouble() - 0.5) * 0.04
                );
                spawnRingParticle(
                    level, player, rng, ParticleTypes.END_ROD,
                    MIN_RADIUS, 12.0, 0.5, 5.5,
                    0.0, 0.014, 0.0
                );
            } else {
                // South Hub / Bounty Pavilion: subtle starlight motes
                spawnRingParticle(
                    level, player, rng, ParticleTypes.END_ROD,
                    MIN_RADIUS, MAX_RADIUS - 2.0, 0.5, 5.0,
                    0.0, 0.012, 0.0
                );
                spawnRingParticle(
                    level, player, rng, ParticleTypes.ENCHANT,
                    MIN_RADIUS, MAX_RADIUS - 2.0, 0.5, 4.5,
                    0.0, 0.020, 0.0
                );
            }
            return;
        }

        // 2. Rift Wasteland (z < -80 and |x| <= 180 — checked before East/West wilds to cover Rift corridor & Mingyan Altar)
        if (pz < -80.0 && Math.abs(px) <= 180.0) {
            for (int i = 0; i < 2; i++) {
                spawnRingParticle(
                    level, player, rng, ParticleTypes.PORTAL,
                    MIN_RADIUS, MAX_RADIUS, -0.5, 5.5,
                    (rng.nextDouble() - 0.5) * 0.05, 0.03 + rng.nextDouble() * 0.03, (rng.nextDouble() - 0.5) * 0.05
                );
            }
            spawnRingParticle(
                level, player, rng, ParticleTypes.SOUL_FIRE_FLAME,
                MIN_RADIUS, MAX_RADIUS - 2.0, -0.8, 3.5,
                (rng.nextDouble() - 0.5) * 0.015, 0.028 + rng.nextDouble() * 0.020, (rng.nextDouble() - 0.5) * 0.015
            );
            return;
        }

        // 3. Twilight Wilds (x < -55)
        if (px < -55.0) {
            for (int i = 0; i < 2; i++) {
                spawnRingParticle(
                    level, player, rng, ParticleTypes.GLOW,
                    MIN_RADIUS, MAX_RADIUS, -0.5, 4.5,
                    (rng.nextDouble() - 0.5) * 0.016, 0.008 + rng.nextDouble() * 0.010, (rng.nextDouble() - 0.5) * 0.016
                );
            }
            spawnRingParticle(
                level, player, rng, ParticleTypes.ASH,
                MIN_RADIUS, MAX_RADIUS, 0.5, 5.5,
                (rng.nextDouble() - 0.5) * 0.014, -0.014, (rng.nextDouble() - 0.5) * 0.014
            );
            return;
        }

        // 4. Qinglan Bamboo (x > 55)
        if (px > 55.0) {
            spawnRingParticle(
                level, player, rng, ParticleTypes.WHITE_ASH,
                MIN_RADIUS, MAX_RADIUS, 0.5, 6.0,
                (rng.nextDouble() - 0.5) * 0.018, -0.008, (rng.nextDouble() - 0.5) * 0.018
            );
            for (int i = 0; i < 2; i++) {
                spawnRingParticle(
                    level, player, rng, ParticleTypes.GLOW,
                    MIN_RADIUS, MAX_RADIUS - 1.5, -0.5, 5.0,
                    (rng.nextDouble() - 0.5) * 0.014, 0.012 + rng.nextDouble() * 0.012, (rng.nextDouble() - 0.5) * 0.014
                );
            }
        }
    }

    private static boolean isTaixuSwordTomb(ClientLevel level, LocalPlayer player) {
        String activeDungeon = ClientM3State.getPartySync().activeDungeonId();
        if (activeDungeon != null && !activeDungeon.isBlank()) {
            String lower = activeDungeon.toLowerCase(Locale.ROOT);
            if (lower.contains("taixu")) {
                return true;
            }
            if (lower.contains("ashen")) {
                return false;
            }
        }

        // Fallback block & altitude heuristic when teleported directly into dungeon_pool
        BlockPos base = player.blockPosition();
        int taixuMatches = 0;
        int[][] offsets = {{0, 0}, {3, 0}, {-3, 0}, {0, 3}, {0, -3}};
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int[] off : offsets) {
            for (int dy = -1; dy >= -2; dy--) {
                cursor.set(base.getX() + off[0], base.getY() + dy, base.getZ() + off[1]);
                Block b = level.getBlockState(cursor).getBlock();
                if (isTaixuPaletteBlock(b)) {
                    taixuMatches++;
                    break;
                }
            }
        }
        return taixuMatches >= 2 || player.getY() >= 70.0;
    }

    private static boolean isTaixuPaletteBlock(Block block) {
        return block == Blocks.PRISMARINE
            || block == Blocks.PRISMARINE_BRICKS
            || block == Blocks.DARK_PRISMARINE
            || block == Blocks.QUARTZ_BLOCK
            || block == Blocks.SMOOTH_QUARTZ
            || block == Blocks.QUARTZ_BRICKS
            || block == Blocks.SEA_LANTERN;
    }

    private static void spawnRingParticle(
        ClientLevel level,
        LocalPlayer player,
        RandomSource rng,
        ParticleOptions particle,
        double minRadius,
        double maxRadius,
        double minDy,
        double maxDy,
        double vx,
        double vy,
        double vz
    ) {
        double angle = rng.nextDouble() * Math.PI * 2.0;
        double radius = minRadius + rng.nextDouble() * Math.max(0.5, maxRadius - minRadius);
        double x = player.getX() + Math.cos(angle) * radius;
        double y = player.getY() + minDy + rng.nextDouble() * Math.max(0.2, maxDy - minDy);
        double z = player.getZ() + Math.sin(angle) * radius;
        level.addParticle(particle, x, y, z, vx, vy, vz);
    }
}
