package com.example.bubblegun.ranger.core;

/**
 * Where and when the Oceanic Cataclysm's three secondary blasts go off round the spear's impact, shared by the server
 * (which strikes there) and the clients (which draw the water there without a message of their own): the ring's turn
 * is a hash of the impact point itself, which the server already sends with the impact, so both sides agree.
 */
public final class CataclysmRing {

    /** The secondary blasts on the ring. */
    public static final int BLASTS = 3;
    /** How far out the ring of blasts is, blocks. */
    public static final double RADIUS = 4.0;
    /** When the water column rises, ticks after the impact. */
    public static final int COLUMN_DELAY_TICKS = 3;
    /** When each blast goes off, ticks after the impact. */
    private static final int[] BLAST_DELAY_TICKS = {7, 11, 15};
    private static final double TAU = Math.PI * 2.0;
    /** A 64-bit odd constant (the golden ratio's) that spreads the point's bits. */
    private static final long SPREAD = 0x9E3779B97F4A7C15L;

    private CataclysmRing() {
    }

    /** When blast {@code index} (0..{@link #BLASTS} − 1, clamped) goes off, ticks after the impact. */
    public static int blastDelayTicks(int index) {
        return BLAST_DELAY_TICKS[Math.max(0, Math.min(BLASTS - 1, index))];
    }

    /** The ring's turn for an impact point, radians 0..2π: the same on every side for the same point. */
    public static double turn(double x, double y, double z) {
        long hash = Double.doubleToLongBits(x) * SPREAD;
        hash = (hash ^ (hash >>> 29) ^ Double.doubleToLongBits(y)) * SPREAD;
        hash = (hash ^ (hash >>> 31) ^ Double.doubleToLongBits(z)) * SPREAD;
        hash ^= hash >>> 32;
        return (hash >>> 11) * 0x1.0p-53 * TAU;
    }

    /** The angle of blast {@code index} on a ring turned by {@code turn}, radians (a third of a turn apart). */
    public static double angle(double turn, int index) {
        return turn + TAU * Math.max(0, Math.min(BLASTS - 1, index)) / BLASTS;
    }
}
