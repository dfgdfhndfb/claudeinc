package com.example.bubblegun.client.fx;

/**
 * Smooth random wobble for turbulence, shake and shimmer: value noise on a 3D grid, plus time as a fourth
 * coordinate folded into the third. Deterministic, allocation free, thread safe.
 */
public final class FxNoise {

    private FxNoise() {
    }

    /**
     * Smooth noise in [-1, 1]: nearby points give nearby values, points a few units apart look unrelated.
     *
     * @param x    first coordinate
     * @param y    second coordinate
     * @param z    third coordinate
     * @param seed which of the unrelated noise fields to read (one per axis, say)
     */
    public static float sample(float x, float y, float z, int seed) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
            return 0.0f;
        }
        int cellX = floor(x);
        int cellY = floor(y);
        int cellZ = floor(z);
        float fx = fade(x - cellX);
        float fy = fade(y - cellY);
        float fz = fade(z - cellZ);
        float x00 = lerp(fx, lattice(cellX, cellY, cellZ, seed), lattice(cellX + 1, cellY, cellZ, seed));
        float x10 = lerp(fx, lattice(cellX, cellY + 1, cellZ, seed), lattice(cellX + 1, cellY + 1, cellZ, seed));
        float x01 = lerp(fx, lattice(cellX, cellY, cellZ + 1, seed), lattice(cellX + 1, cellY, cellZ + 1, seed));
        float x11 = lerp(fx, lattice(cellX, cellY + 1, cellZ + 1, seed),
                lattice(cellX + 1, cellY + 1, cellZ + 1, seed));
        return lerp(fz, lerp(fy, x00, x10), lerp(fy, x01, x11));
    }

    /** Noise along one line (time, say), in [-1, 1]. */
    public static float sample(float t, int seed) {
        return sample(t, 0.0f, 0.0f, seed);
    }

    private static int floor(float value) {
        int truncated = (int) value;
        return value < truncated ? truncated - 1 : truncated;
    }

    private static float fade(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    private static float lerp(float t, float from, float to) {
        return from + (to - from) * t;
    }

    /** A fixed pseudo-random value in [-1, 1] for a grid corner. */
    private static float lattice(int x, int y, int z, int seed) {
        int hash = x * 0x27D4EB2D ^ y * 0x165667B1 ^ z * 0x61C88647 ^ seed * 0x5BD1E995;
        hash ^= hash >>> 15;
        hash *= 0x2C1B3C6D;
        hash ^= hash >>> 12;
        hash *= 0x297A2D39;
        hash ^= hash >>> 15;
        return (hash & 0xFFFFFF) / (float) 0xFFFFFF * 2.0f - 1.0f;
    }
}
