package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.Track;

/**
 * Geometry and motion of the jellyfish minions: a rounded see-through dome in three tiers, a frilly skirt, an
 * optional bomb belt and six tentacles of three segments each, all on a {@code body} part that bobs and leans.
 *
 * <p>The jellyfish swims like a real one: the dome contracts quickly (narrower and taller, the skirt following a
 * moment later), which pushes the body up and draws the tentacles in, then it relaxes slowly, overshooting a
 * little, while the body sinks back. A wave runs down every tentacle, each segment bending a little more and a
 * little later than the one above it. A sting flicks the tentacles out, and they wobble back. Moving leans the
 * body into the direction of travel.
 */
public final class JellyfishMotion {

    /** What the motion depends on. */
    public record Input(float time, float stingFlare, float moving) {
    }

    public static final int TENTACLES = 6;
    public static final int SEGMENTS = 3;
    /** Model y of the dome's bottom (24 is the ground): the tentacles just reach the ground. */
    private static final float DOME_BOTTOM_Y = 11.0f;
    private static final int SEGMENT_LENGTH = 4;
    private static final float TENTACLE_RING_RADIUS = 3.5f;

    /** The model; texture 64x64 painted by {@code tools/generate_textures.py}. */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final float PULSE_TICKS = 26.0f;
    private static final float WAVE_SPEED = 0.22f;
    private static final float WAVE_STRENGTH = 0.22f;
    /** How much later each next segment follows the wave, in radians of its phase. */
    private static final float WAVE_LAG = 0.9f;
    private static final float REST_SPREAD = 0.12f;
    private static final float STING_SPREAD = 0.9f;
    private static final float MOVE_LEAN = 0.3f;

    /** One swim stroke: fast contraction, slow relaxation with a little overshoot. */
    private static final Clip PULSE = Clip.builder(RIG, PULSE_TICKS).looping()
            .channel("dome", Channel.SCALE_X, k -> k.key(0, 1.0f).key(5, 0.86f, Ease.CUBIC_OUT)
                    .key(13, 1.06f).key(20, 0.99f).key(PULSE_TICKS, 1.0f))
            .channel("dome", Channel.SCALE_Z, k -> k.key(0, 1.0f).key(5, 0.86f, Ease.CUBIC_OUT)
                    .key(13, 1.06f).key(20, 0.99f).key(PULSE_TICKS, 1.0f))
            .channel("dome", Channel.SCALE_Y, k -> k.key(0, 1.0f).key(5, 1.12f, Ease.CUBIC_OUT)
                    .key(13, 0.95f).key(20, 1.01f).key(PULSE_TICKS, 1.0f))
            .channel("skirt", Channel.SCALE_X, k -> k.key(0, 1.0f).key(7, 0.82f, Ease.CUBIC_OUT)
                    .key(15, 1.09f).key(22, 0.99f).key(PULSE_TICKS, 1.0f))
            .channel("skirt", Channel.SCALE_Z, k -> k.key(0, 1.0f).key(7, 0.82f, Ease.CUBIC_OUT)
                    .key(15, 1.09f).key(22, 0.99f).key(PULSE_TICKS, 1.0f))
            .channel("body", Channel.Y, k -> k.key(0, 0.4f).key(7, -1.0f, Ease.SINE_OUT).key(PULSE_TICKS, 0.4f))
            .build();
    /** Tentacles drawn in during the contraction and trailing out after it, over one stroke. */
    private static final Track PULL = Track.builder().key(0, 0.0f).key(5, -0.16f, Ease.CUBIC_OUT).key(12, 0.1f)
            .key(PULSE_TICKS, 0.0f).build();
    /** Tentacle flick over a sting (0 = the sting, 1 = over): out at once, back with a wobble. */
    private static final Track STING = Track.builder().key(0, 0.0f).key(0.1f, 1.0f, Ease.BACK_OUT).key(0.35f, 0.12f)
            .key(0.5f, 0.32f).key(0.7f, 0.04f).key(1.0f, 0.0f).build();

    private static final int BODY = RIG.part("body");
    private static final int[][] SEGMENT_PARTS = new int[TENTACLES][SEGMENTS];

    static {
        for (int i = 0; i < TENTACLES; i++) {
            for (int k = 0; k < SEGMENTS; k++) {
                SEGMENT_PARTS[i][k] = RIG.part(segmentName(i, k));
            }
        }
    }

    private JellyfishMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(Input input, Pose out) {
        out.reset();
        PULSE.apply(out, input.time());
        float stroke = input.time() % PULSE_TICKS;
        float pull = PULL.sample(stroke < 0.0f ? stroke + PULSE_TICKS : stroke);
        float sting = STING.sample(1.0f - clamp01(input.stingFlare()));
        float moving = clamp01(input.moving());
        out.set(BODY, Channel.PITCH, MOVE_LEAN * moving);

        float spread = REST_SPREAD + pull + STING_SPREAD * sting;
        for (int i = 0; i < TENTACLES; i++) {
            float angle = tentacleAngle(i);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            for (int k = 0; k < SEGMENTS; k++) {
                float phase = input.time() * WAVE_SPEED + i * 1.3f - k * WAVE_LAG;
                float wave = WAVE_STRENGTH * (1.0f + 0.5f * moving) * (float) Math.sin(phase);
                float bend = (k == 0 ? spread : spread * 0.3f) + wave * (0.6f + 0.4f * k);
                // Tilting the lower end outwards: pitch moves it along z, roll along -x.
                out.set(SEGMENT_PARTS[i][k], Channel.PITCH, sin * bend);
                out.set(SEGMENT_PARTS[i][k], Channel.ROLL, -cos * bend);
            }
        }
    }

    /** Name of a tentacle segment part (0 is the one on the dome). */
    public static String segmentName(int tentacle, int segment) {
        return "tentacle_" + tentacle + "_" + segment;
    }

    private static float tentacleAngle(int index) {
        return (float) (index * 2.0 * Math.PI / TENTACLES + Math.PI / TENTACLES);
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("body", null, 0.0f, 0.0f, 0.0f)
                // Dome: a wide lower tier with the face, a narrower middle tier and a cap.
                .part("dome", "body", 0.0f, DOME_BOTTOM_Y, 0.0f, RigSpec.box(0, 0, -5, -5, -5, 10, 5, 10))
                .part("middle", "dome", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 15, -4, -7, -4, 8, 2, 8))
                .part("cap", "dome", 0.0f, 0.0f, 0.0f, RigSpec.box(32, 15, -3, -8, -3, 6, 1, 6))
                .part("skirt", "body", 0.0f, DOME_BOTTOM_Y, 0.0f, RigSpec.box(0, 25, -6, 0, -6, 12, 1, 12))
                // Bomb belt (kamikaze only): a strap round the tentacles and a bomb box on the front.
                .part("belt", "body", 0.0f, DOME_BOTTOM_Y + 1.5f, 0.0f, RigSpec.box(0, 38, -6, 0, -6, 12, 2, 12))
                .part("bomb", "belt", 0.0f, 0.0f, 0.0f, RigSpec.box(48, 38, -2, -1, -8, 4, 4, 2));
        for (int i = 0; i < TENTACLES; i++) {
            float angle = tentacleAngle(i);
            spec.part(segmentName(i, 0), "body", (float) Math.cos(angle) * TENTACLE_RING_RADIUS,
                    DOME_BOTTOM_Y + 1.0f, (float) Math.sin(angle) * TENTACLE_RING_RADIUS, segmentBox(48));
            for (int k = 1; k < SEGMENTS; k++) {
                spec.part(segmentName(i, k), segmentName(i, k - 1), 0.0f, SEGMENT_LENGTH, 0.0f,
                        segmentBox(k + 1 == SEGMENTS ? 56 : 52));
            }
        }
        return spec.build();
    }

    private static RigSpec.Cuboid segmentBox(int u) {
        return RigSpec.box(u, 0, -0.5f, 0, -0.5f, 1, SEGMENT_LENGTH, 1);
    }
}
