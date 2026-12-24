package com.example.bubblegun.client.vfx;

import java.util.Arrays;

/**
 * Keeps the projectile sounds a mix rather than a wall: the same sound asked for again at almost the same place and
 * moment plays once (a volley of twenty pellets striking one wall is one impact, a little louder), and no more
 * than a few sounds of a priority start in any short window. The player's own and special sounds get the most room.
 * Distance and attenuation are the game's own (every sound plays at its place in the world).
 */
public final class SoundCueSystem {

    /** Two asks of one sound closer than this in time merge, milliseconds. */
    public static final long MERGE_MILLIS = 45L;
    /** ... and closer than this in space, blocks. */
    public static final double MERGE_DISTANCE = 1.5;
    /** The window in which starts are counted, milliseconds. */
    public static final long WINDOW_MILLIS = 100L;
    /** How much a merged sound grows per merged ask, and its most. */
    private static final float MERGE_BOOST = 0.12f;
    private static final float MAX_BOOST = 1.6f;
    private static final int RECENT = 64;

    private final String[] sounds = new String[RECENT];
    private final double[] xs = new double[RECENT];
    private final double[] ys = new double[RECENT];
    private final double[] zs = new double[RECENT];
    private final long[] times = new long[RECENT];
    private final int[] priorities = new int[RECENT];
    private final int[] merges = new int[RECENT];
    private int next;
    private long played;
    private long merged;
    private long dropped;

    /**
     * What to do with an ask to play a sound.
     *
     * @param play   whether to start it
     * @param volume its volume factor (merged asks make the first one a little louder; 1 otherwise)
     */
    public record Decision(boolean play, float volume) {
        static final Decision DROP = new Decision(false, 0.0f);
    }

    /** How many sounds of a priority may start in one window. */
    public static int limit(PerformanceManager.Priority priority) {
        return switch (priority) {
            case FAR -> 3;
            case NEARBY -> 6;
            case OWN -> 10;
            case SPECIAL -> 16;
        };
    }

    /**
     * Decides about an ask to play {@code sound} at a point.
     *
     * @param nowMillis a steady clock, milliseconds
     */
    public Decision ask(String sound, double x, double y, double z, PerformanceManager.Priority priority,
                        long nowMillis) {
        int starts = 0;
        for (int index = 0; index < RECENT; index++) {
            if (sounds[index] == null || nowMillis - times[index] > WINDOW_MILLIS || nowMillis < times[index]) {
                continue;
            }
            if (sounds[index].equals(sound) && nowMillis - times[index] <= MERGE_MILLIS
                    && distanceSquared(index, x, y, z) <= MERGE_DISTANCE * MERGE_DISTANCE) {
                merges[index]++;
                merged++;
                return new Decision(false, Math.min(MAX_BOOST, 1.0f + MERGE_BOOST * merges[index]));
            }
            if (priorities[index] == priority.ordinal()) {
                starts++;
            }
        }
        if (starts >= limit(priority)) {
            dropped++;
            return Decision.DROP;
        }
        sounds[next] = sound;
        xs[next] = x;
        ys[next] = y;
        zs[next] = z;
        times[next] = nowMillis;
        priorities[next] = priority.ordinal();
        merges[next] = 0;
        next = (next + 1) % RECENT;
        played++;
        return new Decision(true, 1.0f);
    }

    /** Sounds started. */
    public long played() {
        return played;
    }

    /** Asks merged into a sound already playing. */
    public long merged() {
        return merged;
    }

    /** Asks dropped because their window was full. */
    public long dropped() {
        return dropped;
    }

    /** Forgets recent sounds (a world change). */
    public void clear() {
        Arrays.fill(sounds, null);
        next = 0;
    }

    private double distanceSquared(int index, double x, double y, double z) {
        double dx = xs[index] - x;
        double dy = ys[index] - y;
        double dz = zs[index] - z;
        return dx * dx + dy * dy + dz * dz;
    }
}
