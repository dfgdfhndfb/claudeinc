package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Astral Guardian (Celestial Soap Core): a small round flying guardian of pearl film with a glowing core
 * inside and four crystal fragments circling it. It floats serenely, the fragments orbiting and the core
 * pulsing; firing (attack), the fragments gather in front and the core flares; raising its shield bubble over its
 * owner (special), the fragments fly wide and spin fast; dying, the fragments drift away and it fades.
 *
 * <p>The core is the body's first box and the rounded shell boxes follow, so the core shows through the shell.
 */
public final class AstralGuardianMotion {

    private static final int FRAGMENTS = 4;
    private static final float ORBIT = 7.5f;

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int[] FRAGMENT_PARTS = new int[FRAGMENTS];

    static {
        for (int i = 0; i < FRAGMENTS; i++) {
            FRAGMENT_PARTS[i] = RIG.part("fragment_" + i);
        }
    }

    private AstralGuardianMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float shot = Math.max(0.0f, CreatureMotions.strike(input.attack()));
        float shield = input.special() > 0.0f ? CreatureMotions.sin((float) Math.PI * (1.0f - input.special())) : 0.0f;
        float flinch = CreatureMotions.flinch(input.hurt());
        float death = input.death();
        float fade = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - death);

        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.05f) * 1.3f);
        out.set(BODY, Channel.ROLL, 0.2f * flinch);
        out.set(BODY, Channel.YAW, 0.15f * CreatureMotions.sin(t * 0.03f));
        float pulse = 1.0f + 0.05f * CreatureMotions.sin(t * 0.18f) + 0.15f * shot + 0.1f * shield;
        CreatureMotions.squash(out, BODY, pulse * fade, 0.03f * CreatureMotions.sin(t * 0.11f));

        for (int i = 0; i < FRAGMENTS; i++) {
            double angle = t * (0.05 + 0.25 * shield) + i * 2.0 * Math.PI / FRAGMENTS;
            float radius = ORBIT * (1.0f + 0.5f * shield + 1.5f * death) / Math.max(0.05f, fade);
            float gather = shot;
            double x = Math.cos(angle) * radius * (1.0f - gather);
            double z = Math.sin(angle) * radius * (1.0f - gather) - 6.0 * gather / Math.max(0.05f, fade);
            out.set(FRAGMENT_PARTS[i], Channel.X, (float) x);
            out.set(FRAGMENT_PARTS[i], Channel.Z, (float) z);
            out.set(FRAGMENT_PARTS[i], Channel.Y, CreatureMotions.sin(t * 0.09f + i * 1.6f) * 2.0f);
            out.set(FRAGMENT_PARTS[i], Channel.YAW, (float) angle * 2.0f);
        }
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("body", null, 0.0f, 10.0f, 0.0f, RigSpec.box(48, 0, -1.5f, -1.5f, -1.5f, 3, 3, 3),
                        RigSpec.box(0, 0, -4, -4, -4, 8, 8, 8), RigSpec.box(0, 16, -5, -3, -3, 10, 6, 6),
                        RigSpec.box(32, 16, -3, -5, -3, 6, 10, 6), RigSpec.box(0, 28, -3, -3, -5, 6, 6, 10));
        for (int i = 0; i < FRAGMENTS; i++) {
            spec.part("fragment_" + i, "body", 0.0f, 0.0f, 0.0f, RigSpec.box(32, 0, -1, -1.5f, -1, 2, 3, 2));
        }
        return spec.build();
    }
}
