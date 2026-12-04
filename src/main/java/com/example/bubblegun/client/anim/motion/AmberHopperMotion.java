package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Amber Hopper: a squat frog-shaped blob of see-through amber jelly with a fizzing core, bulging eyes and
 * strong back legs. Idle it breathes and its throat pulses; every take-off it crouches and stretches long with
 * its legs kicking out; it bites with a forward lunge; dying, it swells and bursts.
 *
 * <p>The core is the body's first box, so it is drawn before the see-through jelly around it and shows through.
 */
public final class AmberHopperMotion {

    private static final float BACK_LEG_FOLD = -0.55f;
    private static final float FRONT_LEG_LEAN = 0.2f;

    /** The model (texture 64x32). */
    public static final RigSpec SPEC = RigSpec.builder(64, 32)
            .part("body", null, 0.0f, 20.0f, 0.0f, RigSpec.box(36, 0, -2, -3.5f, -2, 4, 3, 4),
                    RigSpec.box(0, 0, -3.5f, -4.5f, -3.5f, 7, 5, 7))
            .part("eye_left", "body", 2.0f, -4.5f, -2.0f, RigSpec.box(28, 0, -1, -1.5f, -1, 2, 2, 2))
            .part("eye_right", "body", -2.0f, -4.5f, -2.0f, RigSpec.box(28, 0, -1, -1.5f, -1, 2, 2, 2))
            .part("leg_back_left", "body", 3.0f, 0.0f, 2.0f, RigSpec.box(0, 12, -1, 0, -1.5f, 2, 4, 3))
            .part("leg_back_right", "body", -3.0f, 0.0f, 2.0f, RigSpec.box(0, 12, -1, 0, -1.5f, 2, 4, 3))
            .part("leg_front_left", "body", 2.5f, 0.0f, -2.5f, RigSpec.box(10, 12, -0.5f, 0, -0.5f, 1, 4, 1))
            .part("leg_front_right", "body", -2.5f, 0.0f, -2.5f, RigSpec.box(10, 12, -0.5f, 0, -0.5f, 1, 4, 1))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int EYE_LEFT = RIG.part("eye_left");
    private static final int EYE_RIGHT = RIG.part("eye_right");
    private static final int LEG_BACK_LEFT = RIG.part("leg_back_left");
    private static final int LEG_BACK_RIGHT = RIG.part("leg_back_right");
    private static final int LEG_FRONT_LEFT = RIG.part("leg_front_left");
    private static final int LEG_FRONT_RIGHT = RIG.part("leg_front_right");

    private AmberHopperMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float bite = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        float size = CreatureMotions.deathSize(input.death());
        // A take-off (special 1..0): a crouch, then a long stretch that settles back.
        float hop = input.special();
        float stretch = hop > 0.0f ? CreatureMotions.sin((float) Math.PI * (1.0f - hop)) : 0.0f;
        float crouch = hop > 0.75f ? (hop - 0.75f) * 4.0f : 0.0f;

        float breathe = 0.04f * CreatureMotions.sin(t * 0.15f);
        CreatureMotions.squash(out, BODY, size, breathe + 0.35f * stretch - 0.25f * crouch
                - 0.1f * Math.max(0.0f, bite));
        out.set(BODY, Channel.PITCH, -0.35f * stretch + 0.2f * Math.max(0.0f, bite));
        out.set(BODY, Channel.Z, -2.0f * Math.max(0.0f, bite));
        out.set(BODY, Channel.ROLL, 0.3f * flinch);
        float blink = CreatureMotions.sin(t * 0.07f) > 0.97f ? 0.2f : 1.0f;
        out.set(EYE_LEFT, Channel.SCALE_Y, blink);
        out.set(EYE_RIGHT, Channel.SCALE_Y, blink);

        // At rest the back legs fold forward under the body like a sitting frog's; a hop kicks them out behind.
        float backLegs = BACK_LEG_FOLD + 1.7f * stretch - 0.3f * crouch;
        out.set(LEG_BACK_LEFT, Channel.PITCH, backLegs);
        out.set(LEG_BACK_RIGHT, Channel.PITCH, backLegs);
        out.set(LEG_BACK_LEFT, Channel.ROLL, -0.25f);
        out.set(LEG_BACK_RIGHT, Channel.ROLL, 0.25f);
        out.set(LEG_FRONT_LEFT, Channel.PITCH, FRONT_LEG_LEAN - 0.8f * stretch);
        out.set(LEG_FRONT_RIGHT, Channel.PITCH, FRONT_LEG_LEAN - 0.8f * stretch);
    }
}
