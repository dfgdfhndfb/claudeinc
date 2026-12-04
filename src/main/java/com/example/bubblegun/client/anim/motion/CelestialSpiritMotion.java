package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Celestial Spirit (Celestial Soap Core): a radiant star-shaped core with four rays, two tilted orbit rings
 * turning around it, three little stars circling it, and a pair of soap-film wings. It floats serenely with its
 * rays pulsing; firing, the core flares and the rays lengthen; calling a starfall, it rises with its wings
 * spread wide and its rings spinning fast; dying, the rings widen and drift away as the core fades.
 */
public final class CelestialSpiritMotion {

    private static final int STARS = 3;
    private static final float STAR_ORBIT = 8.0f;

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int RING_0 = RIG.part("ring_0");
    private static final int RING_1 = RIG.part("ring_1");
    private static final int WING_LEFT = RIG.part("wing_left");
    private static final int WING_RIGHT = RIG.part("wing_right");
    private static final int[] RAYS = {RIG.part("ray_up"), RIG.part("ray_down"), RIG.part("ray_left"),
        RIG.part("ray_right")};
    private static final int[] STAR_PARTS = new int[STARS];

    static {
        for (int i = 0; i < STARS; i++) {
            STAR_PARTS[i] = RIG.part("star_" + i);
        }
    }

    private CelestialSpiritMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float shot = Math.max(0.0f, CreatureMotions.strike(input.attack()));
        float flinch = CreatureMotions.flinch(input.hurt());
        float call = input.special() > 0.0f ? CreatureMotions.sin((float) Math.PI * (1.0f - input.special())) : 0.0f;
        float death = input.death();
        float fade = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - death);

        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.05f) * 1.2f - 3.0f * call);
        out.set(BODY, Channel.ROLL, 0.25f * flinch);
        out.set(BODY, Channel.YAW, t * 0.02f);
        float pulse = 1.0f + 0.08f * CreatureMotions.sin(t * 0.2f);
        CreatureMotions.scale(out, BODY, (pulse + 0.35f * shot) * fade);
        for (int i = 0; i < RAYS.length; i++) {
            float ray = 1.0f + 0.25f * CreatureMotions.sin(t * 0.2f + i * 1.57f) + 0.9f * shot + 0.5f * call;
            out.set(RAYS[i], i < 2 ? Channel.SCALE_Y : Channel.SCALE_X, ray);
        }

        float spin = t * 0.05f + call * 2.5f;
        float widen = 1.0f + 0.8f * death;
        out.set(RING_0, Channel.YAW, spin);
        out.set(RING_0, Channel.PITCH, 0.45f);
        out.set(RING_1, Channel.YAW, -spin * 0.8f);
        out.set(RING_1, Channel.ROLL, 0.9f);
        for (int ring : new int[] {RING_0, RING_1}) {
            out.set(ring, Channel.SCALE_X, widen / Math.max(0.05f, fade));
            out.set(ring, Channel.SCALE_Z, widen / Math.max(0.05f, fade));
            out.set(ring, Channel.SCALE_Y, 1.0f);
        }

        float flap = 0.2f * CreatureMotions.sin(t * 0.12f) + 0.9f * call;
        out.set(WING_LEFT, Channel.YAW, -0.5f - flap);
        out.set(WING_RIGHT, Channel.YAW, 0.5f + flap);
        out.set(WING_LEFT, Channel.ROLL, -0.4f * call);
        out.set(WING_RIGHT, Channel.ROLL, 0.4f * call);

        for (int i = 0; i < STARS; i++) {
            double angle = t * 0.06 + i * 2.0 * Math.PI / STARS;
            float orbit = STAR_ORBIT * (1.0f + 0.3f * call) / Math.max(0.05f, fade);
            out.set(STAR_PARTS[i], Channel.X, (float) (Math.cos(angle) * orbit));
            out.set(STAR_PARTS[i], Channel.Z, (float) (Math.sin(angle) * orbit));
            out.set(STAR_PARTS[i], Channel.Y, CreatureMotions.sin(t * 0.08f + i * 2.0f) * 2.0f);
            out.set(STAR_PARTS[i], Channel.YAW, (float) angle * 3.0f);
            out.set(STAR_PARTS[i], Channel.ROLL, 0.785f);
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("body", null, 0.0f, 10.0f, 0.0f, RigSpec.box(0, 0, -2.5f, -2.5f, -2.5f, 5, 5, 5))
                .part("ray_up", "body", 0.0f, -2.5f, 0.0f, RigSpec.box(20, 0, -0.5f, -3, -0.5f, 1, 3, 1))
                .part("ray_down", "body", 0.0f, 2.5f, 0.0f, RigSpec.box(20, 0, -0.5f, 0, -0.5f, 1, 3, 1))
                .part("ray_left", "body", 2.5f, 0.0f, 0.0f, RigSpec.box(24, 0, 0, -0.5f, -0.5f, 3, 1, 1))
                .part("ray_right", "body", -2.5f, 0.0f, 0.0f, RigSpec.box(24, 0, -3, -0.5f, -0.5f, 3, 1, 1))
                .part("wing_left", "body", 2.0f, -0.5f, 1.5f, RigSpec.box(40, 0, 0, -3, 0, 5, 6, 1))
                .part("wing_right", "body", -2.0f, -0.5f, 1.5f, RigSpec.box(40, 0, -5, -3, 0, 5, 6, 1));
        for (String ring : new String[] {"ring_0", "ring_1"}) {
            spec.part(ring, "body", 0.0f, 0.0f, 0.0f,
                    RigSpec.box(0, 10, -6, -0.5f, -6, 12, 1, 1), RigSpec.box(0, 10, -6, -0.5f, 5, 12, 1, 1),
                    RigSpec.box(0, 12, -6, -0.5f, -5, 1, 1, 10), RigSpec.box(0, 12, 5, -0.5f, -5, 1, 1, 10));
        }
        for (int i = 0; i < STARS; i++) {
            spec.part("star_" + i, "body", 0.0f, 0.0f, 0.0f, RigSpec.box(32, 0, -1, -1, -1, 2, 2, 2));
        }
        return spec.build();
    }
}
