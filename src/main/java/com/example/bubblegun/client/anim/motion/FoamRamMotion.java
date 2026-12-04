package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Foam Ram (Foam Bell): a round little ram of dense white foam with curled horns and short legs. It trots
 * with its legs swinging and its fluffy body bobbing, lowers its head and lunges when it butts, shakes when hit,
 * and puffs away into foam when it dies.
 */
public final class FoamRamMotion {

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = RigSpec.builder(64, 64)
            .part("body", null, 0.0f, 15.0f, 0.0f, RigSpec.box(0, 0, -4, -4, -5, 8, 7, 10))
            .part("fluff", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 17, -3, -5, -4, 6, 1, 8))
            .part("head", "body", 0.0f, -2.0f, -5.0f, RigSpec.box(36, 0, -3, -3, -5, 6, 6, 5))
            .part("horn_left", "head", 3.0f, -2.0f, -2.0f, RigSpec.box(36, 11, 0, -1, -1, 2, 2, 3))
            .part("horn_left_tip", "horn_left", 2.0f, 1.0f, 1.0f, RigSpec.box(46, 11, -1, 0, 0, 1, 2, 1))
            .part("horn_right", "head", -3.0f, -2.0f, -2.0f, RigSpec.box(36, 11, -2, -1, -1, 2, 2, 3))
            .part("horn_right_tip", "horn_right", -2.0f, 1.0f, 1.0f, RigSpec.box(46, 11, 0, 0, 0, 1, 2, 1))
            .part("tail", "body", 0.0f, -2.0f, 5.0f, RigSpec.box(50, 11, -1, -1, 0, 2, 2, 2))
            .part("leg_front_left", null, 2.5f, 18.0f, -3.5f, RigSpec.box(0, 26, -1, 0, -1, 2, 6, 2))
            .part("leg_front_right", null, -2.5f, 18.0f, -3.5f, RigSpec.box(0, 26, -1, 0, -1, 2, 6, 2))
            .part("leg_back_left", null, 2.5f, 18.0f, 3.5f, RigSpec.box(0, 26, -1, 0, -1, 2, 6, 2))
            .part("leg_back_right", null, -2.5f, 18.0f, 3.5f, RigSpec.box(0, 26, -1, 0, -1, 2, 6, 2))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int HEAD = RIG.part("head");
    private static final int TAIL = RIG.part("tail");
    private static final int[] LEGS = {RIG.part("leg_front_left"), RIG.part("leg_back_right"),
        RIG.part("leg_front_right"), RIG.part("leg_back_left")};

    private FoamRamMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float size = CreatureMotions.deathSize(input.death());
        float butt = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        float walk = input.limbDistance();
        float stride = CreatureMotions.cos(input.limbAngle() * 0.6662f) * 1.2f * walk;
        for (int i = 0; i < LEGS.length; i++) {
            out.set(LEGS[i], Channel.PITCH, i < 2 ? stride : -stride);
            CreatureMotions.scale(out, LEGS[i], size);
        }
        float bounce = Math.abs(CreatureMotions.sin(input.limbAngle() * 0.6662f)) * walk;
        out.set(BODY, Channel.Y, -1.0f * bounce + 0.3f * CreatureMotions.sin(t * 0.1f));
        out.set(BODY, Channel.PITCH, 0.25f * butt);
        out.set(BODY, Channel.ROLL, 0.25f * flinch);
        out.set(BODY, Channel.Z, -2.0f * butt);
        CreatureMotions.squash(out, BODY, size, 0.03f * CreatureMotions.sin(t * 0.15f) - 0.1f * flinch);
        // Head: looks where the ram looks, ducks and lunges for the butt.
        out.set(HEAD, Channel.YAW, (float) Math.toRadians(input.headYaw()) * 0.8f);
        out.set(HEAD, Channel.PITCH, (float) Math.toRadians(input.headPitch()) * 0.6f + 0.6f * butt);
        out.set(HEAD, Channel.Z, -1.5f * Math.max(0.0f, butt));
        out.set(TAIL, Channel.YAW, CreatureMotions.sin(t * (0.3f + 0.5f * walk)) * 0.5f);
    }
}
