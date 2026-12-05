package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Abyssal Glaive: the long pole is held two-handed and diagonally upright at rest, swung in wide
 * level arcs with the whole body behind it. Moves: a sweep from right to left, an overhead chop, a full whirl,
 * a long thrust, a downward air slash, a charge with the glaive raised behind the head released in a spinning
 * cleave, the Abyssal Crescent (a deep wind-up and a fast wide sweep), the shaft held across the body to block,
 * and a quick diagonal counter.
 */
public final class GlaiveMotion extends WeaponMotion {

    public static final GlaiveMotion INSTANCE = new GlaiveMotion();

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float REST_GRIP = 0.65f;
    private static final float SPRINT_GRIP = -0.55f;
    private static final float WHIRL_START = 4.0f;
    private static final float WHIRL_END = 14.0f;
    private static final float CLEAVE_START = 2.0f;
    private static final float CLEAVE_END = 10.0f;

    private GlaiveMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, 0.5f).key(6, -2.2f, Ease.CUBIC_OUT)
                                .key(16, -0.55f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, 0.2f).key(8, -1.8f).key(16, -0.9f))
                        .channel("body", Channel.YAW, k -> k.key(0, -0.35f).key(8, 0.1f).key(16, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, 2.6f).key(6, -0.4f, Ease.CUBIC_OUT)
                                .key(10, 1.4f).key(16, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.Y, k -> k.key(0, -12.0f).key(8, 2.0f, Ease.BACK_OUT).key(16, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, -1.0f).key(8, 0.35f).key(16, 0.0f))
                        .channel("item", Channel.ROLL, k -> k.key(0, 1.2f).key(10, -0.2f).key(16, 0.0f))
                        .build());
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.6f).key(4, -1.35f).key(6, -1.45f)
                                .key(14, -0.6f))
                        .channel("main_arm", Channel.YAW, k -> k.key(0, -0.15f).key(4, 0.65f, Ease.CUBIC_OUT)
                                .key(6, -0.95f, Ease.CUBIC_IN).key(9, -1.05f).key(14, -0.15f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.9f).key(4, -1.2f).key(14, -0.9f))
                        .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(4, 0.9f).key(6, 0.1f)
                                .key(14, 0.5f))
                        .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(4, -0.6f, Ease.CUBIC_OUT)
                                .key(6, 0.7f, Ease.CUBIC_IN).key(9, 0.75f).key(14, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, REST_GRIP).key(4, 0.15f).key(9, 0.05f)
                                .key(14, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(4, -0.9f, Ease.CUBIC_OUT)
                                .key(6, 1.1f, Ease.CUBIC_IN).key(9, 1.2f).key(14, 0.0f))
                        .channel("item", Channel.X, k -> k.key(0, 0.0f).key(4, 6.0f).key(6, -9.0f, Ease.CUBIC_IN)
                                .key(9, -10.0f).key(14, 0.0f))
                        .channel("item", Channel.ROLL, k -> k.key(0, 0.0f).key(4, 0.5f).key(6, -0.6f).key(14, 0.0f))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.6f).key(5, -2.85f, Ease.CUBIC_OUT)
                                .key(8, -0.55f, Ease.CUBIC_IN).key(10, -0.7f).key(16, -0.6f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.9f).key(5, -2.75f, Ease.CUBIC_OUT)
                                .key(8, -0.65f, Ease.CUBIC_IN).key(16, -0.9f))
                        .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(5, 0.25f).key(16, 0.5f))
                        .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(5, -0.15f).key(8, 0.15f).key(16, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, REST_GRIP).key(5, 2.1f, Ease.CUBIC_OUT)
                                .key(8, -0.75f, Ease.CUBIC_IN).key(10, -0.6f).key(16, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.PITCH, k -> k.key(0, 0.0f).key(5, 1.25f, Ease.CUBIC_OUT)
                                .key(8, -0.95f, Ease.CUBIC_IN).key(10, -0.85f).key(16, 0.0f))
                        .channel("item", Channel.Y, k -> k.key(0, 0.0f).key(5, 6.0f).key(8, -5.0f, Ease.CUBIC_IN)
                                .key(16, 0.0f))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.6f).key(4, -1.45f).key(14, -1.45f)
                                .key(20, -0.6f))
                        .channel("main_arm", Channel.YAW, k -> k.key(0, -0.15f).key(4, 0.4f).key(14, 0.4f)
                                .key(20, -0.15f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.9f).key(4, -1.35f).key(14, -1.35f)
                                .key(20, -0.9f))
                        .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(4, 0.85f).key(14, 0.85f)
                                .key(20, 0.5f))
                        .channel("item", Channel.PITCH, k -> k.key(0, REST_GRIP).key(4, 0.0f).key(14, 0.0f)
                                .key(20, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(4, -1.0f, Ease.CUBIC_OUT)
                                .key(9, 1.3f).key(14, 2.6f).key(20, 0.0f))
                        .channel("item", Channel.X, k -> k.key(0, 0.0f).key(4, 7.0f).key(9, -6.0f).key(14, -12.0f)
                                .key(20, 0.0f))
                        .channel("item", Channel.ROLL, k -> k.key(0, 0.0f).key(4, 0.4f).key(14, -0.5f).key(20, 0.0f))
                        .build());
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.6f).key(4, -1.35f).key(7, -1.6f,
                                Ease.BACK_OUT).key(10, -1.55f).key(16, -0.6f))
                        .channel("main_arm", Channel.Z, k -> k.key(0, 0.0f).key(4, 2.6f).key(7, -3.6f, Ease.BACK_OUT)
                                .key(10, -3.0f).key(16, 0.0f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.9f).key(4, -1.45f).key(7, -1.55f)
                                .key(16, -0.9f))
                        .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(7, 0.3f).key(16, 0.5f))
                        .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(4, -0.3f).key(7, 0.3f, Ease.BACK_OUT)
                                .key(16, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, REST_GRIP).key(4, 0.08f).key(7, -0.02f)
                                .key(10, 0.0f).key(16, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.Z, k -> k.key(0, 0.0f).key(4, 7.0f, Ease.CUBIC_OUT)
                                .key(7, -12.0f, Ease.BACK_OUT).key(10, -10.0f).key(16, 0.0f))
                        .channel("item", Channel.X, k -> k.key(0, 0.0f).key(4, 2.0f).key(7, -3.0f).key(16, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, 0.0f).key(4, 0.1f).key(7, -0.05f).key(16, 0.0f))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.6f).key(3, -2.6f, Ease.CUBIC_OUT)
                                .key(6, -0.35f, Ease.CUBIC_IN).key(14, -0.6f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.9f).key(3, -2.5f)
                                .key(6, -0.45f, Ease.CUBIC_IN).key(14, -0.9f))
                        .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(3, -0.35f).key(6, 0.35f).key(14, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, REST_GRIP).key(3, 1.9f)
                                .key(6, -0.95f, Ease.CUBIC_IN).key(14, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.PITCH, k -> k.key(0, 0.0f).key(3, 1.0f).key(6, -1.25f, Ease.CUBIC_IN)
                                .key(14, 0.0f))
                        .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(3, -0.5f).key(6, 0.6f).key(14, 0.0f))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 12)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.6f).key(12, -2.4f, Ease.CUBIC_OUT))
                        .channel("main_arm", Channel.YAW, k -> k.key(0, -0.15f).key(12, 0.55f, Ease.CUBIC_OUT))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.9f).key(12, -2.2f, Ease.CUBIC_OUT))
                        .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(12, -0.55f, Ease.CUBIC_OUT))
                        .channel("item", Channel.PITCH, k -> k.key(0, REST_GRIP).key(12, 1.45f, Ease.CUBIC_OUT))
                        .build(),
                Clip.builder(FIRST_PERSON, 12)
                        .channel("item", Channel.PITCH, k -> k.key(0, 0.0f).key(12, 0.9f, Ease.CUBIC_OUT))
                        .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(12, -0.6f, Ease.CUBIC_OUT))
                        .channel("item", Channel.X, k -> k.key(0, 0.0f).key(12, 5.0f, Ease.CUBIC_OUT))
                        .channel("item", Channel.Y, k -> k.key(0, 0.0f).key(12, 4.0f, Ease.CUBIC_OUT))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -2.4f).key(2, -1.5f, Ease.CUBIC_IN)
                                .key(10, -1.45f).key(18, -0.6f))
                        .channel("main_arm", Channel.YAW, k -> k.key(0, 0.55f).key(2, 0.3f).key(10, 0.3f)
                                .key(18, -0.15f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -2.2f).key(2, -1.35f).key(10, -1.3f)
                                .key(18, -0.9f))
                        .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(2, 0.9f).key(10, 0.9f)
                                .key(18, 0.5f))
                        .channel("body", Channel.YAW, k -> k.key(0, -0.55f).key(2, 0.0f).key(18, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, 1.45f).key(2, -0.1f, Ease.CUBIC_IN)
                                .key(10, -0.05f).key(18, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.PITCH, k -> k.key(0, 0.9f).key(2, -0.1f).key(10, -0.05f)
                                .key(18, 0.0f))
                        .channel("item", Channel.YAW, k -> k.key(0, -0.6f).key(2, -1.0f).key(6, 1.2f).key(10, 2.8f)
                                .key(18, 0.0f))
                        .channel("item", Channel.X, k -> k.key(0, 5.0f).key(2, 8.0f).key(6, -6.0f).key(10, -13.0f)
                                .key(18, 0.0f))
                        .channel("item", Channel.Y, k -> k.key(0, 4.0f).key(2, 0.0f).key(18, 0.0f))
                        .build());
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.6f).key(6, -1.2f).key(9, -1.5f)
                                .key(13, -1.4f).key(22, -0.6f))
                        .channel("main_arm", Channel.YAW, k -> k.key(0, -0.15f).key(6, 0.9f, Ease.CUBIC_OUT)
                                .key(9, -1.15f, Ease.CUBIC_IN).key(13, -1.2f).key(22, -0.15f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.9f).key(6, -0.7f).key(9, -1.3f)
                                .key(22, -0.9f))
                        .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(6, 1.1f).key(9, 0.0f)
                                .key(22, 0.5f))
                        .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(6, -0.85f, Ease.CUBIC_OUT)
                                .key(9, 0.95f, Ease.CUBIC_IN).key(13, 1.0f).key(22, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, REST_GRIP).key(6, -0.15f).key(9, 0.05f)
                                .key(13, 0.1f).key(22, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(6, -1.2f, Ease.CUBIC_OUT)
                                .key(9, 1.4f, Ease.CUBIC_IN).key(13, 1.5f).key(22, 0.0f))
                        .channel("item", Channel.X, k -> k.key(0, 0.0f).key(6, 9.0f).key(9, -10.0f, Ease.CUBIC_IN)
                                .key(13, -11.0f).key(22, 0.0f))
                        .channel("item", Channel.Z, k -> k.key(0, 0.0f).key(6, 3.0f).key(9, -5.0f).key(22, 0.0f))
                        .channel("item", Channel.ROLL, k -> k.key(0, 0.0f).key(6, 0.6f).key(9, -0.7f).key(22, 0.0f))
                        .build());
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 4)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.6f).key(4, -1.5f, Ease.CUBIC_OUT))
                        .channel("main_arm", Channel.YAW, k -> k.key(0, -0.15f).key(4, 0.25f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.9f).key(4, -1.65f, Ease.CUBIC_OUT))
                        .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(4, 0.65f))
                        .channel("item", Channel.PITCH, k -> k.key(0, REST_GRIP).key(4, 0.35f))
                        .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(4, 1.35f, Ease.CUBIC_OUT))
                        .build(),
                Clip.builder(FIRST_PERSON, 4)
                        .channel("item", Channel.ROLL, k -> k.key(0, 0.0f).key(4, 1.35f, Ease.CUBIC_OUT))
                        .channel("item", Channel.Y, k -> k.key(0, 0.0f).key(4, 4.0f, Ease.CUBIC_OUT))
                        .channel("item", Channel.X, k -> k.key(0, 0.0f).key(4, -3.0f, Ease.CUBIC_OUT))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 10)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -1.5f).key(2, -1.75f, Ease.BACK_OUT)
                                .key(10, -0.6f))
                        .channel("main_arm", Channel.Z, k -> k.key(0, 0.0f).key(2, -2.5f, Ease.BACK_OUT)
                                .key(10, 0.0f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -1.65f).key(2, -1.9f).key(10, -0.9f))
                        .channel("item", Channel.YAW, k -> k.key(0, 1.35f).key(2, 1.1f).key(10, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, 0.35f).key(2, 0.6f).key(10, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 10)
                        .channel("item", Channel.ROLL, k -> k.key(0, 1.35f).key(2, 1.0f).key(10, 0.0f))
                        .channel("item", Channel.Z, k -> k.key(0, 0.0f).key(2, -5.0f, Ease.BACK_OUT).key(10, 0.0f))
                        .channel("item", Channel.Y, k -> k.key(0, 4.0f).key(2, 6.0f).key(10, 0.0f))
                        .build());
        clips(WarriorMove.COUNTER,
                Clip.builder(THIRD_PERSON, 12)
                        .channel("main_arm", Channel.PITCH, k -> k.key(0, -1.7f).key(2, -2.2f)
                                .key(4, -0.6f, Ease.CUBIC_IN).key(12, -0.6f))
                        .channel("main_arm", Channel.YAW, k -> k.key(0, 0.3f).key(2, 0.6f).key(4, -0.8f).key(12, -0.15f))
                        .channel("support_arm", Channel.PITCH, k -> k.key(0, -1.8f).key(2, -2.0f).key(4, -0.8f)
                                .key(12, -0.9f))
                        .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(2, -0.35f).key(4, 0.55f, Ease.CUBIC_IN)
                                .key(12, 0.0f))
                        .channel("item", Channel.PITCH, k -> k.key(0, 0.6f).key(2, 1.4f).key(4, -0.4f, Ease.CUBIC_IN)
                                .key(12, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 12)
                        .channel("item", Channel.PITCH, k -> k.key(0, 0.3f).key(2, 1.0f).key(4, -0.85f, Ease.CUBIC_IN)
                                .key(12, 0.0f))
                        .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(2, -0.5f).key(4, 0.7f).key(12, 0.0f))
                        .channel("item", Channel.ROLL, k -> k.key(0, 0.0f).key(2, 0.4f).key(4, -0.6f).key(12, 0.0f))
                        .build());
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.3f);
        if (input.sprinting()) {
            out.set(MAIN, Channel.PITCH, 0.3f + sway);
            out.set(SUPPORT, Channel.PITCH, 0.15f - sway);
            out.set(SUPPORT, Channel.YAW, 0.3f);
            out.set(GRIP, Channel.PITCH, SPRINT_GRIP);
        } else {
            float breathe = (float) Math.sin(input.time() * 0.08f) * 0.03f;
            out.set(MAIN, Channel.PITCH, -0.55f + sway + breathe);
            out.set(SUPPORT, Channel.PITCH, -0.9f + sway * 0.5f + breathe);
            out.set(SUPPORT, Channel.YAW, 0.5f);
            out.set(GRIP, Channel.PITCH, REST_GRIP - sway * 0.4f);
        }
        out.set(MAIN, Channel.YAW, -0.15f);
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.07f) * 0.4f;
        float step = stride(input, WALK_FREQUENCY, 1.2f);
        out.set(ITEM, Channel.Y, bob + Math.abs(step) * 0.6f);
        out.set(ITEM, Channel.X, step * 0.5f);
        if (input.sprinting()) {
            out.set(ITEM, Channel.PITCH, -0.35f);
            out.set(ITEM, Channel.Y, -3.0f + step);
        }
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // Gripped well up the pole, so the blade is close and big; a little right of the crosshair.
        out.add(ITEM, Channel.Z, 6.0f);
        out.add(ITEM, Channel.X, 1.5f);
        out.add(ITEM, Channel.YAW, -0.12f);
    }

    @Override
    public float bodySpin(Input input) {
        if (input.move() == WarriorMove.COMBO_3) {
            return spin(input, WHIRL_START, WHIRL_END, 20.0f);
        }
        if (input.move() == WarriorMove.CHARGED) {
            return spin(input, CLEAVE_START, CLEAVE_END, 18.0f);
        }
        return 0.0f;
    }

    /** A full turn between two keys of a clip of {@code clipLength} ticks, eased in and out. */
    private static float spin(Input input, float from, float to, float clipLength) {
        float scale = clipLength / Math.max(1.0f, input.length());
        float t = input.elapsed() * scale;
        if (t <= from || t >= to) {
            return 0.0f;
        }
        float progress = (t - from) / (to - from);
        return Ease.SINE_IN_OUT.apply(progress) * (float) Math.PI * 2.0f;
    }
}
