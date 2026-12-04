package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Abyssal Angler (Abyssal Bubble Egg): a round deep-sea anglerfish of dark gel with an underbite of
 * needle teeth, a glowing lure on a jointed stalk, side fins and a fan tail. It swims through the air with its
 * tail sweeping and its lure swaying ahead of it; to bite it gapes wide and snaps shut as it lunges; its lure
 * flares when its hunting sense kicks in; dying, it rolls belly up and sinks.
 */
public final class AbyssalAnglerMotion {

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = RigSpec.builder(64, 64)
            .part("body", null, 0.0f, 16.0f, 0.0f, RigSpec.box(0, 0, -3.5f, -3.5f, -4, 7, 7, 8))
            .part("jaw", "body", 0.0f, 2.0f, -1.0f, RigSpec.box(0, 15, -3, 0, -4, 6, 2, 5),
                    RigSpec.box(22, 15, -2.5f, -1, -3.5f, 5, 1, 1))
            .part("teeth", "body", 0.0f, 1.5f, -4.0f, RigSpec.box(22, 15, -2.5f, 0, -0.5f, 5, 1, 1))
            .part("lure_stalk", "body", 0.0f, -3.5f, -1.0f, RigSpec.box(30, 0, -0.5f, -4, -0.5f, 1, 4, 1))
            .part("lure_arm", "lure_stalk", 0.0f, -4.0f, 0.0f, RigSpec.box(34, 0, -0.5f, -0.5f, -3, 1, 1, 3))
            .part("lure", "lure_arm", 0.0f, 0.0f, -3.0f, RigSpec.box(42, 0, -1, 0, -1, 2, 2, 2))
            .part("tail", "body", 0.0f, 0.0f, 4.0f, RigSpec.box(0, 22, -1.5f, -2, 0, 3, 4, 4))
            .part("tail_fin", "tail", 0.0f, 0.0f, 4.0f, RigSpec.box(14, 22, -0.5f, -3, 0, 1, 6, 3))
            .part("fin_left", "body", 3.5f, 1.5f, -1.0f, RigSpec.box(22, 22, 0, -0.5f, 0, 3, 1, 3))
            .part("fin_right", "body", -3.5f, 1.5f, -1.0f, RigSpec.box(22, 22, -3, -0.5f, 0, 3, 1, 3))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int JAW = RIG.part("jaw");
    private static final int LURE_STALK = RIG.part("lure_stalk");
    private static final int LURE_ARM = RIG.part("lure_arm");
    private static final int LURE = RIG.part("lure");
    private static final int TAIL = RIG.part("tail");
    private static final int TAIL_FIN = RIG.part("tail_fin");
    private static final int FIN_LEFT = RIG.part("fin_left");
    private static final int FIN_RIGHT = RIG.part("fin_right");

    private AbyssalAnglerMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float swim = Math.min(1.0f, input.limbDistance());
        float lunge = CreatureMotions.strike(input.attack());
        float gape = gape(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        float flare = input.special();
        float death = input.death();
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.5f) / 0.5f);

        float beat = t * (0.18f + 0.22f * swim);
        float sweepAngle = CreatureMotions.sin(beat) * (0.3f + 0.25f * swim) * (1.0f - death);
        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.07f) * 1.0f + 5.0f * death * death);
        out.set(BODY, Channel.Z, -3.0f * Math.max(0.0f, lunge));
        out.set(BODY, Channel.YAW, -0.12f * sweepAngle);
        out.set(BODY, Channel.PITCH, (float) Math.toRadians(input.headPitch()) * 0.5f - 0.15f * Math.max(0.0f, lunge));
        out.set(BODY, Channel.ROLL, 0.35f * flinch + (float) Math.PI * Math.min(1.0f, death * 1.6f));
        CreatureMotions.scale(out, BODY, size);

        out.set(JAW, Channel.PITCH, 0.08f + 0.04f * CreatureMotions.sin(t * 0.1f) + 0.95f * gape + 0.3f * flinch);
        out.set(TAIL, Channel.YAW, sweepAngle);
        out.set(TAIL_FIN, Channel.YAW, CreatureMotions.sin(beat - 0.9f) * (0.4f + 0.3f * swim) * (1.0f - death));
        float paddle = CreatureMotions.sin(beat * 1.3f) * 0.35f;
        out.set(FIN_LEFT, Channel.ROLL, 0.2f + paddle);
        out.set(FIN_RIGHT, Channel.ROLL, -0.2f - paddle);

        out.set(LURE_STALK, Channel.PITCH, -0.25f + 0.12f * CreatureMotions.sin(t * 0.09f) - 0.3f * swim);
        out.set(LURE_ARM, Channel.PITCH, 0.15f * CreatureMotions.sin(t * 0.09f - 0.8f));
        out.set(LURE, Channel.Y, 0.5f * CreatureMotions.sin(t * 0.15f));
        CreatureMotions.scale(out, LURE, 1.0f + 0.12f * CreatureMotions.sin(t * 0.25f) + 0.7f * flare);
    }

    /** How wide the mouth gapes during a bite (attack 1..0): opens wide fast, holds, snaps shut. */
    private static float gape(float attack) {
        if (attack <= 0.0f) {
            return 0.0f;
        }
        float progress = 1.0f - attack;
        if (progress < 0.3f) {
            return progress / 0.3f;
        }
        return Math.max(0.0f, 1.0f - (progress - 0.3f) / 0.12f);
    }
}
