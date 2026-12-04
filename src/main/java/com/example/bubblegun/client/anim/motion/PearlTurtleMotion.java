package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Pearl Turtle: a shore turtle with a domed mother-of-pearl shell, a big pearl on top, a round head, four
 * flippers and a stub of a tail. It plods with its flippers paddling and its head bobbing; when it hides (the
 * special value here is the hiding amount, 0..1) its head, flippers and tail pull into the shell and a soap
 * bubble swells up around it; dying, it tips onto its back.
 */
public final class PearlTurtleMotion {

    /** How far the head pulls back into the shell when hiding, in pixels. */
    private static final float HEAD_RETRACT = 3.5f;

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int SHELL = RIG.part("shell");
    private static final int PEARL = RIG.part("pearl");
    private static final int HEAD = RIG.part("head");
    private static final int TAIL = RIG.part("tail");
    private static final int BUBBLE = RIG.part("bubble");
    private static final int[] LEGS = {RIG.part("leg_front_left"), RIG.part("leg_back_right"),
        RIG.part("leg_front_right"), RIG.part("leg_back_left")};

    private PearlTurtleMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float walk = Math.min(1.0f, input.limbDistance() * 2.0f);
        float phase = input.limbAngle() * 0.8f;
        float hide = Math.min(1.0f, Math.max(0.0f, input.special()));
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float flip = Math.min(1.0f, death * 2.0f);
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.6f) / 0.4f);
        float outside = 1.0f - hide;

        out.set(SHELL, Channel.ROLL, 0.06f * CreatureMotions.sin(phase) * walk + 0.15f * flinch
                + (float) Math.PI * flip);
        out.set(SHELL, Channel.Y, 1.5f * hide - 5.0f * flip);
        CreatureMotions.scale(out, SHELL, size);
        out.set(PEARL, Channel.YAW, t * 0.02f);
        CreatureMotions.scale(out, PEARL, 1.0f + 0.05f * CreatureMotions.sin(t * 0.1f));

        out.set(HEAD, Channel.Z, HEAD_RETRACT * hide);
        out.set(HEAD, Channel.Y, 0.4f * CreatureMotions.sin(phase * 2.0f) * walk * outside);
        out.set(HEAD, Channel.YAW, (float) Math.toRadians(input.headYaw()) * 0.5f * outside);
        out.set(HEAD, Channel.PITCH, (float) Math.toRadians(input.headPitch()) * 0.5f * outside);
        CreatureMotions.scale(out, HEAD, 0.3f + 0.7f * outside);
        CreatureMotions.scale(out, TAIL, outside);
        out.set(TAIL, Channel.YAW, 0.3f * CreatureMotions.sin(t * 0.1f));
        // The bubble shell swells up around it as it hides, with a slight wobble.
        float shell = hide * (1.0f - Math.min(1.0f, death * 3.0f));
        CreatureMotions.squash(out, BUBBLE, shell * (1.0f + 0.04f * CreatureMotions.sin(t * 0.3f)),
                0.04f * CreatureMotions.sin(t * 0.21f));

        for (int i = 0; i < LEGS.length; i++) {
            float paddle = CreatureMotions.sin(phase + (i % 2) * (float) Math.PI) * 0.5f * walk;
            out.set(LEGS[i], Channel.PITCH, paddle);
            out.set(LEGS[i], Channel.SCALE_Y, Math.max(0.05f, outside));
            out.set(LEGS[i], Channel.ROLL, flip * 0.5f * CreatureMotions.sin(t * 0.6f + i));
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("shell", null, 0.0f, 18.0f, 0.0f, RigSpec.box(0, 28, -4.5f, 0, -5.5f, 9, 2, 11),
                        RigSpec.box(0, 0, -5, -4, -6, 10, 4, 12), RigSpec.box(0, 16, -4, -6, -5, 8, 2, 10))
                .part("pearl", "shell", 0.0f, -6.0f, 0.0f, RigSpec.box(44, 0, -1.5f, -3, -1.5f, 3, 3, 3))
                .part("head", "shell", 0.0f, 0.5f, -6.0f, RigSpec.box(44, 6, -2, -1.5f, -4, 4, 3, 4))
                .part("tail", "shell", 0.0f, 0.5f, 6.0f, RigSpec.box(48, 16, -0.5f, -0.5f, 0, 1, 1, 2))
                .part("bubble", "shell", 0.0f, -1.0f, 0.0f, RigSpec.box(0, 41, -6, -4, -7, 12, 8, 14));
        float[][] legs = {{4.0f, -4.0f}, {-4.0f, 4.0f}, {-4.0f, -4.0f}, {4.0f, 4.0f}};
        String[] names = {"leg_front_left", "leg_back_right", "leg_front_right", "leg_back_left"};
        for (int i = 0; i < legs.length; i++) {
            spec.part(names[i], "shell", legs[i][0], 1.0f, legs[i][1],
                    RigSpec.box(36, 16, -1.5f, 0, -1.5f, 3, 5, 3));
        }
        return spec.build();
    }
}
