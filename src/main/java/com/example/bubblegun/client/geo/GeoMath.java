package com.example.bubblegun.client.geo;

/**
 * Rotations the way the game's model parts apply them: about Z, then Y, then X ({@code R = Rz * Ry * Rx}), angles
 * in radians. Used when baking turned cubes and by the tests; drawing uses the game's matrices instead.
 */
public final class GeoMath {

    private GeoMath() {
    }

    /** {@code vector} turned by the three angles (a new array). */
    public static float[] rotate(float[] vector, float x, float y, float z) {
        double vx = vector[0];
        double vy = vector[1];
        double vz = vector[2];
        // Rx first, then Ry, then Rz, so the result is Rz * Ry * Rx * v.
        double cos = Math.cos(x);
        double sin = Math.sin(x);
        double ty = vy * cos - vz * sin;
        double tz = vy * sin + vz * cos;
        vy = ty;
        vz = tz;
        cos = Math.cos(y);
        sin = Math.sin(y);
        double tx = vx * cos + vz * sin;
        tz = -vx * sin + vz * cos;
        vx = tx;
        vz = tz;
        cos = Math.cos(z);
        sin = Math.sin(z);
        tx = vx * cos - vy * sin;
        ty = vx * sin + vy * cos;
        return new float[] {(float) tx, (float) ty, (float) vz};
    }

    /** {@code point} turned about {@code center} by the three angles (a new array). */
    public static float[] rotateAbout(float[] point, float[] center, float x, float y, float z) {
        float[] turned = rotate(new float[] {point[0] - center[0], point[1] - center[1], point[2] - center[2]}, x, y,
                z);
        return new float[] {turned[0] + center[0], turned[1] + center[1], turned[2] + center[2]};
    }
}
