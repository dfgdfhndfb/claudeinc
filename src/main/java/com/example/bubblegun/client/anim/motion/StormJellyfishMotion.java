package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Storm Jellyfish (Storm Bubble Staff): a squat jellyfish with a dark blue dome, a bright blue core and a ring
 * of short thick tentacles, little sparks crackling around it. It drifts and pulses; charging (special 1..0) its
 * dome draws in, the sparks spin fast and swell and its tentacles curl up; releasing the wave (attack) the dome
 * bursts wide and the tentacles flare out; dying, the sparks go out and it sinks and shrinks.
 *
 * <p>The core is the body's first box, so it is drawn before the see-through dome and shows through it.
 */
public final class StormJellyfishMotion {

    private static final int TENTACLES = 6;
    private static final int SPARKS = 3;
    private static final float TENTACLE_RING = 3.0f;
    private static final float SPARK_ORBIT = 6.0f;

    /** The model (texture 64x32). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int[] TENTACLE_PARTS = new int[TENTACLES];
    private static final int[] TIP_PARTS = new int[TENTACLES];
    private static final int[] SPARK_PARTS = new int[SPARKS];

    static {
        for (int i = 0; i < TENTACLES; i++) {
            TENTACLE_PARTS[i] = RIG.part("tentacle_" + i);
            TIP_PARTS[i] = RIG.part("tentacle_" + i + "_tip");
        }
        for (int i = 0; i < SPARKS; i++) {
            SPARK_PARTS[i] = RIG.part("spark_" + i);
        }
    }

    private StormJellyfishMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float charge = input.special() > 0.0f ? 1.0f - input.special() : 0.0f;
        float wave = Math.max(0.0f, CreatureMotions.strike(input.attack()));
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float size = CreatureMotions.deathSize(death);
        float alive = death > 0.0f ? 0.0f : 1.0f;

        float pulse = CreatureMotions.sin(t * 0.14f);
        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.06f) * 1.2f + 4.0f * death);
        out.set(BODY, Channel.ROLL, 0.25f * flinch);
        out.set(BODY, Channel.SCALE_X, size * (1.0f + 0.06f * pulse - 0.15f * charge + 0.3f * wave));
        out.set(BODY, Channel.SCALE_Z, size * (1.0f + 0.06f * pulse - 0.15f * charge + 0.3f * wave));
        out.set(BODY, Channel.SCALE_Y, size * (1.0f - 0.05f * pulse + 0.12f * charge - 0.2f * wave));

        for (int i = 0; i < TENTACLES; i++) {
            float ripple = CreatureMotions.sin(t * 0.14f - 0.8f - i * 0.4f);
            float flare = 0.25f + 0.15f * ripple - 0.5f * charge + 0.9f * wave;
            // Each tentacle splays out away from the middle: rotate about its own outward direction.
            double angle = i * 2.0 * Math.PI / TENTACLES;
            out.set(TENTACLE_PARTS[i], Channel.PITCH, (float) (-Math.sin(angle) * flare));
            out.set(TENTACLE_PARTS[i], Channel.ROLL, (float) (Math.cos(angle) * flare));
            out.set(TIP_PARTS[i], Channel.PITCH, (float) (-Math.sin(angle) * (0.3f * ripple - 0.6f * charge)));
            out.set(TIP_PARTS[i], Channel.ROLL, (float) (Math.cos(angle) * (0.3f * ripple - 0.6f * charge)));
        }
        for (int i = 0; i < SPARKS; i++) {
            double angle = t * (0.15 + 0.5 * charge) + i * 2.0 * Math.PI / SPARKS;
            float flicker = CreatureMotions.sin(t * 1.7f + i * 2.3f) > 0.2f ? 1.0f : 0.3f;
            out.set(SPARK_PARTS[i], Channel.X, (float) (Math.cos(angle) * SPARK_ORBIT));
            out.set(SPARK_PARTS[i], Channel.Z, (float) (Math.sin(angle) * SPARK_ORBIT));
            out.set(SPARK_PARTS[i], Channel.Y, CreatureMotions.sin(t * 0.3f + i) * 1.5f);
            CreatureMotions.scale(out, SPARK_PARTS[i], alive * flicker * (0.8f + 1.2f * charge + 0.8f * wave));
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 32)
                .part("body", null, 0.0f, 10.0f, 0.0f, RigSpec.box(40, 0, -1.5f, -3.5f, -1.5f, 3, 3, 3),
                        RigSpec.box(0, 0, -4, -5, -4, 8, 5, 8), RigSpec.box(0, 13, -4.5f, 0, -4.5f, 9, 1, 9));
        for (int i = 0; i < TENTACLES; i++) {
            double angle = i * 2.0 * Math.PI / TENTACLES;
            String name = "tentacle_" + i;
            spec.part(name, "body", (float) (Math.cos(angle) * TENTACLE_RING), 1.0f,
                    (float) (Math.sin(angle) * TENTACLE_RING), RigSpec.box(52, 0, -1, 0, -1, 2, 4, 2));
            spec.part(name + "_tip", name, 0.0f, 4.0f, 0.0f, RigSpec.box(36, 13, -0.5f, 0, -0.5f, 1, 3, 1));
        }
        for (int i = 0; i < SPARKS; i++) {
            spec.part("spark_" + i, "body", 0.0f, -2.0f, 0.0f, RigSpec.box(40, 13, -0.5f, -0.5f, -0.5f, 1, 1, 1));
        }
        return spec.build();
    }
}
