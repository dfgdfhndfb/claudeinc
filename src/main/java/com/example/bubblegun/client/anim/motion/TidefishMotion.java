package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/** Animation rig for the Tidefish test creature. */
public final class TidefishMotion {
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();
    private static final int BODY = RIG.part("body");
    private static final int HEAD = RIG.part("head");
    private static final int TAIL = RIG.part("tail");
    private static final int TAIL_FIN = RIG.part("tail_fin");
    private static final int DORSAL = RIG.part("dorsal_fin");
    private static final int LEFT_FIN = RIG.part("left_fin");
    private static final int RIGHT_FIN = RIG.part("right_fin");

    private TidefishMotion() { }

    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float swim = Math.min(1.0f, input.limbDistance() * 2.0f);
        float land = Math.max(0.0f, 1.0f - swim);
        float flop = land * (float) Math.sin(t * 0.95f);
        float tail = (float) Math.sin(t * (swim > 0.1f ? 0.72f : 0.95f));
        float hurt = CreatureMotions.flinch(input.hurt());
        float death = input.death();

        out.set(BODY, Channel.PITCH, 0.05f * (float) Math.sin(t * 0.18f) + 0.26f * flop);
        out.set(BODY, Channel.ROLL, 0.12f * tail * swim + 0.18f * flop + 0.2f * hurt);
        out.set(BODY, Channel.Y, 0.25f * (float) Math.sin(t * 0.3f) * swim + 0.8f * Math.max(0.0f, flop));
        out.set(HEAD, Channel.YAW, 0.08f * (float) Math.sin(t * 0.22f) + 0.1f * input.headYaw() / 45.0f);
        out.set(TAIL, Channel.YAW, 0.52f * tail * (0.35f + 0.65f * swim) + 0.2f * flop);
        out.set(TAIL_FIN, Channel.ROLL, 0.12f * (float) Math.sin(t * 0.9f));
        out.set(DORSAL, Channel.ROLL, 0.05f * (float) Math.sin(t * 0.4f));
        out.set(LEFT_FIN, Channel.ROLL, 0.28f * (float) Math.sin(t * 0.65f) + 0.18f * flop);
        out.set(RIGHT_FIN, Channel.ROLL, -0.28f * (float) Math.sin(t * 0.65f) - 0.18f * flop);
        CreatureMotions.scale(out, BODY, CreatureMotions.deathSize(death));
    }

    private static RigSpec buildSpec() {
        return RigSpec.builder(128, 64)
                .part("body", null, 0, 15, 0,
                        RigSpec.box(0, 0, -5, -4, -8, 10, 8, 16),
                        RigSpec.box(52, 0, -4, -3, -10, 8, 6, 3))
                .part("head", "body", 0, -1, -7,
                        RigSpec.box(0, 26, -4, -3, -4, 8, 6, 5))
                .part("tail", "body", 0, 0, 7,
                        RigSpec.box(28, 26, -1.5f, -1.5f, 0, 3, 3, 4))
                .part("tail_fin", "tail", 0, 0, 3.5f,
                        RigSpec.box(44, 26, -0.5f, -4, 0, 1, 8, 1))
                .part("dorsal_fin", "body", 0, -3.5f, 0,
                        RigSpec.box(0, 42, -0.5f, -3, -3, 1, 3, 6))
                .part("left_fin", "body", -4.5f, 0, -1,
                        RigSpec.box(16, 42, -3, 0, -1, 3, 1, 5))
                .part("right_fin", "body", 4.5f, 0, -1,
                        RigSpec.box(32, 42, 0, 0, -1, 3, 1, 5))
                .build();
    }
}
