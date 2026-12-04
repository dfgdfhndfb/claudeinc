package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Bubble Kraken (Abyssal Bubble Egg): a little floating kraken with a rounded dark pearl mantle, big glowing
 * eyes, six short rounded tentacles below and two long grabbing arms in front. Its tentacles wave in a rippling
 * wave and its mantle pulses as it swims; to grab (attack) its arms shoot forward and curl; while holding prey
 * (special, 0..1 hold amount) the arms stay curled and squeeze; dying, it deflates with its tentacles going limp.
 */
public final class BubbleKrakenMotion {

    private static final int TENTACLES = 6;
    private static final int SEGMENTS = 3;
    private static final int ARM_SEGMENTS = 3;
    private static final float TENTACLE_RING = 2.6f;

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int MANTLE = RIG.part("mantle");
    private static final int EYE_LEFT = RIG.part("eye_left");
    private static final int EYE_RIGHT = RIG.part("eye_right");
    private static final int[][] TENTACLE_PARTS = new int[TENTACLES][SEGMENTS];
    private static final int[][] ARM_PARTS = new int[2][ARM_SEGMENTS];

    static {
        for (int i = 0; i < TENTACLES; i++) {
            for (int s = 0; s < SEGMENTS; s++) {
                TENTACLE_PARTS[i][s] = RIG.part("tentacle_" + i + "_" + s);
            }
        }
        for (int side = 0; side < 2; side++) {
            for (int s = 0; s < ARM_SEGMENTS; s++) {
                ARM_PARTS[side][s] = RIG.part(armName(side, s));
            }
        }
    }

    private BubbleKrakenMotion() {
    }

    private static String armName(int side, int segment) {
        return (side == 0 ? "arm_left_" : "arm_right_") + segment;
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float swim = Math.min(1.0f, input.limbDistance());
        float reach = Math.max(0.0f, CreatureMotions.strike(input.attack()));
        float hold = Math.min(1.0f, Math.max(0.0f, input.special()));
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.4f) / 0.6f);
        float limp = Math.min(1.0f, death * 2.0f);

        float pulse = CreatureMotions.sin(t * (0.16f + 0.1f * swim));
        out.set(MANTLE, Channel.Y, CreatureMotions.sin(t * 0.07f) * 1.0f + 3.0f * death);
        out.set(MANTLE, Channel.PITCH, 0.25f * swim + 0.2f * reach);
        out.set(MANTLE, Channel.ROLL, 0.25f * flinch);
        out.set(MANTLE, Channel.SCALE_X, size * (1.0f + 0.06f * pulse));
        out.set(MANTLE, Channel.SCALE_Z, size * (1.0f + 0.06f * pulse));
        out.set(MANTLE, Channel.SCALE_Y, size * (1.0f - 0.08f * pulse - 0.3f * limp));
        float blink = CreatureMotions.sin(t * 0.05f) > 0.97f ? 0.15f : 1.0f;
        out.set(EYE_LEFT, Channel.SCALE_Y, blink * (1.0f + 0.2f * hold));
        out.set(EYE_RIGHT, Channel.SCALE_Y, blink * (1.0f + 0.2f * hold));

        for (int i = 0; i < TENTACLES; i++) {
            double angle = i * 2.0 * Math.PI / TENTACLES;
            for (int s = 0; s < SEGMENTS; s++) {
                float wave = CreatureMotions.sin(t * 0.2f - s * 0.9f - i * 0.5f) * (0.25f + 0.1f * s) * (1.0f - limp);
                float splay = (s == 0 ? 0.35f : 0.0f) + wave + 0.4f * swim * (s == 0 ? 1.0f : 0.3f);
                out.set(TENTACLE_PARTS[i][s], Channel.PITCH, (float) (-Math.sin(angle) * splay));
                out.set(TENTACLE_PARTS[i][s], Channel.ROLL, (float) (Math.cos(angle) * splay));
            }
        }
        for (int side = 0; side < 2; side++) {
            float sign = side == 0 ? 1.0f : -1.0f;
            float idle = CreatureMotions.sin(t * 0.12f + side * 1.7f) * 0.2f;
            // Arms hang forward and down; a grab swings them out ahead and curls their tips; holding keeps them
            // curled.
            float forward = -0.4f - 1.1f * reach - 0.8f * hold;
            out.set(ARM_PARTS[side][0], Channel.PITCH, forward + idle);
            out.set(ARM_PARTS[side][0], Channel.ROLL, sign * (0.15f - 0.2f * hold));
            for (int s = 1; s < ARM_SEGMENTS; s++) {
                float curl = -0.25f * s * (reach + 1.6f * hold) + 0.15f * idle;
                out.set(ARM_PARTS[side][s], Channel.PITCH, curl * (1.0f - limp));
            }
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("mantle", null, 0.0f, 10.0f, 0.0f, RigSpec.box(0, 0, -4, -8, -4, 8, 8, 8),
                        RigSpec.box(32, 0, -3, -10, -3, 6, 2, 6))
                .part("eye_left", "mantle", 2.0f, -4.0f, -4.0f, RigSpec.box(56, 0, -1.5f, -1.5f, -1, 3, 3, 1))
                .part("eye_right", "mantle", -2.0f, -4.0f, -4.0f, RigSpec.box(56, 0, -1.5f, -1.5f, -1, 3, 3, 1));
        for (int i = 0; i < TENTACLES; i++) {
            double angle = i * 2.0 * Math.PI / TENTACLES;
            String parent = "mantle";
            for (int s = 0; s < SEGMENTS; s++) {
                String name = "tentacle_" + i + "_" + s;
                boolean first = s == 0;
                spec.part(name, parent, first ? (float) (Math.cos(angle) * TENTACLE_RING) : 0.0f,
                        first ? 0.0f : 3.0f, first ? (float) (Math.sin(angle) * TENTACLE_RING) + 0.5f : 0.0f,
                        s < SEGMENTS - 1 ? RigSpec.box(8 * s, 16, -1, 0, -1, 2, 3, 2)
                                : RigSpec.box(16, 16, -0.5f, 0, -0.5f, 1, 3, 1));
                parent = name;
            }
        }
        for (int side = 0; side < 2; side++) {
            String parent = "mantle";
            for (int s = 0; s < ARM_SEGMENTS; s++) {
                String name = armName(side, s);
                boolean first = s == 0;
                spec.part(name, parent, first ? (side == 0 ? 2.0f : -2.0f) : 0.0f, first ? -0.5f : 4.0f,
                        first ? -3.0f : 0.0f, s < ARM_SEGMENTS - 1 ? RigSpec.box(20, 16, -1, 0, -1, 2, 4, 2)
                                : RigSpec.box(28, 16, -0.5f, 0, -0.5f, 1, 4, 1));
                parent = name;
            }
        }
        return spec.build();
    }
}
