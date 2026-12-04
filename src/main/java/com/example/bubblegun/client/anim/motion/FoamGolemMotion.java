package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Foam Golem: a hulking heap of packed foam with long heavy arms, stumpy legs, a crown of fresh froth on its
 * shoulders and a dense glowing core in its chest. It lumbers with its arms swinging like an iron golem; to
 * attack it raises both fists high and brings them crashing down; dying, it slumps and melts into the ground.
 */
public final class FoamGolemMotion {

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = RigSpec.builder(64, 64)
            .part("torso", null, 0.0f, 10.0f, 0.0f, RigSpec.box(0, 0, -6, -6, -4, 12, 10, 8),
                    RigSpec.box(32, 34, -1.5f, -3, -4.5f, 3, 3, 1))
            .part("froth", "torso", 0.0f, -6.0f, 0.0f, RigSpec.box(0, 34, -5, -2, -3, 10, 3, 6))
            .part("head", "torso", 0.0f, -6.0f, -1.0f, RigSpec.box(40, 0, -3, -5, -3, 6, 5, 6))
            .part("arm_left", "torso", 6.0f, -4.0f, 0.0f, RigSpec.box(0, 18, 0, -1, -2, 4, 12, 4))
            .part("arm_right", "torso", -6.0f, -4.0f, 0.0f, RigSpec.box(16, 18, -4, -1, -2, 4, 12, 4))
            .part("leg_left", null, 3.0f, 14.0f, 0.0f, RigSpec.box(32, 18, -2, 0, -2, 4, 10, 4))
            .part("leg_right", null, -3.0f, 14.0f, 0.0f, RigSpec.box(48, 18, -2, 0, -2, 4, 10, 4))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int TORSO = RIG.part("torso");
    private static final int FROTH = RIG.part("froth");
    private static final int HEAD = RIG.part("head");
    private static final int ARM_LEFT = RIG.part("arm_left");
    private static final int ARM_RIGHT = RIG.part("arm_right");
    private static final int LEG_LEFT = RIG.part("leg_left");
    private static final int LEG_RIGHT = RIG.part("leg_right");

    private FoamGolemMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float walk = Math.min(1.0f, input.limbDistance());
        float phase = input.limbAngle() * 0.6f;
        float flinch = CreatureMotions.flinch(input.hurt());
        float slam = CreatureMotions.strike(input.attack());
        float death = input.death();
        float melt = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - death);

        float swing = CreatureMotions.sin(phase) * walk;
        out.set(TORSO, Channel.ROLL, 0.08f * swing + 0.15f * flinch);
        out.set(TORSO, Channel.PITCH, 0.15f * Math.max(0.0f, slam) + 0.4f * Math.min(1.0f, death * 2.0f));
        out.set(TORSO, Channel.Y, Math.abs(CreatureMotions.cos(phase)) * 0.6f * walk + 10.0f * (1.0f - melt));
        out.set(TORSO, Channel.SCALE_X, 1.0f + 0.3f * (1.0f - melt));
        out.set(TORSO, Channel.SCALE_Z, 1.0f + 0.3f * (1.0f - melt));
        out.set(TORSO, Channel.SCALE_Y, Math.max(0.05f, melt));
        CreatureMotions.squash(out, FROTH, 1.0f, 0.06f * CreatureMotions.sin(t * 0.12f));
        out.set(HEAD, Channel.YAW, (float) Math.toRadians(input.headYaw()) * 0.6f);
        out.set(HEAD, Channel.PITCH, (float) Math.toRadians(input.headPitch()) * 0.6f - 0.2f * flinch);

        float idleSway = 0.05f * CreatureMotions.sin(t * 0.08f);
        float armSwing = -0.7f * swing;
        // The strike's wind-up (down to -0.4) lifts the fists overhead; the hit brings them crashing down.
        float raised = -2.6f * Math.max(0.0f, -slam) * 2.5f + 0.4f * Math.max(0.0f, slam);
        out.set(ARM_LEFT, Channel.PITCH, (slam != 0.0f ? raised : armSwing) + idleSway);
        out.set(ARM_RIGHT, Channel.PITCH, (slam != 0.0f ? raised : -armSwing) - idleSway);
        out.set(ARM_LEFT, Channel.ROLL, -0.1f);
        out.set(ARM_RIGHT, Channel.ROLL, 0.1f);

        out.set(LEG_LEFT, Channel.PITCH, 0.6f * swing);
        out.set(LEG_RIGHT, Channel.PITCH, -0.6f * swing);
        out.set(LEG_LEFT, Channel.SCALE_Y, Math.max(0.05f, melt));
        out.set(LEG_RIGHT, Channel.SCALE_Y, Math.max(0.05f, melt));
    }
}
