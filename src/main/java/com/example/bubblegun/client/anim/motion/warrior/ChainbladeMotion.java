package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Serpent Chainblade: the handle in the main hand, the chain hanging from it with the sickle at its
 * end, swaying with the steps. Every move sends the blade out on its chain, so the arm drives the chain: a lash
 * from right to left and back, the arm whirling overhead for the spin, a throw and a hard pull back, a lash down
 * from overhead in the air, the charge with the arm whirling the chain overhead faster and faster, and Serpent
 * Bind (the throw, then both hands hauling on the chain). The block holds the chain taut between both hands.
 */
public final class ChainbladeMotion extends WeaponMotion {

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float REST_MAIN = -0.3f;
    /** At rest the chain hangs straight down from the handle. */
    private static final float REST_GRIP = -0.9f;
    private static final float REST_FIRST_PERSON_PITCH = 0.6f;
    /** Overhead whirls: the arm circles every this many ticks. */
    private static final float WHIRL_PERIOD = 6.0f;

    /** Declared after the constants above, which the constructor reads. */
    public static final ChainbladeMotion INSTANCE = new ChainbladeMotion();

    private ChainbladeMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.2f, 4, -1.2f, 8, -0.6f, 14, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 4, 0.6f, 8, -0.4f, 14, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.5f, 4, 0.4f, 8, -1.0f, 14, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.Y, keys(0, -10, 6, 2, 14, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.4f, 6, -0.4f, 14, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_1, lash(15, 1.0f), firstPersonLash(15, 1.0f));
        clips(WarriorMove.COMBO_2, lash(15, -1.0f), firstPersonLash(15, -1.0f));
        clips(WarriorMove.COMBO_3, whirl(21, 2, 15), firstPersonWhirl(21, 2, 15));
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 1, 0.6f, 3, -1.7f, 8, -1.5f,
                                11, -0.6f, 18, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 3, -2.0f, 8, -1.5f, 11, 2.0f, 18, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 1, -0.3f, 3, 0.25f, 11, -0.25f, 18, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, 0.0f, 11, 0.3f, 18, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.Z, keys(0, 0, 1, 3, 3, -9, 8, -8, 11, 4, 18, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 0.0f, 11, 0.3f,
                                18, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 15)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 1, -2.9f, 4, -0.6f, 9, -0.7f,
                                15, REST_MAIN))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 1, 1.2f, 4, -0.8f, 15, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 15)
                        .channel("item", Channel.Y, keys(0, 0, 1, 10, 4, -6, 9, -5, 15, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 1, 1.0f, 4, -0.8f,
                                15, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.CHARGE, chargeWhirl(), firstPersonWhirl(18, 0, 16));
        clips(WarriorMove.CHARGED, whirl(26, 3, 21), firstPersonWhirl(26, 3, 21));
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 30)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, 0.6f, 4, -1.75f, 10, -1.6f,
                                14, -0.4f, 22, -0.5f, 30, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 4, -2.0f, 10, -1.8f, 14, 2.5f, 22, 2.0f, 30, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, 0, 10, -1.5f, 14, -0.5f, 22, -0.6f, 30, 0))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 10, 0.5f, 30, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 2, -0.3f, 4, 0.25f, 14, -0.45f, 22, -0.4f, 30, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 0.0f, 14, 0.2f, 30, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 30)
                        .channel("item", Channel.Z, keys(0, 0, 2, 3, 4, -9, 10, -8, 14, 5, 22, 4, 30, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 0.0f, 14, 0.3f,
                                30, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 4)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -1.6f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 4, -0.55f))
                        .channel("support_arm", Channel.PITCH, keys(0, 0, 4, -1.6f))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 4, 0.55f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 0.0f))
                        .channel("item", Channel.YAW, keys(0, 0, 4, 1.4f))
                        .build(),
                Clip.builder(FIRST_PERSON, 4)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 0.1f))
                        .channel("item", Channel.YAW, keys(0, 0, 4, 1.4f))
                        .channel("item", Channel.Y, keys(0, 0, 4, 4))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.6f, 2, -1.7f, 8, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 2, -2.0f, 8, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.6f, 2, -1.7f, 8, 0))
                        .channel("support_arm", Channel.Z, keys(0, 0, 2, -2.0f, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.0f, 8, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 1.4f, 8, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("item", Channel.Z, keys(0, 0, 2, -5, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.1f, 8, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 1.4f, 8, 0))
                        .build());
        clips(WarriorMove.COUNTER, lash(13, 1.0f), firstPersonLash(13, 1.0f));
    }

    /**
     * A lash: the arm swings across at shoulder height, from its own side to the other ({@code side} 1) or back
     * ({@code -1}), the body turning with it.
     */
    private static Clip lash(float length, float side) {
        float swept = length * 0.55f;
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -1.5f, swept, -1.45f, length, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 2, 0.9f * side, swept, -1.0f * side, length, 0))
                .channel("body", Channel.YAW, keys(0, 0, 2, -0.35f * side, swept, 0.4f * side, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 2, 0.1f, swept, 0.0f, length, REST_GRIP))
                .build();
    }

    private static Clip firstPersonLash(float length, float side) {
        float swept = length * 0.55f;
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.X, keys(0, 0, 2, 6 * side, swept, -9 * side, length, 0))
                .channel("item", Channel.YAW, keys(0, 0, 2, -0.8f * side, swept, 1.1f * side, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 2, 0.0f, swept, 0.0f,
                        length, REST_FIRST_PERSON_PITCH))
                .build();
    }

    /**
     * The arm whirling the chain overhead between {@code from} and {@code to}, then lowering it back to rest
     * ({@code to} must leave at least two ticks before the end).
     */
    private static Clip whirl(float length, float from, float to) {
        if (to > length - 2.0f || from >= to) {
            throw new IllegalArgumentException("bad whirl " + from + ".." + to + " in " + length);
        }
        float raised = Math.max(from, 1.0f);
        float settle = to + 1.0f;
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, raised, -2.6f, to, -2.6f, settle, -1.0f,
                        length, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(circling(from, to, length)))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, raised, 0.2f, to, 0.2f, length, REST_GRIP))
                .build();
    }

    /** The charge: the arm raised and whirling the chain overhead, and held there while the charge lasts. */
    private static Clip chargeWhirl() {
        float length = 18.0f;
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -2.6f, length, -2.6f))
                .channel("main_arm", Channel.YAW, keys(circling(0, length - 1.0f, length)))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, 0.2f, length, 0.2f))
                .build();
    }

    /**
     * Keys of the arm's yaw swinging from side to side (one swing per half {@link #WHIRL_PERIOD}) between
     * {@code from} and {@code to}, still at the start, at {@code to} and at the clip's end.
     */
    private static float[] circling(float from, float to, float length) {
        int swings = Math.max(2, Math.round((to - from) / WHIRL_PERIOD) * 2);
        float[] keys = new float[(swings + 3) * 2];
        int key = 0;
        keys[key++] = 0;
        keys[key++] = 0;
        for (int i = 0; i < swings; i++) {
            keys[key++] = from + (to - from) * (i + 0.5f) / swings;
            keys[key++] = i % 2 == 0 ? 0.6f : -0.6f;
        }
        keys[key++] = to;
        keys[key++] = 0;
        keys[key++] = length;
        keys[key] = 0;
        return keys;
    }

    private static Clip firstPersonWhirl(float length, float from, float to) {
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.Y, keys(0, 0, Math.max(from, 1), 9, to, 9, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, Math.max(from, 1), 0.6f, to, 0.6f,
                        length, REST_FIRST_PERSON_PITCH))
                .build();
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.3f);
        out.set(MAIN, Channel.PITCH, (input.sprinting() ? 0.5f : REST_MAIN) + sway);
        out.set(SUPPORT, Channel.PITCH, -sway);
        // The chain swings like a pendulum behind the arm.
        out.set(GRIP, Channel.PITCH, REST_GRIP - sway * 0.5f);
        out.set(GRIP, Channel.ROLL, (float) Math.sin(input.time() * 0.1f) * 0.08f);
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.08f) * 0.35f;
        float step = stride(input, WALK_FREQUENCY, 1.2f);
        out.set(ITEM, Channel.PITCH, REST_FIRST_PERSON_PITCH + step * 0.05f);
        out.set(ITEM, Channel.Y, (input.sprinting() ? -3.0f : 0.0f) + bob + Math.abs(step) * 0.6f);
        out.set(ITEM, Channel.ROLL, (float) Math.sin(input.time() * 0.1f) * 0.08f);
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // The handle sits low and out to the side, the chain and blade hanging forward below the crosshair.
        out.add(ITEM, Channel.Y, -2.0f);
        out.add(ITEM, Channel.X, 2.5f);
        out.add(ITEM, Channel.Z, -3.0f);
    }

    @Override
    protected float bladeOrientation() {
        // The sickle flies on its chain: its swings are shaped by the throw, not the wrist.
        return 0.0f;
    }

    @Override
    public float firstPersonScale() {
        // A touch smaller in first person.
        return 0.9f;
    }
}
