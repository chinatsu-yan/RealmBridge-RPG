package com.realmbridge.rpg.server.combat;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Evaluates whether a player qualifies for Solo Stance (docs/01 §1.4):
 * active whenever no other living allied player is within {@code detectRadiusBlocks} (default 48 blocks)
 * in the same level / dungeon instance.
 */
public final class SoloStanceDetector {
    public static final double DEFAULT_RADIUS_BLOCKS = 48.0;

    private SoloStanceDetector() {}

    public static boolean isSolo(ServerPlayer player, double detectRadiusBlocks) {
        if (player == null || !player.isAlive()) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return true;
        }
        double radius = detectRadiusBlocks > 0.0 ? detectRadiusBlocks : DEFAULT_RADIUS_BLOCKS;
        double radiusSq = radius * radius;
        List<ServerPlayer> players = level.players();
        for (ServerPlayer other : players) {
            if (other == player || !other.isAlive() || other.isSpectator()) {
                continue;
            }
            if (other.distanceToSqr(player) <= radiusSq) {
                return false;
            }
        }
        return true;
    }
}
