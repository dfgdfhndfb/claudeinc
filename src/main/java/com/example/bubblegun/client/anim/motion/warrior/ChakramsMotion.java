package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Royal Chakrams: a chakram lying flat in each hand, held out a little to the sides, graceful and
 * light. Spinning slashes from either hand; a throw with the arm whipped across the body and flung out; both
 * thrown one after the other; a whirl in the air with both arms out wide; the charge with both chakrams crossed
 * in front, released by flinging the arms wide; Royal Orbit with both arms swept up and out, then held open while
 * the chakrams circle; the block with both chakrams raised on edge like small shields. A thrown chakram is not
 * drawn in its hand until it is caught, so the throwing arm finishes empty.
 */
public final class ChakramsMotion extends WeaponMotion {

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float REST_PITCH = -0.55f;
    private static final float REST_MAIN_YAW = 0.25f;
    private static final float REST_SUPPORT_YAW = -0.25f;
    /** At rest the chakrams lie flat, tilted up a little. */
    private static final float REST_GRIP = 0.2f;
    private static final float REST_FIRST_PERSON_PITCH = 0.5f;
    private static final float SPIN_START = 1.0f;
    private static final float SPIN_END = 9.0f;
    private static final float SPIN_LENGTH = 14.0f;

    /** Declared after the constants above, which the constructor reads. */
    public static final ChakramsMotion INSTANCE = new ChakramsMotion();

    private ChakramsMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.2f, 6, -1.6f, 14, REST_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 6, -0.7f, 10, 0.6f, 14, REST_MAIN_YAW))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.2f, 6, -1.6f, 14, REST_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 6, 0.7f, 10, -0.6f, 14, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, -1.2f, 6, 1.2f, 14, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, -1.2f, 6, 1.2f, 14, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.Y, keys(0, -10, 7, 3, 14, 0))
                        .channel("item", Channel.ROLL, keys(0, 0, 7, 1.2f, 14, 0))
                        .channel("off_item", Channel.Y, keys(0, -10, 7, 3, 14, 0))
                        .channel("off_item", Channel.ROLL, keys(0, 0, 7, 1.2f, 14, 0))
                        .build());
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 9)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_PITCH, 2, -1.5f, 4, -1.4f, 9, REST_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, REST_MAIN_YAW, 2, 0.9f, 4, -1.0f, 6, -1.1f,
                                9, REST_MAIN_YAW))
                        .channel("body", Channel.YAW, keys(0, 0, 2, -0.3f, 4, 0.4f, 9, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 9)
                        .channel("item", Channel.YAW, keys(0, 0, 2, -0.8f, 4, 1.1f, 6, 1.2f, 9, 0))
                        .channel("item", Channel.X, keys(0, 0, 2, 4, 4, -8, 6, -9, 9, 0))
                        .channel("item", Channel.ROLL, keys(0, 0, 4, 0.6f, 9, 0))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 9)
                        .channel("support_arm", Channel.PITCH, keys(0, REST_PITCH, 2, -1.5f, 4, -1.4f,
                                9, REST_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 2, -0.9f, 4, 1.0f, 6, 1.1f,
                                9, REST_SUPPORT_YAW))
                        .channel("body", Channel.YAW, keys(0, 0, 2, 0.3f, 4, -0.4f, 9, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 9)
                        .channel("off_item", Channel.YAW, keys(0, 0, 2, -0.8f, 4, 1.1f, 6, 1.2f, 9, 0))
                        .channel("off_item", Channel.X, keys(0, 0, 2, 4, 4, -8, 6, -9, 9, 0))
                        .channel("off_item", Channel.ROLL, keys(0, 0, 4, 0.6f, 9, 0))
                        .build());
        clips(WarriorMove.COMBO_3, throwClip(12, "main_arm", REST_MAIN_YAW, 1.0f, 5),
                firstPersonThrow(12, "item", 5));
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_PITCH, 3, -1.2f, 5, -1.65f, 8, -1.5f,
                                16, REST_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, REST_MAIN_YAW, 3, -0.9f, 5, 0.35f,
                                16, REST_MAIN_YAW))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_PITCH, 7, -1.2f, 9, -1.65f, 12, -1.5f,
                                16, REST_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 7, 0.9f, 9, -0.35f,
                                16, REST_SUPPORT_YAW))
                        .channel("body", Channel.YAW, keys(0, 0, 3, 0.45f, 5, -0.25f, 7, -0.45f, 9, 0.25f, 16, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.X, keys(0, 0, 3, -7, 5, 4, 16, 0))
                        .channel("item", Channel.Z, keys(0, 0, 3, 2, 5, -10, 8, -8, 16, 0))
                        .channel("off_item", Channel.X, keys(0, 0, 7, -7, 9, 4, 16, 0))
                        .channel("off_item", Channel.Z, keys(0, 0, 7, 2, 9, -10, 12, -8, 16, 0))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_PITCH, 1, -1.55f, 9, -1.55f,
                                14, REST_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, REST_MAIN_YAW, 1, 1.35f, 9, 1.35f,
                                14, REST_MAIN_YAW))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_PITCH, 1, -1.55f, 9, -1.55f,
                                14, REST_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 1, -1.35f, 9, -1.35f,
                                14, REST_SUPPORT_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.X, keys(0, 0, 2, 8, 9, 8, 14, 0))
                        .channel("item", Channel.YAW, keys(0, 0, 2, -0.8f, 9, -0.8f, 14, 0))
                        .channel("off_item", Channel.X, keys(0, 0, 2, 8, 9, 8, 14, 0))
                        .channel("off_item", Channel.YAW, keys(0, 0, 2, -0.8f, 9, -0.8f, 14, 0))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_PITCH, 16, -1.2f))
                        .channel("main_arm", Channel.YAW, keys(0, REST_MAIN_YAW, 16, -0.8f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_PITCH, 16, -1.25f))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 16, 0.8f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 16, 0.6f))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 16, 0.6f))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.X, keys(0, 0, 16, -6))
                        .channel("item", Channel.Y, keys(0, 0, 16, 3))
                        .channel("off_item", Channel.X, keys(0, 0, 16, -6))
                        .channel("off_item", Channel.Y, keys(0, 0, 16, 2))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.2f, 6, -1.55f, 14, -1.45f, 22, REST_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, -0.8f, 6, 1.4f, 14, 1.3f, 22, REST_MAIN_YAW))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.25f, 6, -1.55f, 14, -1.45f,
                                22, REST_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, 0.8f, 6, -1.4f, 14, -1.3f,
                                22, REST_SUPPORT_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.X, keys(0, -6, 6, 10, 14, 9, 22, 0))
                        .channel("off_item", Channel.X, keys(0, -6, 6, 10, 14, 9, 22, 0))
                        .build());
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_PITCH, 5, -0.3f, 8, -2.8f, 12, -2.0f,
                                24, -1.3f))
                        .channel("main_arm", Channel.YAW, keys(0, REST_MAIN_YAW, 8, 0.6f, 24, 1.0f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_PITCH, 5, -0.3f, 8, -2.8f, 12, -2.0f,
                                24, -1.3f))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 8, -0.6f, 24, -1.0f))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.Y, keys(0, 0, 5, -4, 8, 12, 24, 6))
                        .channel("off_item", Channel.Y, keys(0, 0, 5, -4, 8, 12, 24, 6))
                        .build());
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 4)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_PITCH, 4, -1.6f))
                        .channel("main_arm", Channel.YAW, keys(0, REST_MAIN_YAW, 4, -0.45f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_PITCH, 4, -1.6f))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 4, 0.45f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 1.3f))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 4, 1.3f))
                        .build(),
                Clip.builder(FIRST_PERSON, 4)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 1.4f))
                        .channel("item", Channel.X, keys(0, 0, 4, -4))
                        .channel("item", Channel.Y, keys(0, 0, 4, 3))
                        .channel("off_item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 1.4f))
                        .channel("off_item", Channel.X, keys(0, 0, 4, -4))
                        .channel("off_item", Channel.Y, keys(0, 0, 4, 3))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.6f, 2, -1.7f, 8, REST_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, -0.45f, 2, 0.6f, 8, REST_MAIN_YAW))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.6f, 2, -1.7f, 8, REST_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, 0.45f, 2, -0.6f, 8, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, 1.3f, 8, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, 1.3f, 8, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("item", Channel.X, keys(0, -4, 2, 6, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 1.4f, 8, REST_FIRST_PERSON_PITCH))
                        .channel("off_item", Channel.X, keys(0, -4, 2, 6, 8, 0))
                        .channel("off_item", Channel.PITCH, keys(0, 1.4f, 8, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COUNTER,
                Clip.builder(THIRD_PERSON, 10)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_PITCH, 1, -1.5f, 3, -1.4f, 10, REST_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, REST_MAIN_YAW, 1, 1.0f, 3, -1.1f, 10,
                                REST_MAIN_YAW))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_PITCH, 2, -1.5f, 4, -1.4f,
                                10, REST_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 2, -1.0f, 4, 1.1f,
                                10, REST_SUPPORT_YAW))
                        .channel("body", Channel.YAW, keys(0, 0, 3, 0.5f, 10, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 10)
                        .channel("item", Channel.YAW, keys(0, 0, 1, -0.8f, 3, 1.1f, 10, 0))
                        .channel("off_item", Channel.YAW, keys(0, 0, 2, -0.8f, 4, 1.1f, 10, 0))
                        .build());
    }

    /**
     * Third person throw of one chakram: the arm whips across the body, then flings out forward and to its side
     * at {@code release}, and comes back empty.
     */
    private static Clip throwClip(float length, String arm, float restYaw, float side, float release) {
        return Clip.builder(THIRD_PERSON, length)
                .channel(arm, Channel.PITCH, keys(0, REST_PITCH, release - 2, -1.2f, release, -1.65f,
                        release + 3, -1.5f, length, REST_PITCH))
                .channel(arm, Channel.YAW, keys(0, restYaw, release - 2, -0.9f * side, release, 0.35f * side,
                        length, restYaw))
                .channel("body", Channel.YAW, keys(0, 0, release - 2, 0.45f * side, release, -0.25f * side,
                        length, 0))
                .build();
    }

    /** First person throw: the chakram drawn back across, then flung out forward at {@code release}. */
    private static Clip firstPersonThrow(float length, String part, float release) {
        return Clip.builder(FIRST_PERSON, length)
                .channel(part, Channel.X, keys(0, 0, release - 2, -7, release, 4, length, 0))
                .channel(part, Channel.Z, keys(0, 0, release - 2, 2, release, -10, release + 3, -8, length, 0))
                .channel(part, Channel.ROLL, keys(0, 0, release - 2, -0.6f, release, 0.4f, length, 0))
                .build();
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.2f);
        if (input.sprinting()) {
            // Arms swept back, chakrams flat behind like wings.
            out.set(MAIN, Channel.PITCH, 0.8f + sway * 0.3f);
            out.set(SUPPORT, Channel.PITCH, 0.8f - sway * 0.3f);
            out.set(MAIN, Channel.ROLL, 0.3f);
            out.set(SUPPORT, Channel.ROLL, -0.3f);
            out.set(GRIP, Channel.PITCH, -0.2f);
            out.set(OFF_GRIP, Channel.PITCH, -0.2f);
            return;
        }
        float breathe = (float) Math.sin(input.time() * 0.08f) * 0.04f;
        out.set(MAIN, Channel.PITCH, REST_PITCH + sway + breathe);
        out.set(SUPPORT, Channel.PITCH, REST_PITCH - sway + breathe);
        out.set(MAIN, Channel.YAW, REST_MAIN_YAW);
        out.set(SUPPORT, Channel.YAW, REST_SUPPORT_YAW);
        out.set(GRIP, Channel.PITCH, REST_GRIP);
        out.set(OFF_GRIP, Channel.PITCH, REST_GRIP);
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.08f) * 0.35f;
        float step = stride(input, WALK_FREQUENCY, 1.2f);
        for (int part : new int[] {ITEM, OFF_ITEM}) {
            out.set(part, Channel.PITCH, input.sprinting() ? -0.3f : REST_FIRST_PERSON_PITCH);
            out.set(part, Channel.Y, (input.sprinting() ? -3.0f : 0.0f) + bob + Math.abs(step) * 0.6f);
        }
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // The discs are wide: held a little lower and further out, so they frame the view.
        out.add(ITEM, Channel.Y, -1.5f);
        out.add(OFF_ITEM, Channel.Y, -1.5f);
        out.add(ITEM, Channel.Z, -1.0f);
        out.add(OFF_ITEM, Channel.Z, -1.0f);
        out.add(ITEM, Channel.X, 2.0f);
        out.add(OFF_ITEM, Channel.X, 2.0f);
    }

    @Override
    public float blendTicks(Input input) {
        return super.blendTicks(input) * 0.8f;
    }

    @Override
    public float bodySpin(Input input) {
        return input.move() == WarriorMove.AIR ? fullTurn(input, SPIN_START, SPIN_END, SPIN_LENGTH) : 0.0f;
    }

    @Override
    protected float bladeOrientation() {
        // Round blades cut all round: nothing to turn into the cut.
        return 0.0f;
    }

    @Override
    public float firstPersonScale() {
        // The wide rings are drawn smaller in first person so they sit in the lower corners.
        return 0.6f;
    }
}
