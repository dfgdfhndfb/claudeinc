package com.example.bubblegun.ultimate.core;

/**
 * What a blast does to the ground around it, cell by cell, as a ragged bowl rather than a perfect sphere: the cells
 * inside it are blown away, the cells lining it turn into bubble blocks, and around its edge a splash ring of
 * surface cells turns too, ever more sparsely. A few cells of the ring get a shard of the burst shell stuck in them.
 *
 * <p>Coordinates are relative to the surface cell under the blast (0, 0, 0): {@code dy} is up. The same seed gives
 * the same crater, so it is reproducible and testable; it is pure maths, and the server checks every cell against
 * the world's rules before it changes anything.
 *
 * @param radius  the bowl's radius at the surface, blocks (its edge is ragged by up to {@link #EDGE_JITTER})
 * @param depth   how deep the bowl is at its centre, blocks
 * @param ceiling how high above the surface the blast still clears things away, blocks
 * @param splash  how far beyond the bowl the splash ring reaches, as a share of the radius
 * @param seed    the crater's seed
 */
public record CraterShape(double radius, double depth, double ceiling, double splash, long seed) {

    /** What happens to a cell. */
    public enum Cell {
        /** Left as it is. */
        KEEP,
        /** Blown away. */
        BREAK,
        /** Lines the bowl: turns into a bubble block. */
        LINE,
        /** In the splash ring: turns into a bubble block if it is part of the surface. */
        SPLASH
    }

    /** The bowl's edge wanders in and out by up to this share of the radius. */
    public static final double EDGE_JITTER = 0.18;
    /** The lining is this many blocks thick. */
    public static final double LINING = 1.4;
    /** Right at the bowl's edge, a splash-ring cell turns with this chance; it falls to 0 at the ring's outer edge. */
    public static final double SPLASH_CHANCE = 0.85;
    /** The chance that a cell of the inner half of the splash ring gets a shard stuck in it. */
    public static final double SHARD_CHANCE = 0.035;

    /** A crater with every value kept sensible. */
    public CraterShape {
        radius = finite(radius, 1.0, 1.0);
        depth = finite(depth, 0.0, radius * 0.4);
        ceiling = finite(ceiling, 0.0, radius * 0.6);
        splash = finite(splash, 0.0, 0.5);
    }

    /** The largest |dx| or |dz| any cell that is not {@link Cell#KEEP} can have. */
    public int reach() {
        return (int) Math.ceil(radius * (1.0 + EDGE_JITTER) * (1.0 + splash)) + 1;
    }

    /** The lowest dy any changed cell can have. */
    public int bottom() {
        return -(int) Math.ceil(depth + LINING) - 1;
    }

    /** The highest dy any changed cell can have. */
    public int top() {
        return (int) Math.ceil(ceiling) + 1;
    }

    /** What happens to the cell at (dx, dy, dz). */
    public Cell at(int dx, int dy, int dz) {
        double edge = edgeAt(dx, dz);
        double horizontal = Math.sqrt((double) dx * dx + (double) dz * dz);
        double share = horizontal / edge;
        if (share < 1.0) {
            // The bowl: a half ellipsoid below the surface, open sky above it up to the ceiling (thinning outwards).
            double floor = -depth * Math.sqrt(Math.max(0.0, 1.0 - share * share));
            double roof = ceiling * (1.0 - share * share * 0.6);
            if (dy > floor && dy <= roof) {
                return Cell.BREAK;
            }
            if (dy <= floor && dy > floor - LINING) {
                return Cell.LINE;
            }
            return Cell.KEEP;
        }
        double ring = edge * splash;
        if (ring <= 0.0 || horizontal > edge + ring || dy > 1 || dy < -2) {
            return Cell.KEEP;
        }
        double outward = (horizontal - edge) / ring;
        double chance = SPLASH_CHANCE * (1.0 - outward);
        return hash(dx, dy, dz, 1) < chance ? Cell.SPLASH : Cell.KEEP;
    }

    /** Whether the surface column at (dx, dz) gets a shard of the burst shell stuck upright in it. */
    public boolean shard(int dx, int dz) {
        double edge = edgeAt(dx, dz);
        double horizontal = Math.sqrt((double) dx * dx + (double) dz * dz);
        double ring = edge * splash;
        if (ring <= 0.0 || horizontal < edge || horizontal > edge + ring * 0.5) {
            return false;
        }
        return hash(dx, 0, dz, 2) < SHARD_CHANCE;
    }

    /** How tall the shard in that column is, 1 to 3 blocks. */
    public int shardHeight(int dx, int dz) {
        return 1 + (int) (hash(dx, 0, dz, 3) * 3.0);
    }

    /**
     * A number from 0 (inclusive) to 1 (exclusive) for the cell and purpose, the same every time: which surface
     * cells get which bubble block, and the like.
     */
    public double hash(int dx, int dy, int dz, int salt) {
        long h = seed ^ 0x9E3779B97F4A7C15L * (salt + 1);
        h ^= dx * 0x632BE59BD9B4E019L;
        h = mix(h);
        h ^= dy * 0x85157AF5L;
        h = mix(h);
        h ^= dz * 0xC2B2AE3D27D4EB4FL;
        h = mix(h);
        return (h >>> 11) * 0x1.0p-53;
    }

    /** The bowl's radius in the direction of (dx, dz). */
    private double edgeAt(int dx, int dz) {
        double angle = Math.atan2(dz, dx);
        double phaseA = (seed & 0xFFFF) / 65536.0 * Math.PI * 2.0;
        double phaseB = ((seed >>> 16) & 0xFFFF) / 65536.0 * Math.PI * 2.0;
        double phaseC = ((seed >>> 32) & 0xFFFF) / 65536.0 * Math.PI * 2.0;
        double wander = 0.55 * Math.sin(3.0 * angle + phaseA) + 0.3 * Math.sin(5.0 * angle + phaseB)
                + 0.15 * Math.sin(9.0 * angle + phaseC);
        return radius * (1.0 + EDGE_JITTER * wander);
    }

    private static long mix(long value) {
        long z = value;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static double finite(double value, double min, double fallback) {
        return Double.isFinite(value) ? Math.max(min, value) : fallback;
    }
}
