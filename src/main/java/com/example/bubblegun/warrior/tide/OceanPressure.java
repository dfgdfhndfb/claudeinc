package com.example.bubblegun.warrior.tide;

/**
 * Ocean Pressure, the Tidal Breaker's passive: every strike of the hammer that lands adds a stack (up to
 * {@link #MAX_STACKS}); after {@link #DECAY_DELAY_TICKS} without a new stack they drain one every
 * {@link #DECAY_STEP_TICKS}. Kept in the hammer itself as an item component ({@code bubblegun:ocean_pressure}), so
 * every client sees it on the weapon's core; the record only changes when stacks are gained or spent, and the
 * current amount is worked out from the world's time ({@link #at}) the same way on the server and on clients.
 *
 * @param stacks   stacks as of {@code lastGain}, 0 to {@link #MAX_STACKS}
 * @param lastGain the world time (ticks) they were last gained or spent
 */
public record OceanPressure(int stacks, long lastGain) {

    /** The most stacks. */
    public static final int MAX_STACKS = 5;
    /** Stacks start to drain this long after the last gain, ticks (about 6 seconds out of combat). */
    public static final long DECAY_DELAY_TICKS = 120L;
    /** Then one drains every this many ticks. */
    public static final long DECAY_STEP_TICKS = 20L;
    /** No pressure at all. */
    public static final OceanPressure NONE = new OceanPressure(0, 0L);

    /** Pressure with its stacks kept within 0 to {@link #MAX_STACKS}. */
    public OceanPressure {
        stacks = Math.max(0, Math.min(MAX_STACKS, stacks));
    }

    /** The stacks at world time {@code now}, after draining. */
    public int at(long now) {
        if (stacks == 0) {
            return 0;
        }
        long idle = now - lastGain;
        if (idle <= DECAY_DELAY_TICKS) {
            return stacks;
        }
        long lost = (idle - DECAY_DELAY_TICKS - 1L) / DECAY_STEP_TICKS + 1L;
        return lost >= stacks ? 0 : (int) (stacks - lost);
    }

    /** The stacks at {@code now} as a share of the most, 0 to 1 (the core's glow). */
    public float share(long now) {
        return at(now) / (float) MAX_STACKS;
    }

    /** Whether it is full at {@code now}. */
    public boolean full(long now) {
        return at(now) >= MAX_STACKS;
    }

    /** This pressure with {@code amount} more stacks gained at {@code now} (draining starts over). */
    public OceanPressure gain(long now, int amount) {
        return new OceanPressure(at(now) + Math.max(0, amount), now);
    }

    /** This pressure with {@code amount} stacks spent at {@code now}; what is left drains from now on. */
    public OceanPressure spend(long now, int amount) {
        return new OceanPressure(at(now) - Math.max(0, amount), now);
    }

    /** Whether nothing is left at {@code now} (the component can be dropped from the hammer). */
    public boolean empty(long now) {
        return at(now) == 0;
    }
}
