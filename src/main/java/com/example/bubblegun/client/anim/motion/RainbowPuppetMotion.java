package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.Track;

/**
 * The Rainbow Puppet (Rainbow Marionette): a little jester marionette in rainbow patches, hanging by three
 * strings from a floating control bar. It dances jerkily like a puppet, flings both arms forward to cast its
 * rainbow strings, spins on its strings for its tangle spell, and when it dies its strings snap and it drops
 * limp.
 */
public final class RainbowPuppetMotion {

    /** Length of a string box, in pixels. */
    private static final float STRING_LENGTH = 16.0f;
    /** Strings are drawn this thin. */
    private static final float STRING_THICKNESS = 0.35f;
    private static final float BAR_Y = 1.5f;
    private static final float SHOULDER_Y = 13.5f;
    private static final float ARM_LENGTH = 4.0f;
    private static final float HEAD_TOP_Y = 9.0f;
    /** A spin of the whole puppet with a little overshoot (special 1..0 as progress 0..1). */
    private static final Track SPIN = Track.builder().key(0, 0.0f).key(0.75f, 1.05f, Ease.QUAD_OUT)
            .key(1.0f, 1.0f).build();

    /** The model (texture 64x32). */
    public static final RigSpec SPEC = RigSpec.builder(64, 32)
            .part("bar", null, 0.0f, 1.0f, 0.0f, RigSpec.box(0, 0, -5, -0.5f, -0.5f, 10, 1, 1))
            .part("string_left", "bar", 3.5f, 0.5f, 0.0f, RigSpec.box(0, 4, -0.5f, 0, -0.5f, 1, 16, 1))
            .part("string_right", "bar", -3.5f, 0.5f, 0.0f, RigSpec.box(0, 4, -0.5f, 0, -0.5f, 1, 16, 1))
            .part("string_head", "bar", 0.0f, 0.5f, 0.0f, RigSpec.box(0, 4, -0.5f, 0, -0.5f, 1, 16, 1))
            .part("body", null, 0.0f, 13.0f, 0.0f, RigSpec.box(8, 4, -2, 0, -1, 4, 5, 2))
            .part("head", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(20, 4, -2, -4, -2, 4, 4, 4))
            .part("hat", "head", 0.0f, -4.0f, 0.0f, RigSpec.box(36, 4, -1.5f, -2, -1.5f, 3, 2, 3),
                    RigSpec.box(48, 4, -0.5f, -3, -0.5f, 1, 1, 1))
            .part("ruff", "body", 0.0f, 0.0f, 0.0f, RigSpec.box(16, 22, -2.5f, -0.5f, -1.5f, 5, 1, 3))
            .part("arm_left", "body", 2.5f, 0.5f, 0.0f, RigSpec.box(0, 22, 0, 0, -0.5f, 1, 4, 1))
            .part("arm_right", "body", -2.5f, 0.5f, 0.0f, RigSpec.box(4, 22, -1, 0, -0.5f, 1, 4, 1))
            .part("leg_left", "body", 1.0f, 5.0f, 0.0f, RigSpec.box(8, 22, -0.5f, 0, -0.5f, 1, 4, 1))
            .part("leg_right", "body", -1.0f, 5.0f, 0.0f, RigSpec.box(12, 22, -0.5f, 0, -0.5f, 1, 4, 1))
            .build();
    public static final Rig RIG = SPEC.rig();

    private static final int BAR = RIG.part("bar");
    private static final int STRING_LEFT = RIG.part("string_left");
    private static final int STRING_RIGHT = RIG.part("string_right");
    private static final int STRING_HEAD = RIG.part("string_head");
    private static final int BODY = RIG.part("body");
    private static final int HEAD = RIG.part("head");
    private static final int HAT = RIG.part("hat");
    private static final int ARM_LEFT = RIG.part("arm_left");
    private static final int ARM_RIGHT = RIG.part("arm_right");
    private static final int LEG_LEFT = RIG.part("leg_left");
    private static final int LEG_RIGHT = RIG.part("leg_right");

    private RainbowPuppetMotion() {
    }

    /** Sets the pose for this moment. */
    public static void pose(CreatureInput input, Pose out) {
        out.reset();
        float t = input.time();
        float cast = CreatureMotions.strike(input.attack());
        float flinch = CreatureMotions.flinch(input.hurt());
        float spin = input.special() > 0.0f ? SPIN.sample(1.0f - input.special()) : 0.0f;
        float death = input.death();
        float snapped = Math.min(1.0f, death * 4.0f);
        float fall = death * death * 7.0f;
        float size = death <= 0.0f ? 1.0f : Math.max(0.0f, 1.0f - Math.max(0.0f, death - 0.55f) / 0.45f);

        float bob = CreatureMotions.sin(t * 0.08f) * 1.0f;
        // Puppets move in little jerks: the dance runs through a stepped, softened beat.
        float beat = jerk(t * 0.11f);
        out.set(BAR, Channel.Y, bob);
        out.set(BAR, Channel.ROLL, 0.12f * beat + 0.2f * flinch);
        CreatureMotions.scale(out, BAR, size);
        out.set(BODY, Channel.Y, bob + fall);
        out.set(BODY, Channel.ROLL, 0.1f * beat + 0.35f * flinch + 0.5f * snapped);
        out.set(BODY, Channel.YAW, spin * (float) Math.PI * 2.0f);
        out.set(BODY, Channel.PITCH, -0.15f * Math.max(0.0f, cast));
        CreatureMotions.scale(out, BODY, size);
        out.set(HEAD, Channel.ROLL, -0.2f * beat);
        out.set(HAT, Channel.ROLL, 0.3f * beat + 0.2f * CreatureMotions.sin(t * 0.3f));

        float limp = snapped;
        float armLeft = lerp(-0.5f * beat - 1.5f * Math.max(0.0f, cast) + 0.2f * flinch, 0.1f, limp);
        float armRight = lerp(0.5f * beat - 1.5f * Math.max(0.0f, cast) + 0.2f * flinch, 0.1f, limp);
        out.set(ARM_LEFT, Channel.PITCH, armLeft);
        out.set(ARM_RIGHT, Channel.PITCH, armRight);
        out.set(ARM_LEFT, Channel.ROLL, lerp(-0.3f - 0.2f * Math.abs(beat), -0.05f, limp));
        out.set(ARM_RIGHT, Channel.ROLL, lerp(0.3f + 0.2f * Math.abs(beat), 0.05f, limp));
        out.set(LEG_LEFT, Channel.PITCH, lerp(0.6f * beat, 0.0f, limp));
        out.set(LEG_RIGHT, Channel.PITCH, lerp(-0.6f * beat, 0.0f, limp));

        string(out, STRING_LEFT, armLeft, snapped);
        string(out, STRING_RIGHT, armRight, snapped);
        float headLength = (HEAD_TOP_Y - BAR_Y) / STRING_LENGTH;
        out.set(STRING_HEAD, Channel.SCALE_X, STRING_THICKNESS);
        out.set(STRING_HEAD, Channel.SCALE_Z, STRING_THICKNESS);
        out.set(STRING_HEAD, Channel.SCALE_Y, headLength * (1.0f - snapped));
    }

    /** Points a string from the bar to the hand of an arm at {@code armPitch}; snapped strings shrink away. */
    private static void string(Pose out, int string, float armPitch, float snapped) {
        float handY = SHOULDER_Y + ARM_LENGTH * CreatureMotions.cos(armPitch);
        float handZ = ARM_LENGTH * CreatureMotions.sin(armPitch);
        float dy = handY - BAR_Y;
        float length = (float) Math.hypot(dy, handZ);
        out.set(string, Channel.PITCH, (float) Math.atan2(handZ, dy));
        out.set(string, Channel.SCALE_X, STRING_THICKNESS);
        out.set(string, Channel.SCALE_Z, STRING_THICKNESS);
        out.set(string, Channel.SCALE_Y, length / STRING_LENGTH * (1.0f - snapped));
    }

    /** A dance beat that holds still, then snaps to the next position: -1..1. */
    private static float jerk(float x) {
        float step = (float) Math.floor(x);
        float local = x - step;
        float eased = local < 0.6f ? 0.0f : Ease.QUAD_IN_OUT.apply((local - 0.6f) / 0.4f);
        float from = CreatureMotions.sin(step * 2.1f);
        float to = CreatureMotions.sin((step + 1.0f) * 2.1f);
        return from + (to - from) * eased;
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
