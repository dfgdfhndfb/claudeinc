package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Foam Slime Bomber (Foam Cauldron): a big round white-blue slime with bubbles drifting inside and lumps of
 * dense foam growing on its back. It wobbles and breathes at rest and moves in heavy squashy hops; to attack it
 * squats down and then shoots up tall, flinging a foam glob from its top; dying, it melts into a puddle.
 *
 * <p>The inner bubbles are the body's first box, so they are drawn before the see-through jelly around them.
 */
public final class FoamSlimeBomberMotion {

    private static final int GROWTHS = 3;
    private static final float[][] GROWTH_SPOTS = {{3.0f, -12.0f, 2.0f}, {-3.5f, -11.5f, -1.5f}, {0.5f, -12.0f, -3.5f}};

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int[] GROWTH_PARTS = new int[GROWTHS];

    static {
        for (int i = 0; i < GROWTHS; i++) {
            GROWTH_PARTS[i] = RIG.part("growth_" + i);
        }
    }

    private FoamSlimeBomberMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float move = Math.min(1.0f, input.limbDistance() * 1.5f);
        float hop = Math.abs(CreatureMotions.sin(input.limbAngle() * 0.7f)) * move;
        float launch = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float melt = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - death);

        float breathe = 0.05f * CreatureMotions.sin(t * 0.12f);
        // Squash below zero, stretch above: hops stretch in the air, launches squat then shoot up.
        float stretch = breathe + 0.3f * hop - 0.15f * move * (1.0f - hop) + 0.35f * launch;
        out.set(BODY, Channel.SCALE_Y, Math.max(0.05f, (1.0f + stretch) * melt));
        float wide = (1.0f - 0.5f * stretch) * (1.0f + 0.6f * (1.0f - melt));
        out.set(BODY, Channel.SCALE_X, wide);
        out.set(BODY, Channel.SCALE_Z, wide);
        out.set(BODY, Channel.Y, -4.0f * hop);
        out.set(BODY, Channel.ROLL, 0.2f * flinch + 0.04f * CreatureMotions.sin(t * 0.09f));
        for (int i = 0; i < GROWTHS; i++) {
            float bob = 1.0f + 0.08f * CreatureMotions.sin(t * 0.2f + i * 2.0f);
            CreatureMotions.scale(out, GROWTH_PARTS[i], bob * (1.0f - 0.4f * Math.max(0.0f, launch)));
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("body", null, 0.0f, 24.0f, 0.0f, RigSpec.box(48, 0, -2, -7, -2, 4, 4, 4),
                        RigSpec.box(0, 0, -6, -10, -6, 12, 10, 12), RigSpec.box(0, 22, -5, -12, -5, 10, 2, 10));
        for (int i = 0; i < GROWTHS; i++) {
            float[] spot = GROWTH_SPOTS[i];
            spec.part("growth_" + i, "body", spot[0], spot[1], spot[2],
                    RigSpec.box(40, 22, -1.5f, -2, -1.5f, 3, 2, 3));
        }
        return spec.build();
    }
}
