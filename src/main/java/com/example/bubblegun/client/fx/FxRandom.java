package com.example.bubblegun.client.fx;

/**
 * A small fast random number source (xorshift), so spawning thousands of particles a second allocates nothing and
 * does not contend on a shared generator. Not for anything but looks. Not thread safe: one per thread.
 */
public final class FxRandom {

    private long state;

    /** @param seed any number; 0 is replaced by a fixed non-zero seed */
    public FxRandom(long seed) {
        this.state = seed == 0 ? 0x9E3779B97F4A7C15L : seed;
    }

    /** A number in [0, 1). */
    public float next() {
        state ^= state << 13;
        state ^= state >>> 7;
        state ^= state << 17;
        return (state >>> 40) / (float) (1L << 24);
    }

    /** A number in [-1, 1). */
    public float signed() {
        return next() * 2.0f - 1.0f;
    }
}
