package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Bubble Crab: a flat little crab whose shell is a cluster of joined soap bubbles (a big one with crystals
 * inside and two small ones), with eyes on stalks, two pincers and three legs a side. Walking, it turns sideways and scuttles with its legs rippling; idle, it snips its pincers and its
 * eyes look around; it pinches with a lunge of one claw; dying, it flips over and its bubbles pop.
 */
public final class BubbleCrabMotion {

    private static final int LEGS_PER_SIDE = 3;
    private static final float LEG_DROOP = 0.9f;

    /** The model (texture 64x32). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int BUBBLE = RIG.part("bubble");
    private static final int[] SMALL_BUBBLES = {RIG.part("bubble_small_0"), RIG.part("bubble_small_1")};
    private static final int EYE_LEFT = RIG.part("eye_left");
    private static final int EYE_RIGHT = RIG.part("eye_right");
    private static final int CLAW_LEFT = RIG.part("claw_left");
    private static final int CLAW_RIGHT = RIG.part("claw_right");
    private static final int PINCER_LEFT = RIG.part("pincer_left");
    private static final int PINCER_RIGHT = RIG.part("pincer_right");
    private static final int[] LEFT_LEGS = new int[LEGS_PER_SIDE];
    private static final int[] RIGHT_LEGS = new int[LEGS_PER_SIDE];

    static {
        for (int i = 0; i < LEGS_PER_SIDE; i++) {
            LEFT_LEGS[i] = RIG.part("leg_left_" + i);
            RIGHT_LEGS[i] = RIG.part("leg_right_" + i);
        }
    }

    private BubbleCrabMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float walk = Math.min(1.0f, input.limbDistance() * 1.5f);
        float phase = input.limbAngle() * 1.6f;
        float pinch = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float flip = Math.min(1.0f, death * 2.5f);
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.5f) / 0.5f);

        out.set(BODY, Channel.YAW, walk * (float) Math.PI * 0.45f);
        out.set(BODY, Channel.ROLL, 0.2f * flinch + (float) Math.PI * flip);
        out.set(BODY, Channel.Y, -Math.abs(CreatureMotions.sin(phase)) * 0.5f * walk - 2.5f * flip);
        CreatureMotions.scale(out, BODY, size);
        float bubblePop = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f + 0.4f * death - 2.0f * Math.max(0.0f, death - 0.3f));
        CreatureMotions.squash(out, BUBBLE, bubblePop, 0.04f * CreatureMotions.sin(t * 0.15f));
        for (int i = 0; i < SMALL_BUBBLES.length; i++) {
            CreatureMotions.squash(out, SMALL_BUBBLES[i], bubblePop, 0.06f * CreatureMotions.sin(t * 0.2f + i * 1.9f));
        }

        float look = CreatureMotions.sin(t * 0.05f);
        out.set(EYE_LEFT, Channel.ROLL, 0.15f + 0.2f * look);
        out.set(EYE_RIGHT, Channel.ROLL, -0.15f + 0.2f * look);
        out.set(EYE_LEFT, Channel.PITCH, -0.1f * flinch);
        out.set(EYE_RIGHT, Channel.PITCH, -0.1f * flinch);

        float snip = Math.max(0.0f, CreatureMotions.sin(t * 0.35f)) * (1.0f - walk) * 0.35f;
        out.set(CLAW_LEFT, Channel.PITCH, -0.25f - 0.9f * Math.max(0.0f, pinch) + 0.15f * walk);
        out.set(CLAW_LEFT, Channel.YAW, -0.3f);
        out.set(CLAW_RIGHT, Channel.YAW, 0.3f);
        out.set(CLAW_RIGHT, Channel.PITCH, -0.25f + 0.1f * CreatureMotions.sin(t * 0.1f));
        out.set(PINCER_LEFT, Channel.PITCH, 0.6f * Math.max(0.0f, -pinch) * 2.0f + snip);
        out.set(PINCER_RIGHT, Channel.PITCH, snip * 0.8f);

        for (int i = 0; i < LEGS_PER_SIDE; i++) {
            float ripple = CreatureMotions.sin(phase + i * 2.1f) * 0.35f * walk;
            float lift = Math.max(0.0f, CreatureMotions.cos(phase + i * 2.1f)) * 0.3f * walk;
            float wiggle = flip * 0.4f * CreatureMotions.sin(t * 0.9f + i);
            out.set(LEFT_LEGS[i], Channel.ROLL, LEG_DROOP - lift + wiggle);
            out.set(LEFT_LEGS[i], Channel.YAW, ripple);
            out.set(RIGHT_LEGS[i], Channel.ROLL, -LEG_DROOP + lift - wiggle);
            out.set(RIGHT_LEGS[i], Channel.YAW, -ripple);
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 32)
                .part("body", null, 0.0f, 19.0f, 0.0f, RigSpec.box(0, 0, -4, -2, -3, 8, 4, 6))
                .part("bubble", "body", 0.0f, -2.0f, 0.5f, RigSpec.box(28, 0, -3, -5, -2.5f, 6, 5, 5))
                .part("bubble_small_0", "body", -3.2f, -2.0f, 1.5f, RigSpec.box(32, 12, -1.5f, -3, -1.5f, 3, 3, 3))
                .part("bubble_small_1", "body", 3.0f, -2.0f, 2.2f, RigSpec.box(32, 12, -1.5f, -3, -1.5f, 3, 3, 3))
                .part("eye_left", "body", 2.0f, -2.0f, -2.5f, RigSpec.box(50, 0, -0.5f, -3, -0.5f, 1, 3, 1))
                .part("eye_right", "body", -2.0f, -2.0f, -2.5f, RigSpec.box(50, 0, -0.5f, -3, -0.5f, 1, 3, 1))
                .part("claw_left", "body", 4.0f, 0.0f, -2.0f, RigSpec.box(0, 10, 0, -1, -3, 3, 2, 3))
                .part("pincer_left", "claw_left", 1.5f, 1.0f, -3.0f, RigSpec.box(12, 10, -1, -1, -2, 2, 1, 2))
                .part("claw_right", "body", -4.0f, 0.0f, -2.0f, RigSpec.box(0, 10, -3, -1, -3, 3, 2, 3))
                .part("pincer_right", "claw_right", -1.5f, 1.0f, -3.0f, RigSpec.box(12, 10, -1, -1, -2, 2, 1, 2));
        for (int i = 0; i < LEGS_PER_SIDE; i++) {
            float z = -0.5f + 1.5f * i;
            spec.part("leg_left_" + i, "body", 4.0f, 1.0f, z, RigSpec.box(20, 10, 0, -0.5f, -0.5f, 4, 1, 1));
            spec.part("leg_right_" + i, "body", -4.0f, 1.0f, z, RigSpec.box(20, 10, -4, -0.5f, -0.5f, 4, 1, 1));
        }
        return spec.build();
    }
}
