package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Soap Moth: a fluffy white moth with feathery antennae and two pairs of iridescent soap-film wings. Its
 * wings beat fast in a soft blur, the hind pair a little behind the front; its body bobs with every beat; hit,
 * it tumbles; dying, it spirals down with its wings folding.
 */
public final class SoapMothMotion {

    /** The model (texture 64x32). */
    public static final RigSpec SPEC = RigSpec.builder(64, 32)
            .part("body", null, 0.0f, 16.0f, 0.0f, RigSpec.box(0, 0, -1, -1, -3, 2, 2, 6))
            .part("head", "body", 0.0f, 0.0f, -3.0f, RigSpec.box(16, 0, -1, -1, -2, 2, 2, 2))
            .part("antenna_left", "head", 0.5f, -1.0f, -1.5f, RigSpec.box(24, 0, 0, -3, -0.5f, 1, 3, 1))
            .part("antenna_right", "head", -0.5f, -1.0f, -1.5f, RigSpec.box(24, 0, -1, -3, -0.5f, 1, 3, 1))
            .part("wing_left", "body", 1.0f, -1.0f, -1.0f, RigSpec.box(0, 8, 0, 0, -3, 8, 1, 6))
            .part("wing_right", "body", -1.0f, -1.0f, -1.0f, RigSpec.box(0, 15, -8, 0, -3, 8, 1, 6))
            .part("hind_left", "body", 1.0f, -0.5f, 2.0f, RigSpec.box(28, 8, 0, 0, 0, 5, 1, 4))
            .part("hind_right", "body", -1.0f, -0.5f, 2.0f, RigSpec.box(28, 13, -5, 0, 0, 5, 1, 4))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int ANTENNA_LEFT = RIG.part("antenna_left");
    private static final int ANTENNA_RIGHT = RIG.part("antenna_right");
    private static final int WING_LEFT = RIG.part("wing_left");
    private static final int WING_RIGHT = RIG.part("wing_right");
    private static final int HIND_LEFT = RIG.part("hind_left");
    private static final int HIND_RIGHT = RIG.part("hind_right");

    private SoapMothMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.4f) / 0.6f);
        float alive = 1.0f - Math.min(1.0f, death * 2.0f);

        float beat = t * 1.3f;
        float flap = CreatureMotions.sin(beat) * 0.9f * alive + 0.2f;
        float hindFlap = CreatureMotions.sin(beat - 0.6f) * 0.7f * alive + 0.15f;
        out.set(BODY, Channel.Y, -CreatureMotions.cos(beat) * 0.6f * alive + 6.0f * death * death);
        out.set(BODY, Channel.PITCH, 0.15f + 0.4f * flinch);
        out.set(BODY, Channel.YAW, 6.0f * death * death);
        out.set(BODY, Channel.ROLL, 0.5f * flinch);
        CreatureMotions.scale(out, BODY, size);
        float folded = 1.2f * (1.0f - alive);
        out.set(WING_LEFT, Channel.ROLL, -flap - folded);
        out.set(WING_RIGHT, Channel.ROLL, flap + folded);
        out.set(HIND_LEFT, Channel.ROLL, -hindFlap - folded);
        out.set(HIND_RIGHT, Channel.ROLL, hindFlap + folded);
        float feel = 0.15f * CreatureMotions.sin(t * 0.2f);
        out.set(ANTENNA_LEFT, Channel.PITCH, -0.5f + feel);
        out.set(ANTENNA_RIGHT, Channel.PITCH, -0.5f - feel);
        out.set(ANTENNA_LEFT, Channel.ROLL, -0.3f);
        out.set(ANTENNA_RIGHT, Channel.ROLL, 0.3f);
    }
}
