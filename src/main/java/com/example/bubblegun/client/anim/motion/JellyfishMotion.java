package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.Track;

import java.util.Set;

/**
 * Geometry and motion of the jellyfish minions, as small fantasy RPG creatures.
 *
 * <p>The bell is a see-through glass dome in three tiers around a glowing inner core, with a face on the front.
 * Under it hangs a frilly skirt with four ruffled flaps, two ribbon-like oral arms in the middle and six long
 * tentacles of three segments each, ending in glowing tips. Three little soap bubbles circle the body. The
 * kamikaze adds its explosive gear ({@link #KAMIKAZE_PARTS}): a strap with a bomb, and a lit fuse on top of the
 * dome with a fizzing spark.
 *
 * <p>It swims like a real jellyfish: the dome contracts quickly (narrower and taller, the skirt and flaps
 * following a moment later), which pushes the body up and draws the tentacles in, then relaxes slowly with a
 * little overshoot while the body sinks back. A wave runs down every tentacle and oral arm. A sting flicks the
 * tentacles out and they wobble back; moving leans the body into the travel direction; the fuse spark flickers.
 */
public final class JellyfishMotion {

    /** What the motion depends on. */
    public record Input(float time, float stingFlare, float moving) {
    }

    public static final int TENTACLES = 6;
    public static final int SEGMENTS = 3;
    private static final int ORAL_ARMS = 2;
    private static final int ARM_SEGMENTS = 2;
    private static final int FLAPS = 4;
    private static final int ORBIT_BUBBLES = 3;
    /** Model y of the dome's bottom (24 is the ground). */
    private static final float DOME_BOTTOM_Y = 11.0f;
    private static final int SEGMENT_LENGTH = 4;
    private static final int ARM_LENGTH = 5;
    private static final float TENTACLE_RING_RADIUS = 3.5f;
    private static final float FLAP_RADIUS = 5.6f;

    /** The model; texture 64x64 painted by {@code tools/generate_textures.py}. */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();
    /** Parts only the kamikaze wears. */
    public static final Set<String> KAMIKAZE_PARTS = Set.of("belt", "fuse");

    /** Ticks of one swimming stroke (the renderer times its jet of bubbles by it). */
    public static final float PULSE_TICKS = 26.0f;
    private static final float WAVE_SPEED = 0.22f;
    private static final float WAVE_STRENGTH = 0.22f;
    /** How much later each next segment follows the wave, in radians of its phase. */
    private static final float WAVE_LAG = 0.9f;
    private static final float REST_SPREAD = 0.12f;
    private static final float STING_SPREAD = 0.9f;
    private static final float MOVE_LEAN = 0.3f;
    private static final float FLAP_REST = 0.25f;
    private static final float ORBIT_RADIUS = 8.5f;
    private static final float ORBIT_SPEED = 0.05f;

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
            .channel("core", Channel.SCALE_Y, k -> k.key(0, 1.0f).key(6, 1.15f).key(16, 0.94f)
                    .key(PULSE_TICKS, 1.0f))
            .channel("body", Channel.Y, k -> k.key(0, 0.4f).key(7, -1.0f, Ease.SINE_OUT).key(PULSE_TICKS, 0.4f))
            .build();
    /** Tentacles and flaps drawn in during the contraction and trailing out after it, over one stroke. */
    private static final Track PULL = Track.builder().key(0, 0.0f).key(5, -0.16f, Ease.CUBIC_OUT).key(12, 0.1f)
            .key(PULSE_TICKS, 0.0f).build();
    /** Tentacle flick over a sting (0 = the sting, 1 = over): out at once, back with a wobble. */
    private static final Track STING = Track.builder().key(0, 0.0f).key(0.1f, 1.0f, Ease.BACK_OUT).key(0.35f, 0.12f)
            .key(0.5f, 0.32f).key(0.7f, 0.04f).key(1.0f, 0.0f).build();

    private static final int BODY = RIG.part("body");
    private static final int SPARK = RIG.part("spark");
    private static final int FUSE = RIG.part("fuse");
    private static final int[][] SEGMENT_PARTS = new int[TENTACLES][SEGMENTS];
    private static final int[][] ARM_PARTS = new int[ORAL_ARMS][ARM_SEGMENTS];
    private static final int[] FLAP_PARTS = new int[FLAPS];
    private static final int[] BUBBLE_PARTS = new int[ORBIT_BUBBLES];

    static {
        for (int i = 0; i < TENTACLES; i++) {
            for (int k = 0; k < SEGMENTS; k++) {
                SEGMENT_PARTS[i][k] = RIG.part(segmentName(i, k));
            }
        }
        for (int i = 0; i < ORAL_ARMS; i++) {
            for (int k = 0; k < ARM_SEGMENTS; k++) {
                ARM_PARTS[i][k] = RIG.part("arm_" + i + "_" + k);
            }
        }
        for (int i = 0; i < FLAPS; i++) {
            FLAP_PARTS[i] = RIG.part("flap_" + i);
        }
        for (int i = 0; i < ORBIT_BUBBLES; i++) {
            BUBBLE_PARTS[i] = RIG.part("bubble_" + i);
        }
    }

    private JellyfishMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(Input input, Pose out) {
        out.reset();
        float time = input.time();
        PULSE.apply(out, time);
        float stroke = time % PULSE_TICKS;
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
                float phase = time * WAVE_SPEED + i * 1.3f - k * WAVE_LAG;
                float wave = WAVE_STRENGTH * (1.0f + 0.5f * moving) * (float) Math.sin(phase);
                float bend = (k == 0 ? spread : spread * 0.3f) + wave * (0.6f + 0.4f * k);
                // Tilting the lower end outwards: pitch moves it along z, roll along -x.
                out.set(SEGMENT_PARTS[i][k], Channel.PITCH, sin * bend);
                out.set(SEGMENT_PARTS[i][k], Channel.ROLL, -cos * bend);
            }
        }
        // The oral arms sway slower and more softly, like ribbons.
        for (int i = 0; i < ORAL_ARMS; i++) {
            for (int k = 0; k < ARM_SEGMENTS; k++) {
                float phase = time * WAVE_SPEED * 0.6f + i * 2.4f - k * 1.1f;
                out.set(ARM_PARTS[i][k], Channel.ROLL, 0.18f * (float) Math.sin(phase) * (1.0f + k));
                out.set(ARM_PARTS[i][k], Channel.PITCH, 0.12f * (float) Math.cos(phase * 0.8f) + 0.2f * moving * k);
            }
        }
        // Flaps ruffle out with the stroke, a little later than the dome.
        for (int i = 0; i < FLAPS; i++) {
            out.set(FLAP_PARTS[i], Channel.YAW, (float) (i * Math.PI / 2.0));
            float ruffle = 0.08f * (float) Math.sin(time * 0.3f + i * 1.7f);
            out.set(FLAP_PARTS[i], Channel.PITCH, -(FLAP_REST - pull * 1.6f + ruffle + 0.5f * sting));
        }
        // Little bubbles circle the body, bobbing at different heights.
        for (int i = 0; i < ORBIT_BUBBLES; i++) {
            double angle = time * ORBIT_SPEED * (1.0 + 0.25 * i) + i * 2.0 * Math.PI / ORBIT_BUBBLES;
            out.set(BUBBLE_PARTS[i], Channel.X, (float) (Math.cos(angle) * ORBIT_RADIUS));
            out.set(BUBBLE_PARTS[i], Channel.Z, (float) (Math.sin(angle) * ORBIT_RADIUS));
            out.set(BUBBLE_PARTS[i], Channel.Y, (float) Math.sin(time * 0.09f + i * 2.1f) * 2.0f);
            float wobble = 1.0f + 0.12f * (float) Math.sin(time * 0.4f + i);
            out.set(BUBBLE_PARTS[i], Channel.SCALE_X, wobble);
            out.set(BUBBLE_PARTS[i], Channel.SCALE_Y, 2.0f - wobble);
            out.set(BUBBLE_PARTS[i], Channel.SCALE_Z, wobble);
        }
        // The kamikaze's fuse sways, and its spark fizzes and flickers.
        out.set(FUSE, Channel.ROLL, 0.15f * (float) Math.sin(time * 0.35f));
        out.set(FUSE, Channel.PITCH, 0.1f * (float) Math.cos(time * 0.27f));
        float fizz = 1.0f + 0.25f * (float) (Math.sin(time * 2.3f) * Math.sin(time * 3.7f + 1.0));
        out.set(SPARK, Channel.SCALE_X, fizz);
        out.set(SPARK, Channel.SCALE_Y, fizz);
        out.set(SPARK, Channel.SCALE_Z, fizz);
        out.set(SPARK, Channel.YAW, time * 0.6f);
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
                // Dome: a wide lower tier with the face, a middle tier and a rounded cap, around a glowing core.
                .part("dome", "body", 0.0f, DOME_BOTTOM_Y, 0.0f, RigSpec.box(0, 0, -5, -4, -5, 10, 4, 10))
                .part("middle", "dome", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 14, -4, -7, -4, 8, 3, 8))
                .part("cap", "dome", 0.0f, 0.0f, 0.0f, RigSpec.box(32, 14, -3, -9, -3, 6, 2, 6))
                .part("core", "dome", 0.0f, -3.5f, 0.0f, RigSpec.box(40, 0, -2, -2, -2, 4, 3, 4))
                .part("skirt", "body", 0.0f, DOME_BOTTOM_Y, 0.0f, RigSpec.box(0, 25, -6, 0, -6, 12, 1, 12))
                // Bomb belt (kamikaze only): a strap round the tentacles and a bomb on the front.
                .part("belt", "body", 0.0f, DOME_BOTTOM_Y + 1.5f, 0.0f, RigSpec.box(0, 38, -6, 0, -6, 12, 2, 12))
                .part("bomb", "belt", 0.0f, 0.0f, 0.0f, RigSpec.box(48, 38, -2, -1, -8, 4, 4, 2))
                // Lit fuse on top of the dome (kamikaze only).
                .part("fuse", "cap", 0.0f, -9.0f, 0.0f, RigSpec.box(18, 52, -0.5f, -3, -0.5f, 1, 3, 1))
                .part("spark", "fuse", 0.0f, -3.0f, 0.0f, RigSpec.box(22, 52, -1, -1, -1, 2, 2, 2));
        for (int i = 0; i < FLAPS; i++) {
            double angle = i * Math.PI / 2.0;
            spec.part("flap_" + i, "skirt", (float) (-Math.sin(angle) * FLAP_RADIUS), 1.0f,
                    (float) (-Math.cos(angle) * FLAP_RADIUS), RigSpec.box(0, 52, -2, 0, -0.5f, 4, 2, 1));
        }
        for (int i = 0; i < TENTACLES; i++) {
            float angle = tentacleAngle(i);
            spec.part(segmentName(i, 0), "body", (float) Math.cos(angle) * TENTACLE_RING_RADIUS,
                    DOME_BOTTOM_Y + 1.0f, (float) Math.sin(angle) * TENTACLE_RING_RADIUS, segmentBox(56, 0));
            spec.part(segmentName(i, 1), segmentName(i, 0), 0.0f, SEGMENT_LENGTH, 0.0f, segmentBox(60, 0));
            spec.part(segmentName(i, 2), segmentName(i, 1), 0.0f, SEGMENT_LENGTH, 0.0f, segmentBox(56, 5),
                    RigSpec.box(56, 10, -1, SEGMENT_LENGTH, -1, 2, 2, 2));
        }
        for (int i = 0; i < ORAL_ARMS; i++) {
            spec.part("arm_" + i + "_0", "body", i == 0 ? -1.0f : 1.0f, DOME_BOTTOM_Y + 1.0f, 0.0f,
                    RigSpec.box(48 + 8 * i, 44, -1, 0, -1, 2, ARM_LENGTH, 2));
            spec.part("arm_" + i + "_1", "arm_" + i + "_0", 0.0f, ARM_LENGTH, 0.0f,
                    RigSpec.box(48 + 8 * i, 44, -1, 0, -1, 2, ARM_LENGTH, 2));
        }
        for (int i = 0; i < ORBIT_BUBBLES; i++) {
            spec.part("bubble_" + i, "body", 0.0f, DOME_BOTTOM_Y - 4.0f, 0.0f,
                    RigSpec.box(10, 52, -1, -1, -1, 2, 2, 2));
        }
        return spec.build();
    }

    private static RigSpec.Cuboid segmentBox(int u, int v) {
        return RigSpec.box(u, v, -0.5f, 0, -0.5f, 1, SEGMENT_LENGTH, 1);
    }
}
