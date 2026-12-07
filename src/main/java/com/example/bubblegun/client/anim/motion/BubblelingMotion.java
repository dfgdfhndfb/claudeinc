package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Bubbleling (Bubble Wand): a two-layer soap bubble — an iridescent film over a dense glowing core, with
 * two counter-rotating film swirls inside, a ring of six foam beads on its equator and two satellite bubbles
 * on orbits. It bobs in the air, lags its core like jelly, flattens and puffs when it shoots, flinches when
 * hit, and swells, scatters its satellites and pops when it dies.
 */
public final class BubblelingMotion {

    /** The model (texture 64x32). Symmetric beads and satellites deliberately share their UV rectangles. */
    public static final RigSpec SPEC = RigSpec.builder(64, 32)
            .part("body", null, 0.0f, 18.0f, 0.0f, RigSpec.box(0, 0, -3, -3, -3, 6, 6, 6))
            .part("bulge_x", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(0, 12, -4, -2, -2, 8, 4, 4))
            .part("bulge_y", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(24, 0, -2, -4, -2, 4, 8, 4))
            .part("bulge_z", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(24, 12, -2, -2, -4, 4, 4, 8))
            .part("core", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(40, 0, -1.5f, -1.5f, -1.5f, 3, 3, 3))
            .part("film_a", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(48, 12, -1.5f, -1.5f, -0.5f, 3, 3, 1))
            .part("film_b", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(48, 12, -1.5f, -1.5f, -0.5f, 3, 3, 1))
            .part("ring", "body", 0.0f, 0.0f, 0.0f,
                    RigSpec.box(56, 4, 3.7f, -0.5f, -0.5f, 1, 1, 1),
                    RigSpec.box(56, 4, 1.6f, -0.5f, 3.14f, 1, 1, 1),
                    RigSpec.box(56, 4, -2.6f, -0.5f, 3.14f, 1, 1, 1),
                    RigSpec.box(56, 4, -4.7f, -0.5f, -0.5f, 1, 1, 1),
                    RigSpec.box(56, 4, -2.6f, -0.5f, -4.14f, 1, 1, 1),
                    RigSpec.box(56, 4, 1.6f, -0.5f, -4.14f, 1, 1, 1))
            .part("orbit_0", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(56, 0, 4.0f, -3.0f, -1, 2, 2, 2))
            .part("orbit_1", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(56, 0, -6.0f, 1.0f, -1, 2, 2, 2))
            .part("tail_0", "body", 0.0f, 1.0f, 3.5f, RigSpec.box(0, 24, -1, -1, 0, 2, 2, 2))
            .part("tail_1", "tail_0", 0.0f, 0.0f, 2.0f, RigSpec.box(8, 24, -0.5f, -0.5f, 0, 1, 1, 1))
            .part("tail_2", "tail_1", 0.0f, 0.0f, 1.0f, RigSpec.box(8, 26, -0.5f, -0.5f, 0, 1, 1, 1))
            .part("drip", "body", 0.0f, 3.0f, 0.0f, RigSpec.box(12, 24, -0.5f, 0.0f, -0.5f, 1, 2, 1))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BODY = RIG.part("body");
    private static final int CORE = RIG.part("core");
    private static final int FILM_A = RIG.part("film_a");
    private static final int FILM_B = RIG.part("film_b");
    private static final int RING = RIG.part("ring");
    private static final int ORBIT_0 = RIG.part("orbit_0");
    private static final int ORBIT_1 = RIG.part("orbit_1");
    private static final int DRIP = RIG.part("drip");
    private static final int[] TAIL = {RIG.part("tail_0"), RIG.part("tail_1"), RIG.part("tail_2")};

    private BubblelingMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float size = CreatureMotions.deathSize(input.death());
        float puff = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());

        out.set(BODY, Channel.Y, CreatureMotions.sin(t * 0.12f) * 1.0f);
        CreatureMotions.squash(out, BODY, size, -0.22f * puff + 0.04f * CreatureMotions.sin(t * 0.2f));
        out.set(BODY, Channel.ROLL, 0.4f * flinch + 0.08f * CreatureMotions.sin(t * 0.07f));
        out.set(BODY, Channel.PITCH, (float) Math.toRadians(input.headPitch()) * 0.4f - 0.2f * puff);

        // The core lags behind the film, like jelly inside a bubble.
        out.set(CORE, Channel.YAW, -0.25f * CreatureMotions.sin(t * 0.12f - 0.9f));
        out.set(CORE, Channel.PITCH, 0.12f * CreatureMotions.sin(t * 0.09f - 1.2f) + 0.25f * puff);
        CreatureMotions.scale(out, CORE, 1.0f + 0.06f * CreatureMotions.sin(t * 0.18f) + 0.18f * puff);

        // Two film swirls turning against each other.
        out.set(FILM_A, Channel.YAW, t * 0.035f);
        out.set(FILM_B, Channel.YAW, (float) (Math.PI / 2.0) - t * 0.028f);
        out.set(FILM_A, Channel.ROLL, 0.2f * CreatureMotions.sin(t * 0.05f));
        out.set(FILM_B, Channel.ROLL, -0.2f * CreatureMotions.sin(t * 0.05f));

        // The bead ring spins up and widens on a shot.
        out.set(RING, Channel.YAW, t * 0.09f + 1.2f * puff);
        out.set(RING, Channel.PITCH, 0.18f * CreatureMotions.sin(t * 0.06f));
        CreatureMotions.scale(out, RING, 1.0f + 0.12f * puff + 0.05f * CreatureMotions.sin(t * 0.15f));

        // Satellites orbit out of phase and scatter as the bubble pops.
        out.set(ORBIT_0, Channel.YAW, t * 0.055f);
        out.set(ORBIT_1, Channel.YAW, 2.1f - t * 0.041f);
        out.set(ORBIT_0, Channel.PITCH, 0.35f * CreatureMotions.sin(t * 0.05f));
        out.set(ORBIT_1, Channel.PITCH, -0.3f * CreatureMotions.sin(t * 0.043f));
        float spread = 1.0f + 0.35f * (1.0f - size) + 0.15f * puff;
        CreatureMotions.scale(out, ORBIT_0, spread);
        CreatureMotions.scale(out, ORBIT_1, spread);

        for (int i = 0; i < TAIL.length; i++) {
            float wag = CreatureMotions.sin(t * 0.45f - i * 0.8f) * (0.35f + 0.15f * i);
            out.set(TAIL[i], Channel.YAW, wag);
            out.set(TAIL[i], Channel.PITCH, 0.15f * CreatureMotions.sin(t * 0.3f - i * 0.6f) + 0.2f * puff);
        }

        // The hanging drop swings and stretches.
        out.set(DRIP, Channel.PITCH, 0.25f * CreatureMotions.sin(t * 0.11f - 0.7f));
        out.set(DRIP, Channel.ROLL, 0.2f * CreatureMotions.sin(t * 0.13f));
        out.set(DRIP, Channel.SCALE_Y, 1.0f + 0.25f * CreatureMotions.sin(t * 0.16f) + 0.3f * puff);
    }
}
