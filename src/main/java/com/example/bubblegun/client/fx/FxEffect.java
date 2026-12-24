package com.example.bubblegun.client.fx;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One effect as described in {@code assets/<namespace>/fx/<name>.json}: what it emits, how it bends the air, its
 * flash of light, and how it shakes the camera and pulses the screen. Immutable and shared by every place it plays.
 *
 * <p>Played once ({@code BubbleFX.spawn}) every part starts at once: bursts emit, streams run for their duration,
 * distortions and the flash play out. Attached to a creature ({@code BubbleFX.attachAura} or {@code attachTrail})
 * streams run for as long as it stays attached and parts marked {@code follow} move with the creature, those marked
 * {@code loop} starting over until it is detached.
 *
 * @param id          the effect's id ({@code bubblegun:big_pop})
 * @param emitters    what it emits
 * @param distortions how it bends the air
 * @param flash       its flash of light, or null
 * @param shake       how it shakes the camera, or null
 * @param fov         how it kicks the field of view, or null
 * @param pulse       how it flashes the screen's edges (chromatic aberration, vignette), or null
 */
public record FxEffect(String id, List<Emitter> emitters, List<Distortion> distortions, @Nullable Flash flash,
                       @Nullable Shake shake, @Nullable Fov fov, @Nullable Pulse pulse) {

    /** Copies the lists so the effect cannot change. */
    public FxEffect {
        emitters = List.copyOf(emitters);
        distortions = List.copyOf(distortions);
    }

    /** The shape particles are born in. */
    public enum Shape {
        /** At the effect's position. */
        POINT,
        /** In (or on, with {@code surface}) a ball of {@code radius}. */
        SPHERE,
        /** On a circle of {@code radius} square to {@code axis}. */
        RING,
        /** At the point, heading out within {@code angle} of {@code axis}. */
        CONE,
        /** Over the attached creature's body (its bounding box); a point when there is none. */
        ENTITY
    }

    /** How an emitter emits. */
    public enum Mode {
        /** All at once, {@code count} particles. */
        BURST,
        /** {@code rate} particles a second, for {@code duration} seconds (0: while attached, or one second). */
        STREAM
    }

    /** What a particle is. */
    public enum Kind {
        /** A flat picture facing the camera. */
        SPRITE,
        /** A 3D soap bubble: a shimmering film with a glint, that pops into its {@code onDeath} effect. */
        BUBBLE,
        /** A ribbon trailing behind it: where it (or what it follows) has been. */
        RIBBON,
        /**
         * A shield: a large film sphere round its origin, bright at the rim, with rings rippling out from the point
         * the effect was aimed at ({@link FxParams#withDirection}) and fading fast. Its size is the sphere's
         * diameter.
         */
        SHELL
    }

    /** How a particle is drawn. */
    public enum Material {
        /** Added to what is behind: sparks and flashes, never darkening. */
        ADDITIVE,
        /** Glowing: full bright, added, and drawn into the bloom so it gets a halo. */
        EMISSIVE,
        /** Soap film: see-through, colours shifting with the view angle and time, with a glint. */
        IRIDESCENT,
        /** Plain see-through: drops, smoke, foam. */
        TRANSLUCENT
    }

    /** Which way particles set off. */
    public enum Direction {
        /** Away from the emitter's centre (or axis, for a ring). */
        OUTWARD,
        /** Along {@code vector} (then spread). */
        VECTOR,
        /** Any direction. */
        RANDOM,
        /**
         * Along the direction the effect was aimed ({@link FxParams#withDirection}: a muzzle's line of fire, the way
         * a shot struck), then spread; outward when it was not aimed.
         */
        AIM
    }

    /** The shape a distortion bends the air in. */
    public enum DistortionShape {
        /** A ball of air bulging outwards. */
        SPHERE,
        /** An upright column of shimmering air. */
        CYLINDER,
        /** A flat ring lying level, bending the air across its band. */
        RING,
        /** A level ring sweeping outward from the centre: a shock wave. */
        RING_WAVE
    }

    /**
     * Where particles are born.
     *
     * @param shape   the shape
     * @param radius  its size, blocks
     * @param surface whether they are born on the surface of a sphere rather than inside it
     * @param angle   a cone's half-angle, radians
     * @param axis    a ring's axis or a cone's direction (unit length)
     */
    public record Origin(Shape shape, float radius, boolean surface, float angle, float[] axis) {
        /** Copies the axis. */
        public Origin {
            axis = axis.clone();
        }

        /** The axis (a copy). */
        @Override
        public float[] axis() {
            return axis.clone();
        }

        /** Axis component {@code index} (0 x, 1 y, 2 z). */
        public float axis(int index) {
            return axis[index];
        }
    }

    /**
     * One emitter.
     *
     * @param origin   where its particles are born
     * @param mode     burst or stream
     * @param count    a burst's particle count
     * @param rate     a stream's particles per second
     * @param duration a stream's length, seconds (0: while attached, one second when played once)
     * @param delay    how long after the effect starts it begins, seconds
     * @param particle the particles it emits
     */
    public record Emitter(Origin origin, Mode mode, FxRange count, float rate, float duration, float delay,
                          Particle particle) {
    }

    /**
     * How a particle sets off and moves.
     *
     * @param speed      its starting speed, blocks per second
     * @param direction  which way it sets off
     * @param vector     the direction for {@link Direction#VECTOR} (unit length)
     * @param spread     how far from that direction it may stray, radians
     * @param inherit    how much of the attached creature's own velocity it takes (0..1)
     * @param gravity    pull down, blocks per second squared (negative floats up)
     * @param drag       air resistance, per second (0 none)
     * @param turbulence random swirling, blocks per second squared
     * @param bounce     how much speed it keeps bouncing off blocks (0: stops dead)
     * @param collide    whether it hits blocks at all
     * @param spin       its spin, radians per second
     */
    public record Motion(FxRange speed, Direction direction, float[] vector, float spread, float inherit,
                         float gravity, float drag, float turbulence, float bounce, boolean collide, FxRange spin) {
        /** Copies the vector. */
        public Motion {
            vector = vector.clone();
        }

        /** The direction vector (a copy). */
        @Override
        public float[] vector() {
            return vector.clone();
        }

        /** Vector component {@code index}. */
        public float vector(int index) {
            return vector[index];
        }
    }

    /**
     * How a particle looks over its life.
     *
     * @param texture    its texture ({@code bubblegun:textures/fx/spark.png})
     * @param material   how it is drawn
     * @param size       its size over its life, blocks
     * @param color      its colour over its life
     * @param alpha      its opacity over its life (times the colour's alpha)
     * @param glow       how brightly an emissive particle glows (1 plain, more blooms more)
     * @param shimmer    how fast an iridescent film's colours drift (1 = as designed)
     * @param thickness  an iridescent film's thickness, nanometres (decides its colours)
     * @param pattern    what is drawn over a shield's film
     */
    public record Look(String texture, Material material, FxCurve size, FxColorCurve color, FxCurve alpha,
                       float glow, float shimmer, float thickness, Pattern pattern) {
    }

    /** What is drawn over a shield's ({@link Kind#SHELL}) soap film; other particles ignore it. */
    public enum Pattern {
        /** The film alone. */
        PLAIN,
        /** A force field: a grid of hexagonal cells in the particle's colour, flickering, lit up by the ripple. */
        HEX
    }

    /**
     * One kind of particle.
     *
     * @param kind         what it is
     * @param lifetime     how long it lives, seconds
     * @param look         how it looks
     * @param motion       how it moves
     * @param speedOverLife its speed multiplier over its life
     * @param orbitRadius  if above 0, it circles its origin at this radius, blocks, instead of flying free
     * @param orbitSpeed   how fast it circles, radians per second
     * @param follow       whether it moves with what it was attached to
     * @param ribbonLength a ribbon's length in points (2..32)
     * @param ribbonWidth  a ribbon's width at its head, blocks
     * @param onDeath      the effect played where it dies (a bubble's pop), or null
     */
    public record Particle(Kind kind, FxRange lifetime, Look look, Motion motion, FxCurve speedOverLife,
                           float orbitRadius, float orbitSpeed, boolean follow, int ribbonLength, float ribbonWidth,
                           @Nullable String onDeath) {
    }

    /**
     * A distortion of the air.
     *
     * @param shape    its shape
     * @param radius   its radius over its life, blocks
     * @param strength how far it bends the picture over its life, as a share of its own radius (0.1: a tenth)
     * @param width    the band's width for rings, blocks (a cylinder's height)
     * @param duration how long it lasts, seconds
     * @param noise    how much it shimmers (0..1)
     * @param follow   whether it moves with what the effect is attached to
     * @param loop     whether it starts over while attached
     * @param offset   where it is from the effect's position, blocks (x, y, z)
     */
    public record Distortion(DistortionShape shape, FxCurve radius, FxCurve strength, float width, float duration,
                             float noise, boolean follow, boolean loop, float[] offset) {
        /** Copies the offset. */
        public Distortion {
            offset = offset.clone();
        }

        /** The offset (a copy). */
        @Override
        public float[] offset() {
            return offset.clone();
        }

        /** Offset component {@code index}. */
        public float offset(int index) {
            return offset[index];
        }
    }

    /**
     * A flash of light: a glowing halo that blooms.
     *
     * @param color    its colour over its life
     * @param size     its size over its life, blocks
     * @param glow     how brightly it glows
     * @param duration how long it lasts, seconds
     * @param follow   whether it moves with what the effect is attached to
     * @param loop     whether it starts over while attached
     */
    public record Flash(FxColorCurve color, FxCurve size, float glow, float duration, boolean follow,
                        boolean loop) {
    }

    /**
     * A camera shake.
     *
     * @param strength how hard, at the source (0..1)
     * @param radius   how far away it is felt at all, blocks
     * @param duration how long it takes to die away, seconds
     */
    public record Shake(float strength, float radius, float duration) {
    }

    /**
     * A kick of the field of view.
     *
     * @param amount   degrees added at the start (negative narrows)
     * @param radius   how far away it is felt, blocks
     * @param duration how long it takes to settle, seconds
     */
    public record Fov(float amount, float radius, float duration) {
    }

    /**
     * A flash of the screen's edges.
     *
     * @param aberration how far the colours split at the start (0..1)
     * @param vignette   how dark the edges get at the start (0..1)
     * @param radius     how far away it is felt, blocks
     * @param duration   how long it takes to fade, seconds
     */
    public record Pulse(float aberration, float vignette, float radius, float duration) {
    }
}
