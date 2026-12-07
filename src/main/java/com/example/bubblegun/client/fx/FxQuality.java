package com.example.bubblegun.client.fx;

/**
 * Quality presets: how many particles, how far away effects are drawn, how many bloom blur passes.
 */
public enum FxQuality {
    /** For weak machines: few particles, no distortion, short range. */
    LOW(500, 0.4f, 32.0f, 3, false),
    /** A light default. */
    MEDIUM(1500, 0.7f, 48.0f, 4, true),
    /** Everything as designed. */
    HIGH(3000, 1.0f, 64.0f, 5, true),
    /** Everything, further away and with a wider glow. */
    ULTRA(6000, 1.0f, 96.0f, 6, true);

    private final int maxParticles;
    private final float density;
    private final float range;
    private final int bloomPasses;
    private final boolean distortion;

    FxQuality(int maxParticles, float density, float range, int bloomPasses, boolean distortion) {
        this.maxParticles = maxParticles;
        this.density = density;
        this.range = range;
        this.bloomPasses = bloomPasses;
        this.distortion = distortion;
    }

    /** The most particles alive at once. */
    public int maxParticles() {
        return maxParticles;
    }

    /** The share of designed particles emitted close up (0..1). */
    public float density() {
        return density;
    }

    /** How far away effects are drawn at all, blocks. */
    public float range() {
        return range;
    }

    /** How many times bloom halves and blurs (more is a wider, softer glow). */
    public int bloomPasses() {
        return bloomPasses;
    }

    /** Whether air distortion is drawn at this quality (if it is switched on). */
    public boolean distortion() {
        return distortion;
    }

    /**
     * The share of designed particles an effect {@code distance} blocks away emits: the full {@link #density()}
     * within half the range, thinning to a quarter of it at the range, none beyond.
     */
    public float emitScale(float distance) {
        if (Float.isNaN(distance) || distance > range) {
            return 0.0f;
        }
        float half = range * 0.5f;
        if (distance <= half) {
            return density;
        }
        float beyond = (distance - half) / half;
        return density * (1.0f - 0.75f * beyond);
    }
}
