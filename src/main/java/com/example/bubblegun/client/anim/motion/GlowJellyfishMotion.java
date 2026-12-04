package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Glow Jellyfish (Jellyfish Lantern): a small slender jellyfish, unlike the summoner's first ones. A little
 * see-through bell with a rim, a glowing core hanging under it like a lantern bulb, and four very long thin
 * tentacles that trail and sway slowly. It floats calmly, pulses gently, and when it zaps, the bell contracts,
 * the core flares and the tentacles flick up.
 */
public final class GlowJellyfishMotion {

    public static final int TENTACLES = 4;
    public static final int SEGMENTS = 4;
    private static final int SEGMENT_LENGTH = 3;
    private static final float RING = 2.0f;

    /** The model (texture 64x32). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int BELL = RIG.part("bell");
    private static final int CORE = RIG.part("core");
    private static final int[][] SEGMENT_PARTS = new int[TENTACLES][SEGMENTS];

    static {
        for (int i = 0; i < TENTACLES; i++) {
            for (int k = 0; k < SEGMENTS; k++) {
                SEGMENT_PARTS[i][k] = RIG.part(segmentName(i, k));
            }
        }
    }

    private GlowJellyfishMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float size = CreatureMotions.deathSize(input.death());
        float zap = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        float pulse = CreatureMotions.sin(t * 0.18f);
        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.07f) * 1.2f);
        out.set(BODY, Channel.ROLL, 0.3f * flinch);
        CreatureMotions.scale(out, BODY, size);
        CreatureMotions.squash(out, BELL, 1.0f, 0.06f * pulse + 0.25f * Math.max(0.0f, zap));
        CreatureMotions.scale(out, CORE, 1.0f + 0.12f * pulse + 0.6f * Math.max(0.0f, zap));
        float spread = 0.05f + 0.6f * Math.max(0.0f, zap) + 0.3f * flinch;
        for (int i = 0; i < TENTACLES; i++) {
            float angle = (float) (i * Math.PI / 2.0 + Math.PI / 4.0);
            float cos = CreatureMotions.cos(angle);
            float sin = CreatureMotions.sin(angle);
            for (int k = 0; k < SEGMENTS; k++) {
                float wave = 0.12f * CreatureMotions.sin(t * 0.12f + i * 1.6f - k * 0.7f) * (0.5f + 0.5f * k);
                float bend = (k == 0 ? spread : 0.0f) + wave;
                out.set(SEGMENT_PARTS[i][k], Channel.PITCH, sin * bend);
                out.set(SEGMENT_PARTS[i][k], Channel.ROLL, -cos * bend);
            }
        }
    }

    /** Name of a tentacle segment part. */
    public static String segmentName(int tentacle, int segment) {
        return "tentacle_" + tentacle + "_" + segment;
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 32)
                .part("body", null, 0.0f, 10.0f, 0.0f)
                .part("bell", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 0, -3, -3, -3, 6, 3, 6),
                        RigSpec.box(24, 0, -2, -5, -2, 4, 2, 4))
                .part("rim", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 9, -3.5f, 0, -3.5f, 7, 1, 7))
                .part("core", "body", 0.0f, 2.0f, 0.0f, RigSpec.box(40, 0, -1, -1, -1, 2, 2, 2));
        for (int i = 0; i < TENTACLES; i++) {
            double angle = i * Math.PI / 2.0 + Math.PI / 4.0;
            spec.part(segmentName(i, 0), "body", (float) (Math.cos(angle) * RING), 1.0f,
                    (float) (Math.sin(angle) * RING), segmentBox(0));
            for (int k = 1; k < SEGMENTS; k++) {
                spec.part(segmentName(i, k), segmentName(i, k - 1), 0.0f, SEGMENT_LENGTH, 0.0f, segmentBox(k));
            }
        }
        return spec.build();
    }

    private static RigSpec.Cuboid segmentBox(int segment) {
        return RigSpec.box(48 + 4 * segment, 0, -0.5f, 0, -0.5f, 1, SEGMENT_LENGTH, 1);
    }
}
