package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.Track;

/**
 * The Soap Dancer (Rainbow Marionette): a slender little figure of soap film with a bubble head, a pearl mask and
 * long two-jointed arms and legs. It floats on tiptoe swaying gracefully, arms flowing behind; moving, it leans
 * into a glide with one leg stretched back; it strikes with quick alternating palm and kick blows; its dodge is a
 * snap sidestep with a twirl; dying, it pirouettes and dissolves.
 */
public final class SoapDancerMotion {

    /** A twirl over the dodge (special 1..0 as progress 0..1), with a little overshoot. */
    private static final Track TWIRL = Track.builder().key(0, 0.0f).key(0.7f, 1.05f, Ease.QUAD_OUT)
            .key(1.0f, 1.0f).build();

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = RigSpec.builder(64, 64)
            .part("body", null, 0.0f, 12.0f, 0.0f, RigSpec.box(0, 0, -2, -6, -1.5f, 4, 6, 3))
            .part("head", "body", 0.0f, -6.0f, 0.0f, RigSpec.box(14, 0, -2.5f, -5, -2.5f, 5, 5, 5))
            .part("mask", "head", 0.0f, -2.5f, -2.5f, RigSpec.box(34, 0, -2, -1.5f, -0.5f, 4, 3, 1))
            .part("arm_left", "body", 2.0f, -5.5f, 0.0f, RigSpec.box(0, 9, 0, 0, -0.5f, 1, 7, 1))
            .part("forearm_left", "arm_left", 0.5f, 7.0f, 0.0f, RigSpec.box(4, 9, -0.5f, 0, -0.5f, 1, 6, 1))
            .part("arm_right", "body", -2.0f, -5.5f, 0.0f, RigSpec.box(8, 9, -1, 0, -0.5f, 1, 7, 1))
            .part("forearm_right", "arm_right", -0.5f, 7.0f, 0.0f, RigSpec.box(12, 9, -0.5f, 0, -0.5f, 1, 6, 1))
            .part("leg_left", "body", 1.0f, 0.0f, 0.0f, RigSpec.box(16, 10, -0.5f, 0, -0.5f, 1, 7, 1))
            .part("shin_left", "leg_left", 0.0f, 7.0f, 0.0f, RigSpec.box(20, 10, -0.5f, 0, -0.5f, 1, 5, 1))
            .part("leg_right", "body", -1.0f, 0.0f, 0.0f, RigSpec.box(24, 10, -0.5f, 0, -0.5f, 1, 7, 1))
            .part("shin_right", "leg_right", 0.0f, 7.0f, 0.0f, RigSpec.box(28, 10, -0.5f, 0, -0.5f, 1, 5, 1))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int HEAD = RIG.part("head");
    private static final int ARM_LEFT = RIG.part("arm_left");
    private static final int FOREARM_LEFT = RIG.part("forearm_left");
    private static final int ARM_RIGHT = RIG.part("arm_right");
    private static final int FOREARM_RIGHT = RIG.part("forearm_right");
    private static final int LEG_LEFT = RIG.part("leg_left");
    private static final int SHIN_LEFT = RIG.part("shin_left");
    private static final int LEG_RIGHT = RIG.part("leg_right");
    private static final int SHIN_RIGHT = RIG.part("shin_right");

    private SoapDancerMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float glide = Math.min(1.0f, input.limbDistance() * 1.5f);
        float strike = CreatureMotions.strike(input.attack());
        boolean kick = ((int) (t / 7.0f)) % 2 == 0;
        float twirl = input.special() > 0.0f ? TWIRL.sample(1.0f - input.special()) : 0.0f;
        float dodge = input.special() > 0.0f ? CreatureMotions.sin((float) Math.PI * (1.0f - input.special())) : 0.0f;
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.3f) / 0.7f);

        float sway = CreatureMotions.sin(t * 0.08f);
        out.set(BODY, Channel.Y, -1.5f + 0.8f * CreatureMotions.sin(t * 0.11f));
        out.set(BODY, Channel.X, 3.0f * dodge);
        out.set(BODY, Channel.ROLL, 0.08f * sway + 0.3f * flinch - 0.35f * dodge);
        out.set(BODY, Channel.PITCH, 0.3f * glide + 0.15f * Math.max(0.0f, strike));
        out.set(BODY, Channel.YAW, (float) Math.PI * 2.0f * (twirl + 2.0f * death * death));
        CreatureMotions.scale(out, BODY, size);
        out.set(HEAD, Channel.ROLL, -0.12f * sway);
        out.set(HEAD, Channel.YAW, (float) Math.toRadians(input.headYaw()) * 0.4f);

        // Arms flow like ribbons: the forearm trails the upper arm.
        float flow = CreatureMotions.sin(t * 0.08f - 0.6f);
        float palm = kick ? 0.0f : Math.max(0.0f, strike);
        out.set(ARM_LEFT, Channel.ROLL, -0.9f - 0.3f * sway + 0.6f * glide);
        out.set(ARM_RIGHT, Channel.ROLL, 0.9f - 0.3f * sway - 0.6f * glide);
        out.set(ARM_LEFT, Channel.PITCH, 0.4f * glide - 1.6f * palm);
        out.set(ARM_RIGHT, Channel.PITCH, 0.4f * glide + 0.3f * palm);
        out.set(FOREARM_LEFT, Channel.ROLL, -0.4f * flow);
        out.set(FOREARM_RIGHT, Channel.ROLL, 0.4f * flow);
        out.set(FOREARM_LEFT, Channel.PITCH, -0.5f + 0.5f * palm);
        out.set(FOREARM_RIGHT, Channel.PITCH, -0.5f);

        // On tiptoe: one leg points down, the other bends; gliding stretches it behind; a kick swings it forward.
        float kickSwing = kick ? Math.max(0.0f, strike) : 0.0f;
        out.set(LEG_LEFT, Channel.PITCH, 0.1f * sway - 1.5f * kickSwing);
        out.set(SHIN_LEFT, Channel.PITCH, 0.2f + 0.4f * kickSwing);
        out.set(LEG_RIGHT, Channel.PITCH, -0.5f + 1.0f * glide - 0.1f * sway);
        out.set(SHIN_RIGHT, Channel.PITCH, 1.1f - 0.6f * glide);
    }
}
