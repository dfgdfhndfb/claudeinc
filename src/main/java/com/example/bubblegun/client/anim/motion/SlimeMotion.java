package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.Track;

/**
 * Geometry and motion of the soap slime: a see-through rounded jelly mound around a denser core.
 *
 * <p>Moving, it hops: squashed on the ground, it stretches tall as it springs up, rounds out in the air, falls
 * faster and faster and splats flat on landing. Leaping at a target it stretches much further and lands with a
 * bigger splat. At rest it breathes slowly. The width always bulges against the height, so the jelly keeps its
 * volume, and the core lags a moment behind the shell, like something heavier inside a wobbly jelly. The soap
 * droplet on its head flops after every squash, and little bubbles keep rising inside.
 */
public final class SlimeMotion {

    /**
     * What the motion depends on.
     *
     * @param hopPhase   distance walked (the limb angle), which drives the hop cycle
     * @param moving     how fast it walks, 0..1 (the limb distance)
     * @param leap       leap animation left, 1 right when leaping and 0 when over
     * @param yawDegrees how far the head turns from the body
     */
    public record Input(float time, float hopPhase, float moving, float leap, float yawDegrees) {
    }

    /**
     * The model (texture 64x32 painted by {@code tools/generate_textures.py}): a rounded soap mound (a core cube
     * with bulges on every side and a domed top, so it reads as round), the face on the front bulge, a curled
     * soap droplet on top, and inside a denser glowing core with two little bubbles rising through it.
     */
    public static final RigSpec SPEC = RigSpec.builder(64, 32)
            .part("body", null, 0.0f, 24.0f, 0.0f, RigSpec.box(0, 0, -4, -7, -4, 8, 7, 8))
            .part("bulge_x", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 15, -5, -6, -3, 10, 5, 6))
            .part("bulge_z", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(32, 16, -3, -6, -5, 6, 5, 10))
            .part("top", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(32, 0, -3, -9, -3, 6, 2, 6))
            .part("knot", "top", 0.0f, -9.0f, 0.0f, RigSpec.box(48, 8, -1, -2, -1, 2, 2, 2))
            .part("knot_tip", "knot", 0.0f, -2.0f, 0.0f, RigSpec.box(56, 8, 0, -1, -1, 1, 1, 1))
            .part("core", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(32, 8, -2, -6, -2, 4, 4, 4))
            .part("bubble_a", "body", -1.0f, -2.5f, 0.5f, RigSpec.box(56, 10, -0.5f, -0.5f, -0.5f, 1, 1, 1))
            .part("bubble_b", "body", 1.0f, -2.5f, -0.5f, RigSpec.box(56, 10, -0.5f, -0.5f, -0.5f, 1, 1, 1))
            .build();
    public static final Rig RIG = SPEC.rig();

    /** Hop cycles per unit of limb angle: about two hops a second at full walking speed. */
    private static final float HOPS_PER_STEP = 0.1f;
    /**
     * The core takes the average shape the shell had over a short window (in hop cycles and in ticks), so it
     * lags behind and moves more softly; it follows that average this much (1 = fully).
     */
    private static final int CORE_SAMPLES = 4;
    private static final float CORE_WINDOW_CYCLES = 0.2f;
    private static final float CORE_WINDOW_TICKS = 2.0f;
    private static final float CORE_FOLLOW = 0.85f;
    private static final float TURN_FOLLOW = 0.3f;

    /** Height over one hop (0 = squashed on the ground just before take-off). */
    private static final Track HOP_HEIGHT = Track.builder().key(0, 0.8f).key(0.18f, 1.2f).key(0.5f, 1.02f)
            .key(0.82f, 0.94f).key(1.0f, 0.8f, Ease.QUAD_IN).build();
    /** Lift over one hop in model pixels (negative is up): up decelerating, down accelerating. */
    private static final Track HOP_LIFT = Track.builder().key(0, 0.0f).key(0.15f, 0.0f)
            .key(0.48f, -3.0f, Ease.QUAD_OUT).key(0.82f, 0.0f, Ease.QUAD_IN).key(1.0f, 0.0f).build();
    /** Height over a leap (0 = the jump, 1 = over): big stretch, splat on landing, settle. */
    private static final Track LEAP_HEIGHT = Track.builder().key(0, 1.0f).key(0.12f, 1.45f, Ease.SINE_OUT)
            .key(0.5f, 1.12f).key(0.8f, 0.76f, Ease.QUAD_IN).key(0.9f, 1.06f).key(1.0f, 1.0f).build();

    private static final int BODY = RIG.part("body");
    private static final int CORE = RIG.part("core");
    private static final int KNOT = RIG.part("knot");
    private static final int KNOT_TIP = RIG.part("knot_tip");
    private static final int[] BUBBLES = {RIG.part("bubble_a"), RIG.part("bubble_b")};
    /** Inner bubbles rise through the core in this many ticks, then start again at the bottom. */
    private static final float BUBBLE_RISE_TICKS = 40.0f;
    private static final float BUBBLE_RISE = 4.0f;

    private SlimeMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(Input input, Pose out) {
        out.reset();
        float walking = Math.max(0.0f, Math.min(1.0f, input.moving() * 3.0f));
        float cycle = fraction(input.hopPhase() * HOPS_PER_STEP);
        float leapProgress = 1.0f - Math.max(0.0f, Math.min(1.0f, input.leap()));

        float height = height(input.time(), cycle, walking, leapProgress);
        float lagged = 0.0f;
        for (int i = 1; i <= CORE_SAMPLES; i++) {
            float back = i / (float) CORE_SAMPLES;
            lagged += height(input.time() - back * CORE_WINDOW_TICKS, fraction(cycle - back * CORE_WINDOW_CYCLES),
                    walking, leapProgress);
        }
        lagged /= CORE_SAMPLES;
        setSize(out, BODY, height);
        out.set(BODY, Channel.Y, HOP_LIFT.sample(cycle) * walking);
        out.set(BODY, Channel.YAW, (float) Math.toRadians(input.yawDegrees()) * TURN_FOLLOW);
        // The core lags behind: relative to the shell it keeps the average shape of a moment ago.
        setSize(out, CORE, 1.0f + (lagged / height - 1.0f) * CORE_FOLLOW);
        // The droplet on top lags behind the squash and stretch and flops about.
        float flop = (lagged - height) * 2.2f;
        out.set(KNOT, Channel.PITCH, flop + 0.06f * (float) Math.sin(input.time() * 0.21f));
        out.set(KNOT, Channel.ROLL, 0.1f * (float) Math.sin(input.time() * 0.13f) - 0.4f * flop);
        out.set(KNOT_TIP, Channel.ROLL, 0.25f + 0.15f * (float) Math.sin(input.time() * 0.17f + 1.0f));
        // Two little bubbles rise through the core, swelling as they go, and start again.
        for (int i = 0; i < BUBBLES.length; i++) {
            float rise = fraction((input.time() + i * BUBBLE_RISE_TICKS * 0.5f) / BUBBLE_RISE_TICKS);
            out.set(BUBBLES[i], Channel.Y, -BUBBLE_RISE * Ease.SINE_IN.apply(rise));
            out.set(BUBBLES[i], Channel.X, 0.4f * (float) Math.sin(input.time() * 0.2f + i * 3.0f));
            float size = rise < 0.9f ? 0.5f + 0.6f * rise : (1.0f - rise) * 10.0f * 1.04f;
            out.set(BUBBLES[i], Channel.SCALE_X, size);
            out.set(BUBBLES[i], Channel.SCALE_Y, size);
            out.set(BUBBLES[i], Channel.SCALE_Z, size);
        }
    }

    private static float height(float time, float cycle, float walking, float leapProgress) {
        float breathing = 1.0f + 0.03f * (float) Math.sin(time * 0.15f) + 0.012f * (float) Math.sin(time * 0.41f);
        float hop = breathing + (HOP_HEIGHT.sample(cycle) - breathing) * walking;
        return hop * LEAP_HEIGHT.sample(leapProgress);
    }

    /** Height as given, width and depth bulging the other way to keep the volume. */
    private static void setSize(Pose pose, int part, float height) {
        float width = 1.0f / (float) Math.sqrt(height);
        pose.set(part, Channel.SCALE_Y, height);
        pose.set(part, Channel.SCALE_X, width);
        pose.set(part, Channel.SCALE_Z, width);
    }

    private static float fraction(float value) {
        return value - (float) Math.floor(value);
    }
}
