package com.example.bubblegun.client.visual;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * How one kind of styled particle looks and moves. Sizes are in blocks; speeds in blocks per tick; gravity is the
 * game's unit (1 = falling like a raindrop, negative rises).
 *
 * @param minLife      shortest life in ticks
 * @param maxLife      longest life in ticks
 * @param minSize      smallest size
 * @param maxSize      largest size
 * @param startSize    size at birth, as a multiple of the chosen size
 * @param endSize      size at death, as a multiple of the chosen size
 * @param alpha        opacity at full strength
 * @param fadeIn       share of the life spent fading in
 * @param fadeOut      share of the life spent fading out
 * @param gravity      pull down (negative: rise)
 * @param drag         share of the speed kept every tick
 * @param spin         largest turning speed in radians per tick (each particle turns its own way and speed)
 * @param jitter       largest random push per tick, so no two particles fly the same path
 * @param collides     whether it stops on blocks
 * @param emissive     whether it glows (full brightness, unless glow is switched off)
 * @param twinkle      how much the opacity flickers, 0..1
 * @param animation    how it picks its sprite
 * @param after        what it leaves when it dies
 * @param aligned      whether its sprite turns to follow its flight on screen (streaks, cuts)
 */
@Environment(EnvType.CLIENT)
public record ParticleStyle(int minLife, int maxLife, float minSize, float maxSize, float startSize, float endSize,
                            float alpha, float fadeIn, float fadeOut, float gravity, float drag, float spin,
                            float jitter, boolean collides, boolean emissive, float twinkle, Animation animation,
                            Ending after, boolean aligned) {

    /** How a particle picks among its sprites. */
    public enum Animation {
        /** One sprite at random for its whole life. */
        RANDOM,
        /** The sprites in order over its life (a short animation). */
        OVER_LIFE,
        /** The sprites cycling a few times a second (a shimmer). */
        CYCLE
    }

    /** What a particle leaves when it dies. */
    public enum Ending {
        NOTHING,
        /** A bubble pop where it was. */
        POP,
        /** It dies a moment after it lands (droplets). */
        LANDS
    }

    public ParticleStyle {
        if (minLife <= 0 || maxLife < minLife || minSize <= 0.0f || maxSize < minSize || drag < 0.0f
                || drag > 1.0f || fadeIn < 0.0f || fadeOut < 0.0f || fadeIn + fadeOut > 1.0f) {
            throw new IllegalArgumentException("bad particle style");
        }
    }

    /** Starts a style with the life, size and opacity every particle needs; the rest is plain until set. */
    public static Builder builder(int minLife, int maxLife, float minSize, float maxSize, float alpha) {
        return new Builder(minLife, maxLife, minSize, maxSize, alpha);
    }

    /** Builds a {@link ParticleStyle}. */
    public static final class Builder {

        private final int minLife;
        private final int maxLife;
        private final float minSize;
        private final float maxSize;
        private final float alpha;
        private float startSize = 1.0f;
        private float endSize = 1.0f;
        private float fadeIn = 0.1f;
        private float fadeOut = 0.3f;
        private float gravity;
        private float drag = 0.9f;
        private float spin;
        private float jitter;
        private boolean collides;
        private boolean emissive;
        private float twinkle;
        private Animation animation = Animation.RANDOM;
        private Ending after = Ending.NOTHING;
        private boolean aligned;

        private Builder(int minLife, int maxLife, float minSize, float maxSize, float alpha) {
            this.minLife = minLife;
            this.maxLife = maxLife;
            this.minSize = minSize;
            this.maxSize = maxSize;
            this.alpha = alpha;
        }

        /** Size at birth and at death, as multiples of the chosen size. */
        public Builder grows(float start, float end) {
            this.startSize = start;
            this.endSize = end;
            return this;
        }

        /** Shares of the life spent fading in and out. */
        public Builder fades(float in, float out) {
            this.fadeIn = in;
            this.fadeOut = out;
            return this;
        }

        /** Gravity (negative rises) and the share of speed kept each tick. */
        public Builder moves(float gravity, float drag) {
            this.gravity = gravity;
            this.drag = drag;
            return this;
        }

        public Builder spins(float spin) {
            this.spin = spin;
            return this;
        }

        public Builder jitters(float jitter) {
            this.jitter = jitter;
            return this;
        }

        public Builder collides() {
            this.collides = true;
            return this;
        }

        public Builder glows() {
            this.emissive = true;
            return this;
        }

        public Builder twinkles(float amount) {
            this.twinkle = amount;
            return this;
        }

        public Builder animates(Animation animation) {
            this.animation = animation;
            return this;
        }

        public Builder leaves(Ending ending) {
            this.after = ending;
            return this;
        }

        /** Turns the sprite to follow the particle's flight on screen (its +x along the motion). */
        public Builder aligns() {
            this.aligned = true;
            return this;
        }

        public ParticleStyle build() {
            return new ParticleStyle(minLife, maxLife, minSize, maxSize, startSize, endSize, alpha, fadeIn, fadeOut,
                    gravity, drag, spin, jitter, collides, emissive, twinkle, animation, after, aligned);
        }
    }
}
