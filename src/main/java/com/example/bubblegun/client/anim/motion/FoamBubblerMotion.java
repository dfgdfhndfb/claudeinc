package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;

/**
 * The Foam Bubbler (Foam Cauldron): a little pot on two stubby legs, boiling over with foam, with ring handles
 * for ears and a face on its belly. It waddles, rocking from side to side, bubbles rise out of its foam and pop;
 * it boils over in a big swell of foam to hit everything around, hops and clangs its handles to taunt enemies,
 * and when it dies it tips over and spills out.
 */
public final class FoamBubblerMotion {

    private static final int BUBBLES = 3;
    /** Where the bubbles start in the foam (x, y, z). */
    private static final float[][] BUBBLE_STARTS = {{2.0f, -2.5f, 1.0f}, {-2.0f, -2.0f, -1.5f}, {0.5f, -3.0f, 2.0f}};
    private static final float BUBBLE_RISE = 3.5f;

    /** The model (texture 64x64). */
    public static final RigSpec SPEC = buildSpec();
    public static final Rig RIG = SPEC.rig();

    private static final int POT = RIG.part("pot");
    private static final int RIM = RIG.part("rim");
    private static final int FOAM = RIG.part("foam");
    private static final int HANDLE_LEFT = RIG.part("handle_left");
    private static final int HANDLE_RIGHT = RIG.part("handle_right");
    private static final int LEG_LEFT = RIG.part("leg_left");
    private static final int LEG_RIGHT = RIG.part("leg_right");
    private static final int[] BUBBLE_PARTS = new int[BUBBLES];

    static {
        for (int i = 0; i < BUBBLES; i++) {
            BUBBLE_PARTS[i] = RIG.part("bubble_" + i);
        }
    }

    private FoamBubblerMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float walk = Math.min(1.0f, input.limbDistance());
        float phase = input.limbAngle() * 0.9f;
        float boil = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        float taunt = input.special() > 0.0f ? 1.0f - input.special() : 0.0f;
        float hop = input.special() > 0.0f ? CreatureMotions.sin((float) Math.PI * taunt) : 0.0f;
        float death = input.death();
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.6f) / 0.4f);

        float rock = CreatureMotions.sin(phase) * 0.14f * walk;
        out.set(POT, Channel.ROLL, rock + 0.3f * flinch + 1.45f * Math.min(1.0f, death * 1.8f));
        out.set(POT, Channel.Y, -Math.abs(CreatureMotions.sin(phase)) * 0.9f * walk - 3.0f * hop
                + 1.5f * Math.min(1.0f, death * 1.8f));
        CreatureMotions.squash(out, POT, size, -0.12f * Math.max(0.0f, boil) + 0.15f * hop);
        out.set(RIM, Channel.Y, -0.8f * Math.max(0.0f, boil));

        float simmer = 0.05f * CreatureMotions.sin(t * 0.21f);
        float spill = Math.min(1.0f, death * 2.0f);
        CreatureMotions.squash(out, FOAM, (1.0f + 0.55f * Math.max(0.0f, boil)) * (1.0f - 0.7f * spill),
                simmer + 0.4f * Math.max(0.0f, boil));
        for (int i = 0; i < BUBBLES; i++) {
            float cycle = fraction(t * 0.035f + i / (float) BUBBLES);
            out.set(BUBBLE_PARTS[i], Channel.Y, -cycle * BUBBLE_RISE);
            float bubble = cycle < 0.85f ? 0.55f + 0.6f * cycle : (1.0f - cycle) / 0.15f * 1.06f;
            CreatureMotions.scale(out, BUBBLE_PARTS[i], bubble * (1.0f - spill));
        }
        float clang = 0.7f * CreatureMotions.sin(taunt * (float) Math.PI * 4.0f) * hop;
        out.set(HANDLE_LEFT, Channel.ROLL, -0.15f * walk * CreatureMotions.sin(phase) + clang);
        out.set(HANDLE_RIGHT, Channel.ROLL, 0.15f * walk * CreatureMotions.sin(phase) - clang);

        float stride = CreatureMotions.cos(phase) * 0.9f * walk;
        out.set(LEG_LEFT, Channel.PITCH, stride);
        out.set(LEG_RIGHT, Channel.PITCH, -stride);
        out.set(LEG_LEFT, Channel.Y, -3.0f * hop);
        out.set(LEG_RIGHT, Channel.Y, -3.0f * hop);
        CreatureMotions.scale(out, LEG_LEFT, size);
        CreatureMotions.scale(out, LEG_RIGHT, size);
    }

    private static float fraction(float value) {
        return value - (float) Math.floor(value);
    }

    private static RigSpec buildSpec() {
        RigSpec.Builder spec = RigSpec.builder(64, 64)
                .part("pot", null, 0.0f, 17.0f, 0.0f, RigSpec.box(0, 0, -4, -4, -4, 8, 7, 8))
                .part("rim", "pot", 0.0f, -4.0f, 0.0f, RigSpec.box(0, 15, -5, -1, -5, 10, 2, 10))
                .part("foam", "pot", 0.0f, -5.0f, 0.0f, RigSpec.box(32, 0, -3.5f, -3, -3.5f, 7, 3, 7))
                .part("handle_left", "pot", 4.0f, -1.0f, 0.0f, RigSpec.box(48, 15, 0, -1, -1, 2, 2, 2))
                .part("handle_right", "pot", -4.0f, -1.0f, 0.0f, RigSpec.box(48, 15, -2, -1, -1, 2, 2, 2))
                .part("leg_left", null, 2.0f, 20.0f, 0.0f, RigSpec.box(0, 27, -1, 0, -1, 2, 4, 2))
                .part("leg_right", null, -2.0f, 20.0f, 0.0f, RigSpec.box(0, 27, -1, 0, -1, 2, 4, 2));
        for (int i = 0; i < BUBBLES; i++) {
            float[] start = BUBBLE_STARTS[i];
            spec.part("bubble_" + i, "foam", start[0], start[1], start[2],
                    RigSpec.box(40, 15, -1, -1, -1, 2, 2, 2));
        }
        return spec.build();
    }
}
