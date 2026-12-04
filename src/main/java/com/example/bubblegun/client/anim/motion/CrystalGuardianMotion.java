package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Crystal Guardian (Crystal Soap Orb): a floating golem of crystal in a see-through soap shell, with crystal
 * spikes on its top and shoulders, two floating crystal fists and three shards circling it. It drifts slowly
 * and heavily; to fire, it draws its fists back and thrusts them forward; hit, it rocks; dying, it swells and
 * shatters.
 */
public final class CrystalGuardianMotion {

    private static final int FRAGMENTS = 3;

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int HAND_LEFT = RIG.part("hand_left");
    private static final int HAND_RIGHT = RIG.part("hand_right");
    private static final int SHELL = RIG.part("shell");
    private static final int[] FRAGMENT_PARTS = new int[FRAGMENTS];

    static {
        for (int i = 0; i < FRAGMENTS; i++) {
            FRAGMENT_PARTS[i] = RIG.part("fragment_" + i);
        }
    }

    private CrystalGuardianMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float size = CreatureMotions.deathSize(input.death());
        float blast = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.05f) * 1.5f);
        out.set(BODY, Channel.PITCH, 0.15f * flinch - 0.1f * blast);
        out.set(BODY, Channel.ROLL, 0.2f * flinch);
        out.set(BODY, Channel.YAW, (float) Math.toRadians(input.headYaw()) * 0.5f);
        CreatureMotions.scale(out, BODY, size);
        float breathe = 0.03f * CreatureMotions.sin(t * 0.13f);
        CreatureMotions.scale(out, SHELL, 1.0f + breathe + 0.06f * Math.max(0.0f, blast));
        for (int side = 0; side < 2; side++) {
            int hand = side == 0 ? HAND_LEFT : HAND_RIGHT;
            out.set(hand, Channel.Y, CreatureMotions.sin(t * 0.09f + side * 2.0f) * 1.2f);
            out.set(hand, Channel.Z, -5.0f * blast);
            out.set(hand, Channel.YAW, t * 0.03f * (side == 0 ? 1 : -1));
        }
        for (int i = 0; i < FRAGMENTS; i++) {
            double angle = t * 0.04 + i * 2.0 * Math.PI / FRAGMENTS;
            out.set(FRAGMENT_PARTS[i], Channel.X, (float) (Math.cos(angle) * 9.0));
            out.set(FRAGMENT_PARTS[i], Channel.Z, (float) (Math.sin(angle) * 9.0));
            out.set(FRAGMENT_PARTS[i], Channel.Y, CreatureMotions.sin(t * 0.07f + i * 2.1f) * 2.0f);
            out.set(FRAGMENT_PARTS[i], Channel.YAW, (float) angle * 2.0f);
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("body", null, 0.0f, 10.0f, 0.0f, RigSpec.box(0, 0, -4, -4, -4, 8, 8, 8))
                .part("shell", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 16, -5, -5, -5, 10, 10, 10))
                .part("spike_top", "body", 0.0f, -5.0f, 0.0f, RigSpec.box(44, 0, -1, -4, -1, 2, 4, 2))
                .part("spike_left", "body", 5.0f, -3.0f, 0.0f, RigSpec.box(52, 0, -1, -3, -1, 2, 3, 2))
                .part("spike_right", "body", -5.0f, -3.0f, 0.0f, RigSpec.box(52, 0, -1, -3, -1, 2, 3, 2))
                .part("hand_left", "body", 8.0f, 2.0f, 0.0f, RigSpec.box(40, 16, -1.5f, -1.5f, -1.5f, 3, 3, 3))
                .part("hand_right", "body", -8.0f, 2.0f, 0.0f, RigSpec.box(40, 16, -1.5f, -1.5f, -1.5f, 3, 3, 3));
        for (int i = 0; i < FRAGMENTS; i++) {
            spec.part("fragment_" + i, "body", 0.0f, 0.0f, 0.0f, RigSpec.box(52, 16, -0.5f, -1, -0.5f, 1, 2, 1));
        }
        return spec.build();
    }
}
