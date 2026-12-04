package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Track;

/** Motion pieces shared by the summoner-expansion creatures. */
final class CreatureMotions {

    /** Size over a soap creature's death (0..1): it swells a little, then shrinks away as it pops. */
    private static final Track DEATH_SIZE = Track.builder().key(0, 1.0f).key(0.35f, 1.3f, Ease.SINE_OUT)
            .key(1.0f, 0.0f, Ease.QUAD_IN).build();
    /** A sharp flinch that wobbles out (hurt 1..0 as progress 0..1). */
    private static final Track FLINCH = Track.builder().key(0, 0.0f).key(0.12f, 1.0f, Ease.QUAD_OUT)
            .key(0.45f, -0.35f).key(0.7f, 0.12f).key(1.0f, 0.0f).build();
    /** A quick wind-up and strike (attack 1..0 as progress 0..1). */
    private static final Track STRIKE = Track.builder().key(0, 0.0f).key(0.25f, -0.4f).key(0.45f, 1.0f, Ease.BACK_OUT)
            .key(1.0f, 0.0f).build();

    private CreatureMotions() {
    }

    /** Uniform scale of a popping creature. */
    static float deathSize(float death) {
        return death <= 0.0f ? 1.0f : DEATH_SIZE.sample(Math.min(1.0f, death));
    }

    /** Flinch amount, -0.35..1, from the hurt value. */
    static float flinch(float hurt) {
        return hurt <= 0.0f ? 0.0f : FLINCH.sample(1.0f - hurt);
    }

    /** Strike amount, -0.4..1, from the attack value: a wind-up, the hit, and back. */
    static float strike(float attack) {
        return attack <= 0.0f ? 0.0f : STRIKE.sample(1.0f - attack);
    }

    /** Scales a part uniformly. */
    static void scale(Pose pose, int part, float size) {
        pose.set(part, Channel.SCALE_X, size);
        pose.set(part, Channel.SCALE_Y, size);
        pose.set(part, Channel.SCALE_Z, size);
    }

    /** Squashes a part: taller by {@code amount}, wider to keep the volume. */
    static void squash(Pose pose, int part, float size, float amount) {
        float height = 1.0f + amount;
        float width = 1.0f / (float) Math.sqrt(Math.max(0.2f, height));
        pose.set(part, Channel.SCALE_X, size * width);
        pose.set(part, Channel.SCALE_Y, size * height);
        pose.set(part, Channel.SCALE_Z, size * width);
    }

    static float sin(float value) {
        return (float) Math.sin(value);
    }

    static float cos(float value) {
        return (float) Math.cos(value);
    }
}
