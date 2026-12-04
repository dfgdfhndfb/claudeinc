package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * A Soap Bee (Bubble Hive): a tiny bee striped blue and yellow with see-through wings. Its wings beat in a blur,
 * it bobs and weaves while flying, darts forward and thrusts its stinger when it stings, and pops when it dies.
 */
public final class SoapBeeMotion {

    /** The model (texture 32x32). */
    public static final RigSpec SPEC = RigSpec.builder(32, 32)
            .part("body", null, 0.0f, 20.0f, 0.0f, RigSpec.box(0, 0, -1.5f, -1.5f, 0, 3, 3, 4))
            .part("thorax", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 7, -1, -1, -2, 2, 2, 2))
            .part("head", "body", 0.0f, 0.0f, -2.0f, RigSpec.box(8, 7, -1, -1, -2, 2, 2, 2))
            .part("stinger", "body", 0.0f, 0.5f, 4.0f, RigSpec.box(16, 7, -0.5f, -0.5f, 0, 1, 1, 1))
            .part("wing_left", "body", 1.0f, -1.5f, -1.0f, RigSpec.box(0, 11, 0, 0, -1, 4, 1, 3))
            .part("wing_right", "body", -1.0f, -1.5f, -1.0f, RigSpec.box(0, 15, -4, 0, -1, 4, 1, 3))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int STINGER = RIG.part("stinger");
    private static final int WING_LEFT = RIG.part("wing_left");
    private static final int WING_RIGHT = RIG.part("wing_right");

    private SoapBeeMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float size = CreatureMotions.deathSize(input.death());
        float sting = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.3f) * 0.8f);
        out.set(BODY, Channel.Z, -2.0f * sting);
        out.set(BODY, Channel.PITCH, -0.3f * sting + 0.1f * CreatureMotions.sin(t * 0.2f));
        out.set(BODY, Channel.ROLL, 0.5f * flinch + 0.15f * CreatureMotions.sin(t * 0.17f));
        CreatureMotions.scale(out, BODY, size);
        out.set(STINGER, Channel.Z, 1.0f * Math.max(0.0f, sting));
        float beat = CreatureMotions.sin(t * 2.6f) * 0.7f;
        out.set(WING_LEFT, Channel.ROLL, -0.3f - beat);
        out.set(WING_RIGHT, Channel.ROLL, 0.3f + beat);
    }
}
