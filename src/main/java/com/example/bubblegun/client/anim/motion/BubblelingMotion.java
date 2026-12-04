package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Bubbleling (Bubble Wand): a small round flying bubble with two eyes and a little tail of foam. It bobs in
 * the air with its tail wagging, flattens and puffs when it shoots, flinches when hit, and swells and pops when it
 * dies.
 */
public final class BubblelingMotion {

    /** The model (texture 64x32): a ball (a cube with bulges on every axis) and a three-bead tail. */
    public static final RigSpec SPEC = RigSpec.builder(64, 32)
            .part("body", null, 0.0f, 18.0f, 0.0f, RigSpec.box(0, 0, -3, -3, -3, 6, 6, 6))
            .part("bulge_x", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 12, -4, -2, -2, 8, 4, 4))
            .part("bulge_y", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(24, 0, -2, -4, -2, 4, 8, 4))
            .part("bulge_z", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(24, 12, -2, -2, -4, 4, 4, 8))
            .part("tail_0", "body", 0.0f, 1.0f, 3.5f, RigSpec.box(48, 0, -1, -1, 0, 2, 2, 2))
            .part("tail_1", "tail_0", 0.0f, 0.0f, 2.0f, RigSpec.box(56, 0, -0.5f, -0.5f, 0, 1, 1, 1))
            .part("tail_2", "tail_1", 0.0f, 0.0f, 1.0f, RigSpec.box(56, 2, -0.5f, -0.5f, 0, 1, 1, 1))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int[] TAIL = {RIG.part("tail_0"), RIG.part("tail_1"), RIG.part("tail_2")};

    private BubblelingMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float size = CreatureMotions.deathSize(input.death());
        float puff = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.12f) * 1.0f);
        CreatureMotions.squash(out, BODY, size, -0.22f * puff + 0.04f * CreatureMotions.sin(t * 0.2f));
        out.set(BODY, Channel.ROLL, 0.4f * flinch + 0.08f * CreatureMotions.sin(t * 0.07f));
        out.set(BODY, Channel.PITCH, (float) Math.toRadians(input.headPitch()) * 0.4f - 0.2f * puff);
        for (int i = 0; i < TAIL.length; i++) {
            float wag = CreatureMotions.sin(t * 0.45f - i * 0.8f) * (0.35f + 0.15f * i);
            out.set(TAIL[i], Channel.YAW, wag);
            out.set(TAIL[i], Channel.PITCH, 0.15f * CreatureMotions.sin(t * 0.3f - i * 0.6f) + 0.2f * puff);
        }
    }
}
