package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.Spring;
import com.example.bubblegun.client.anim.Track;

/**
 * Geometry and motion of the summoner's bubble hat: a band around the top of the head, a big round-ish bubble
 * sitting on it (a core cube plus slabs sticking out on every axis, so it reads as round) and a crown for the top
 * set, which rides on the bubble.
 *
 * <p>The bubble is jelly: three soft springs ({@link Wobble}) driven by how the wearer moves make it lean back
 * when running, tip sideways when strafing or turning and squash and stretch on jumps and landings, then wobble
 * back. At rest it breathes slowly. Coordinates are model pixels with y pointing down and 0 at the top of the
 * head; the bubble's base is at 0, so it turns and squashes around where it sits.
 */
public final class HatMotion {

    /**
     * What the pose depends on.
     *
     * @param forwardLean lean from the springs, radians
     * @param sideLean    sideways lean from the springs, radians
     * @param squash      squash from the springs (positive is flatter)
     * @param size        scale of the bubble for the armour set
     * @param time        the wearer's age in ticks, with the frame's fraction
     */
    public record Input(float forwardLean, float sideLean, float squash, float size, float time) {
    }

    /** The model; texture 128x64 painted by {@code tools/generate_armor_assets.py}. */
    public static final RigSpec SPEC = RigSpec.builder(128, 64)
            .part("band", null, 0.0f, 0.0f, 0.0f, RigSpec.box(0, 0, -4.5f, -1, -4.5f, 9, 2, 9))
            .part("bubble", null, 0.0f, 0.0f, 0.0f,
                    RigSpec.box(0, 11, -5, -11, -5, 10, 10, 10),
                    RigSpec.box(0, 31, -6, -10, -4, 12, 8, 8),
                    RigSpec.box(40, 11, -4, -10, -6, 8, 8, 12),
                    RigSpec.box(40, 0, -4, -12, -4, 8, 1, 8))
            .part("crown", "bubble", 0.0f, 0.0f, 0.0f,
                    RigSpec.box(80, 0, -3, -13.5f, -3, 6, 2, 6),
                    RigSpec.box(80, 8, -3, -15, -0.5f, 1, 2, 1),
                    RigSpec.box(80, 8, 2, -15, -0.5f, 1, 2, 1),
                    RigSpec.box(80, 8, -0.5f, -15.5f, -3, 1, 2, 1),
                    RigSpec.box(80, 8, -0.5f, -15.5f, 2, 1, 2, 1))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BUBBLE = RIG.part("bubble");
    /** Squash spreads the bubble sideways by this share of how much it flattens. */
    private static final float SQUASH_SPREAD = 0.5f;
    private static final float BREATH_TICKS = 48.0f;
    /** A slow breath at rest: a little taller and narrower, and back. */
    private static final Track BREATH = Track.builder().key(0, 0.0f).key(BREATH_TICKS * 0.45f, 1.0f)
            .key(BREATH_TICKS, 0.0f).build();
    private static final float BREATH_STRENGTH = 0.025f;

    private HatMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(Input input, Pose out) {
        out.reset();
        float breath = BREATH_STRENGTH * BREATH.sample(input.time() % BREATH_TICKS);
        float squash = input.squash() - breath;
        float spread = input.size() * (1.0f + SQUASH_SPREAD * squash);
        out.set(BUBBLE, Channel.PITCH, -input.forwardLean());
        out.set(BUBBLE, Channel.ROLL, -input.sideLean());
        out.set(BUBBLE, Channel.SCALE_X, spread);
        out.set(BUBBLE, Channel.SCALE_Y, input.size() * (1.0f - squash));
        out.set(BUBBLE, Channel.SCALE_Z, spread);
    }

    /**
     * The jelly springs of one wearer, stepped once per tick with how the wearer moved during it.
     */
    public static final class Wobble {

        /** Lean, in radians, per block per tick of speed. */
        private static final float SPEED_LEAN = 2.0f;
        /** Extra push per block per tick squared of acceleration. */
        private static final float ACCELERATION_PUSH = 1.5f;
        /** Sideways push per degree of turn per tick. */
        private static final float TURN_PUSH = 0.004f;
        /** Squash push per block per tick squared of vertical acceleration. */
        private static final float SQUASH_PUSH = 2.5f;
        private static final float MAX_LEAN = 0.6f;
        private static final float MAX_SQUASH = 0.3f;
        /** Soft, lightly damped springs: the bubble overshoots and jiggles a few times. */
        private static final float LEAN_STIFFNESS = 0.22f;
        private static final float LEAN_DAMPING = 0.82f;
        private static final float SQUASH_STIFFNESS = 0.3f;
        private static final float SQUASH_DAMPING = 0.78f;

        private final Spring forward = new Spring(LEAN_STIFFNESS, LEAN_DAMPING);
        private final Spring side = new Spring(LEAN_STIFFNESS, LEAN_DAMPING);
        private final Spring squash = new Spring(SQUASH_STIFFNESS, SQUASH_DAMPING);
        private double lastForward;
        private double lastSide;
        private double lastVertical;
        private boolean started;

        /**
         * One tick of motion.
         *
         * @param forwardSpeed blocks moved forward this tick (in the wearer's facing)
         * @param sideSpeed    blocks moved to the right
         * @param verticalSpeed blocks moved up
         * @param turnDegrees  degrees turned (clockwise seen from above)
         */
        public void step(double forwardSpeed, double sideSpeed, double verticalSpeed, float turnDegrees) {
            if (!started) {
                started = true;
                lastForward = forwardSpeed;
                lastSide = sideSpeed;
                lastVertical = verticalSpeed;
            }
            float forwardPush = (float) -(forwardSpeed - lastForward) * ACCELERATION_PUSH;
            float sidePush = (float) -(sideSpeed - lastSide) * ACCELERATION_PUSH - turnDegrees * TURN_PUSH;
            float squashPush = (float) -(verticalSpeed - lastVertical) * SQUASH_PUSH;
            forward.step((float) -forwardSpeed * SPEED_LEAN, forwardPush);
            forward.clamp(MAX_LEAN);
            side.step((float) -sideSpeed * SPEED_LEAN, sidePush);
            side.clamp(MAX_LEAN);
            squash.step(0.0f, squashPush);
            squash.clamp(MAX_SQUASH);
            lastForward = forwardSpeed;
            lastSide = sideSpeed;
            lastVertical = verticalSpeed;
        }

        /** Forward lean between ticks, radians. */
        public float forwardLean(float tickDelta) {
            return forward.get(tickDelta);
        }

        /** Sideways lean between ticks, radians. */
        public float sideLean(float tickDelta) {
            return side.get(tickDelta);
        }

        /** Squash between ticks. */
        public float squash(float tickDelta) {
            return squash.get(tickDelta);
        }
    }
}
