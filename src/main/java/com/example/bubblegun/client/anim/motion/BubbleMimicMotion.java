package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Bubble Mimic: disguised, a big soap bubble sitting still and wobbling gently; revealed (the special value
 * here is the reveal amount, 0..1) its upper half hinges open into a maw lined with teeth, eyes rise on stalks
 * and a tongue lolls out. Revealed, it hops along chomping idly; it bites by gaping wide and slamming shut;
 * dying, its jaw falls slack and it deflates.
 */
public final class BubbleMimicMotion {

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = RigSpec.builder(64, 64)
            .part("lower", null, 0.0f, 24.0f, 0.0f, RigSpec.box(0, 0, -6, -6, -6, 12, 6, 12))
            .part("upper", "lower", 0.0f, -6.0f, 6.0f, RigSpec.box(0, 18, -6, -6, -12, 12, 6, 12))
            .part("teeth_lower", "lower", 0.0f, -6.0f, -5.0f, RigSpec.box(0, 36, -5, -2, -1, 10, 2, 1))
            .part("teeth_upper", "upper", 0.0f, 0.0f, -11.0f, RigSpec.box(0, 39, -5, 0, -1, 10, 2, 1))
            .part("tongue", "lower", 0.0f, -6.0f, -1.0f, RigSpec.box(24, 36, -2, -0.5f, -6, 4, 1, 6))
            .part("eye_left", "upper", 3.0f, -6.0f, -8.0f, RigSpec.box(48, 0, -1.5f, -3, -1.5f, 3, 3, 3))
            .part("eye_right", "upper", -3.0f, -6.0f, -8.0f, RigSpec.box(48, 0, -1.5f, -3, -1.5f, 3, 3, 3))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int LOWER = RIG.part("lower");
    private static final int UPPER = RIG.part("upper");
    private static final int TEETH_LOWER = RIG.part("teeth_lower");
    private static final int TEETH_UPPER = RIG.part("teeth_upper");
    private static final int TONGUE = RIG.part("tongue");
    private static final int EYE_LEFT = RIG.part("eye_left");
    private static final int EYE_RIGHT = RIG.part("eye_right");

    private BubbleMimicMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float reveal = Math.min(1.0f, Math.max(0.0f, input.special()));
        float walk = Math.min(1.0f, input.limbDistance()) * reveal;
        float phase = input.limbAngle() * 0.9f;
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.4f) / 0.6f);
        float gape = gape(input.attack());

        float wobble = 0.03f * CreatureMotions.sin(t * 0.11f) * (1.0f - reveal);
        float hopLift = Math.abs(CreatureMotions.sin(phase)) * 2.0f * walk;
        CreatureMotions.squash(out, LOWER, size, wobble - 0.08f * Math.max(0.0f, gape));
        out.set(LOWER, Channel.Y, -hopLift);
        out.set(LOWER, Channel.ROLL, 0.15f * flinch);
        out.set(LOWER, Channel.YAW, (float) Math.toRadians(input.headYaw()) * 0.3f * reveal);

        float chomp = (0.3f + 0.12f * CreatureMotions.sin(t * 0.3f)) * reveal;
        float slack = 0.9f * Math.min(1.0f, death * 2.0f);
        out.set(UPPER, Channel.PITCH, -(Math.max(chomp, 1.1f * gape) + slack));
        CreatureMotions.squash(out, UPPER, 1.0f, -wobble);

        CreatureMotions.scale(out, TEETH_LOWER, reveal);
        CreatureMotions.scale(out, TEETH_UPPER, reveal);
        CreatureMotions.scale(out, TONGUE, reveal);
        out.set(TONGUE, Channel.YAW, 0.25f * CreatureMotions.sin(t * 0.2f));
        out.set(TONGUE, Channel.PITCH, -0.15f + 0.15f * CreatureMotions.sin(t * 0.25f));
        float stalk = reveal * (1.0f - Math.min(1.0f, death * 2.0f));
        out.set(EYE_LEFT, Channel.SCALE_Y, stalk);
        out.set(EYE_RIGHT, Channel.SCALE_Y, stalk);
        out.set(EYE_LEFT, Channel.SCALE_X, stalk);
        out.set(EYE_RIGHT, Channel.SCALE_X, stalk);
        out.set(EYE_LEFT, Channel.SCALE_Z, stalk);
        out.set(EYE_RIGHT, Channel.SCALE_Z, stalk);
        out.set(EYE_LEFT, Channel.ROLL, 0.2f + 0.1f * CreatureMotions.sin(t * 0.13f));
        out.set(EYE_RIGHT, Channel.ROLL, -0.2f - 0.1f * CreatureMotions.sin(t * 0.13f));
    }

    /** How wide the maw gapes during a bite (attack 1..0): opens wide, then slams shut. */
    private static float gape(float attack) {
        if (attack <= 0.0f) {
            return 0.0f;
        }
        float progress = 1.0f - attack;
        return progress < 0.35f ? progress / 0.35f : Math.max(0.0f, 1.0f - (progress - 0.35f) / 0.1f);
    }
}
