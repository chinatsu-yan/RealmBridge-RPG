package com.realmbridge.rpg.common.math;

/**
 * Shared 2D XZ geometric hit-testing helpers for the 5 standard ARPG hitbox & telegraph shapes:
 * CIRCLE, CONE, LINE (oriented rectangle), RING, TRACKING_CIRCLE.
 * Coordinates follow Minecraft yaw convention: yaw=0 faces +Z, yaw=90 faces -X, yaw=-90 faces +X.
 */
public final class TelegraphGeometry {
    private TelegraphGeometry() {}

    /**
     * Converts Minecraft Y-rotation (degrees) to normalized XZ forward vector.
     */
    public static double[] forwardXZ(float yawDegrees) {
        double rad = Math.toRadians(yawDegrees);
        return new double[]{-Math.sin(rad), Math.cos(rad)};
    }

    public static boolean isInCircle(double originX, double originZ, double targetX, double targetZ, double radius) {
        if (radius <= 0.0) {
            return false;
        }
        double dx = targetX - originX;
        double dz = targetZ - originZ;
        return (dx * dx + dz * dz) <= (radius * radius);
    }

    public static boolean isInRing(
        double originX,
        double originZ,
        double targetX,
        double targetZ,
        double innerRadius,
        double outerRadius
    ) {
        if (outerRadius <= 0.0 || outerRadius <= innerRadius) {
            return false;
        }
        double dx = targetX - originX;
        double dz = targetZ - originZ;
        double distSq = dx * dx + dz * dz;
        double inner = Math.max(0.0, innerRadius);
        return distSq >= (inner * inner) && distSq <= (outerRadius * outerRadius);
    }

    public static boolean isInCone(
        double originX,
        double originZ,
        float yawDegrees,
        double targetX,
        double targetZ,
        double radius,
        double angleDegrees
    ) {
        if (radius <= 0.0 || angleDegrees <= 0.0) {
            return false;
        }
        double dx = targetX - originX;
        double dz = targetZ - originZ;
        double distSq = dx * dx + dz * dz;
        if (distSq > radius * radius) {
            return false;
        }
        if (distSq < 1.0e-8 || angleDegrees >= 360.0) {
            return true;
        }
        double dist = Math.sqrt(distSq);
        double[] fwd = forwardXZ(yawDegrees);
        double dot = (dx * fwd[0] + dz * fwd[1]) / dist;
        double halfCos = Math.cos(Math.toRadians(angleDegrees * 0.5));
        return dot >= halfCos - 1.0e-6;
    }

    /**
     * Checks if target point lies inside an oriented rectangle extending forward from origin
     * by {@code length} blocks and spanning {@code width} blocks laterally (half-width on each side).
     */
    public static boolean isInLine(
        double originX,
        double originZ,
        float yawDegrees,
        double targetX,
        double targetZ,
        double length,
        double width
    ) {
        if (length <= 0.0 || width <= 0.0) {
            return false;
        }
        double dx = targetX - originX;
        double dz = targetZ - originZ;
        double[] fwd = forwardXZ(yawDegrees);
        // Right vector perpendicular to forward in XZ plane
        double rightX = -fwd[1];
        double rightZ = fwd[0];

        double forwardProj = dx * fwd[0] + dz * fwd[1];
        double lateralProj = Math.abs(dx * rightX + dz * rightZ);
        return forwardProj >= 0.0 && forwardProj <= length && lateralProj <= (width * 0.5);
    }
}
