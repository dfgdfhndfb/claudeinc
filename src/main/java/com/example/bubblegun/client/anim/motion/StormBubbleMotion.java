package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Storm Bubble (Storm Bubble Staff): a big soap bubble with a little thundercloud churning inside and three
 * crooked lightning prongs under it. It hangs in the air, wobbling; the cloud turns slowly; when it strikes the
 * cloud flashes and swells, the bubble bulges and the prongs crackle out; dying, the prongs go dark and the
 * bubble pops.
 *
 * <p>The cloud carries the shell as its child so the cloud is drawn first and shows through the see-through
 * shell; the shell undoes the cloud's own turn and scale.
 */
public final class StormBubbleMotion {

    private static final int BOLTS = 3;
    private static final float BOLT_RING = 2.2f;
    /** Prongs are drawn this thin. */
    private static final float BOLT_THICKNESS = 0.55f;

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int CLOUD = RIG.part("cloud");
    private static final int SHELL = RIG.part("shell");
    private static final int[] BOLT_PARTS = new int[BOLTS];
    private static final int[] BOLT_TIPS = new int[BOLTS];

    static {
        for (int i = 0; i < BOLTS; i++) {
            BOLT_PARTS[i] = RIG.part("bolt_" + i);
            BOLT_TIPS[i] = RIG.part("bolt_" + i + "_tip");
        }
    }

    private StormBubbleMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float size = CreatureMotions.deathSize(input.death());
        float strike = CreatureMotions.strike(input.attack());
        float charge = Math.max(0.0f, strike);
        float flinch = CreatureMotions.flinch(input.hurt());
        float alive = input.death() > 0.0f ? 0.0f : 1.0f;

        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.06f) * 1.4f);
        out.set(BODY, Channel.ROLL, 0.25f * flinch + 0.05f * CreatureMotions.sin(t * 0.05f));
        CreatureMotions.scale(out, BODY, size);

        float turn = t * 0.025f;
        float cloudSize = 1.0f + 0.04f * CreatureMotions.sin(t * 0.17f) + 0.3f * charge;
        out.set(CLOUD, Channel.YAW, turn);
        CreatureMotions.scale(out, CLOUD, cloudSize);
        float wobble = 0.05f * CreatureMotions.sin(t * 0.13f) + 0.12f * charge - 0.1f * Math.min(0.0f, strike);
        out.set(SHELL, Channel.YAW, -turn);
        out.set(SHELL, Channel.SCALE_X, (1.0f + wobble) / cloudSize);
        out.set(SHELL, Channel.SCALE_Y, (1.0f - 0.6f * wobble) / cloudSize);
        out.set(SHELL, Channel.SCALE_Z, (1.0f + wobble) / cloudSize);

        // Idle, the prongs only flicker now and then; striking, they crackle out at full length.
        float flicker = CreatureMotions.sin(t * 0.9f) > 0.93f ? 0.45f : 0.2f;
        for (int i = 0; i < BOLTS; i++) {
            float jitter = CreatureMotions.sin(t * 2.3f + i * 1.9f);
            float length = (flicker + 1.1f * charge) * alive;
            out.set(BOLT_PARTS[i], Channel.SCALE_Y, length);
            out.set(BOLT_PARTS[i], Channel.SCALE_X, BOLT_THICKNESS);
            out.set(BOLT_PARTS[i], Channel.SCALE_Z, BOLT_THICKNESS);
            out.set(BOLT_PARTS[i], Channel.ROLL, 0.35f * jitter);
            out.set(BOLT_TIPS[i], Channel.ROLL, -0.9f * jitter);
            if (length <= 0.0f) {
                CreatureMotions.scale(out, BOLT_PARTS[i], 0.0f);
            }
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("body", null, 0.0f, 12.0f, 0.0f)
                .part("cloud", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 20, -3, -1, -3, 6, 3, 6),
                        RigSpec.box(24, 20, -2, -3, -1, 4, 2, 4), RigSpec.box(24, 20, -3, -2, -3, 4, 2, 4))
                .part("shell", "cloud", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 0, -5, -5, -5, 10, 10, 10));
        for (int i = 0; i < BOLTS; i++) {
            double angle = i * 2.0 * Math.PI / BOLTS;
            spec.part("bolt_" + i, "body", (float) (Math.cos(angle) * BOLT_RING), 5.0f,
                    (float) (Math.sin(angle) * BOLT_RING), RigSpec.box(40, 20, -0.5f, 0, -0.5f, 1, 4, 1));
            spec.part("bolt_" + i + "_tip", "bolt_" + i, 0.0f, 4.0f, 0.0f,
                    RigSpec.box(44, 20, -0.5f, 0, -0.5f, 1, 3, 1));
        }
        return spec.build();
    }
}
