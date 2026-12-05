package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Titanbreaker Axe: held diagonally across the body, head up by the off shoulder. A power blow from
 * the side, an overhead chop, a quick jab with the butt of the haft, a sweeping blow behind the dash, a chop from
 * the air, the charge with the axe cocked behind the shoulder and released as a diagonal cleave, and Titan
 * Breaker (a huge wind-up, a trembling pause, and the smash). Blocks with the haft across the chest.
 */
public final class TitanbreakerAxeMotion extends WeaponMotion {

    public static final TitanbreakerAxeMotion INSTANCE = new TitanbreakerAxeMotion();

    private static final float WALK_FREQUENCY = 0.6662f;
    /** At rest the axe crosses the body, head up and to the off side. */
    /** At rest the axe lies on top of the shoulder, its head up behind it (the hand raised so the haft clears it). */
    private static final float REST_GRIP = 2.6f;
    private static final float REST_GRIP_YAW = 0.0f;
    private static final float REST_MAIN = -1.3f;
    private static final float REST_SUPPORT = -0.15f;
    private static final float REST_FIRST_PERSON_PITCH = 0.6f;
    private static final float REST_FIRST_PERSON_ROLL = 1.1f;

    private TitanbreakerAxeMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.3f, 8, -2.3f, 20, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.1f, 10, -1.6f, 20, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, -1.2f, 8, 2.0f, 20, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 0, 10, 0.2f, 20, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.Y, keys(0, -12, 10, 3, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.4f, 10, 1.4f, 20, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.ROLL, keys(0, -0.5f, 20, REST_FIRST_PERSON_ROLL))
                        .build());
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 7, -1.4f, 10, -1.3f, 16, -1.1f,
                                22, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 7, 0.95f, 10, -0.9f, 16, -1.0f, 22, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 7, -1.3f, 16, -1.0f,
                                22, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.7f, 7, 1.1f, 10, 0, 22, 0.7f))
                        .channel("body", Channel.YAW, keys(0, 0, 7, -0.9f, 10, 0.8f, 16, 0.9f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 7, 0.4f, 10, 0.1f, 16, 0.15f,
                                22, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 7, 0, 22, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.YAW, keys(0, 0, 7, -1.1f, 10, 1.2f, 16, 1.3f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 7, 0.3f, 16, 0.15f,
                                22, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 7, 7, 10, -9, 16, -10, 22, 0))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 9, -2.9f, 12, -0.5f, 18, -0.55f,
                                24, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 9, -2.7f, 12, -0.6f,
                                24, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 9, -0.2f, 12, 0.15f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 9, 2.4f, 11, 0.8f, 12, -0.8f, 18, -0.75f,
                                24, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 9, 0, 18, 0, 24, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 9, 1.7f, 12, -1.0f,
                                18, -0.95f, 24, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 9, 6, 12, -6, 18, -5, 24, 0))
                        .channel("item", Channel.ROLL, keys(0, REST_FIRST_PERSON_ROLL, 9, 0,
                                24, REST_FIRST_PERSON_ROLL))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -0.9f, 6, -1.2f, 10, -1.1f,
                                16, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 3, 2.0f, 6, -3.5f, 10, -3.0f, 16, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 3, -1.0f, 6, -1.2f,
                                16, REST_SUPPORT))
                        .channel("support_arm", Channel.Z, keys(0, 0, 3, 2.0f, 6, -3.0f, 16, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 3, 0.25f, 6, -0.2f, 16, 0))
                        // The head turns back over the shoulder, so the butt of the haft leads the jab.
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, 2.6f, 10, 2.6f, 16, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 3, 0, 10, 0, 16, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 1.6f, 10, 1.6f,
                                16, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Z, keys(0, 0, 3, 3, 6, -7, 10, -6, 16, 0))
                        .channel("item", Channel.Y, keys(0, 0, 3, -3, 6, -1, 16, 0))
                        .build());
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -1.2f, 9, -1.3f, 14, -1.1f,
                                20, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 6, -0.9f, 9, 0.9f, 14, 1.0f, 20, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -1.1f, 14, -1.0f,
                                20, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 6, 0.7f, 9, -0.8f, 14, -0.9f, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 0.2f, 9, 0.0f, 14, 0.1f,
                                20, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 6, 0, 20, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.YAW, keys(0, 0, 6, 1.1f, 9, -1.2f, 14, -1.3f, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, 0.2f, 14, 0.1f,
                                20, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 6, -8, 9, 8, 14, 9, 20, 0))
                        .channel("item", Channel.Z, keys(0, 0, 9, -3, 20, 0))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.9f, 10, -0.4f, 16, -0.45f,
                                22, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -2.7f, 10, -0.5f,
                                22, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 2.4f, 10, -1.1f, 16, -1.05f,
                                22, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 6, 0, 16, 0, 22, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, 1.7f, 10, -1.2f,
                                16, -1.1f, 22, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 6, 5, 10, -7, 22, 0))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 20, -2.7f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 20, 0.5f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 20, -2.4f))
                        .channel("body", Channel.YAW, keys(0, 0, 20, -0.5f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 20, 2.2f))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 20, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 20, 1.7f))
                        .channel("item", Channel.X, keys(0, 0, 20, 6))
                        .channel("item", Channel.Y, keys(0, 0, 20, 5))
                        .channel("item", Channel.ROLL, keys(0, REST_FIRST_PERSON_ROLL, 20, -0.3f))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, -2.7f, 6, -1.6f, 9, -0.6f, 16, -0.65f,
                                24, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0.5f, 9, -0.9f, 16, -0.95f, 24, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -2.4f, 9, -0.7f, 24, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, -0.5f, 9, 0.7f, 16, 0.75f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, 2.2f, 6, 0.9f, 9, -0.6f, 16, -0.55f, 24, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 0, 16, 0, 24, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.PITCH, keys(0, 1.7f, 6, 0.6f, 9, -0.9f, 16, -0.85f,
                                24, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 0, 4, -0.4f, 9, 0.9f, 16, 1.0f, 24, 0))
                        .channel("item", Channel.X, keys(0, 6, 9, -7, 16, -8, 24, 0))
                        .channel("item", Channel.Y, keys(0, 5, 9, -6, 24, 0))
                        .build());
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 36)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 14, -3.0f, 15, -2.92f, 16, -3.02f,
                                17, -2.92f, 18, -3.0f, 19, -2.0f, 20, -0.35f, 28, -0.4f, 36, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 14, 0.3f, 18, 0.3f, 20, 0, 36, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 14, -2.9f, 18, -2.9f,
                                20, -0.45f, 28, -0.5f, 36, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 14, -0.35f, 18, -0.35f, 20, 0.15f, 36, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 14, 2.6f, 18, 2.6f, 19, 0.8f, 20, -1.0f,
                                28, -0.95f, 36, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 14, 0, 28, 0, 36, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 36)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 14, 2.0f, 18, 2.0f,
                                20, -1.2f, 28, -1.15f, 36, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 14, 1, 15, -1, 16, 1, 17, -1, 18, 0, 36, 0))
                        .channel("item", Channel.Y, keys(0, 0, 14, 9, 18, 9, 20, -8, 28, -7, 36, 0))
                        .build());
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 4)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -1.3f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 4, -0.3f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 4, -1.4f))
                        .channel("support_arm", Channel.YAW, keys(0, 0.7f, 4, 0.4f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 0.35f))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 4, 1.35f))
                        .build(),
                Clip.builder(FIRST_PERSON, 4)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 0.4f))
                        .channel("item", Channel.YAW, keys(0, 0, 4, 1.3f))
                        .channel("item", Channel.X, keys(0, 0, 4, -4))
                        .channel("item", Channel.Y, keys(0, 0, 4, 3))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.3f, 2, -1.5f, 8, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 2, -2.5f, 8, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.4f, 2, -1.6f, 8, REST_SUPPORT))
                        .channel("support_arm", Channel.Z, keys(0, 0, 2, -2.5f, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.35f, 8, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 1.35f, 2, 1.3f, 8, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("item", Channel.Z, keys(0, 0, 2, -5, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.4f, 8, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 1.3f, 8, 0))
                        .build());
        // The riposte: from the guard the blade dips, then rises through the front as the blow lands and
        // finishes high over the shoulder.
        clips(WarriorMove.COUNTER,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, -0.6f, 3.15f, -0.35f, 7, -1.45f, 10, -2.4f,
                                13, -2.3f, 18, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, -0.7f, 3.15f, -0.45f, 7, -1.4f,
                                10, -2.2f, 18, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 3.15f, -0.45f, 7, 0.25f, 10, 0.65f, 18, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.0f, 3.15f, -0.5f, 7, 0.05f, 10, 1.9f,
                                13, 1.8f, 18, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 0, 13, 0, 18, REST_GRIP_YAW))
                        // The wrist turns the edge up for the rising cut and back down on the way to rest.
                        .channel("item", Channel.ROLL, keys(0, 0, 3.15f, (float) Math.PI, 13, (float) Math.PI, 18, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.PITCH, keys(0, 0.0f, 3.15f, -0.7f, 7, 0.4f, 10, 1.7f,
                                13, 1.6f, 18, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 0, 3.15f, 0.6f, 7, 0.1f, 10, -0.5f, 18, 0))
                        .build());
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.15f);
        if (input.sprinting()) {
            out.set(MAIN, Channel.PITCH, 0.3f + sway);
            out.set(SUPPORT, Channel.PITCH, -sway);
            out.set(GRIP, Channel.PITCH, -0.5f);
        } else {
            float breathe = (float) Math.sin(input.time() * 0.07f) * 0.03f;
            out.set(MAIN, Channel.PITCH, REST_MAIN + sway + breathe);
            out.set(SUPPORT, Channel.PITCH, REST_SUPPORT + sway * 0.5f + breathe);
            out.set(SUPPORT, Channel.YAW, 0.1f);
            out.set(GRIP, Channel.PITCH, REST_GRIP);
            out.set(GRIP, Channel.YAW, REST_GRIP_YAW);
        }
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.07f) * 0.3f;
        float step = stride(input, WALK_FREQUENCY, 1.4f);
        out.set(ITEM, Channel.PITCH, REST_FIRST_PERSON_PITCH);
        // Turned so the broad side of the blade faces the camera instead of its edge.
        out.set(ITEM, Channel.ROLL, REST_FIRST_PERSON_ROLL);
        out.set(ITEM, Channel.Y, bob + Math.abs(step) * 0.8f);
        if (input.sprinting()) {
            out.set(ITEM, Channel.PITCH, -0.3f);
            out.set(ITEM, Channel.Y, -3.5f + step);
        }
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        out.add(ITEM, Channel.Z, 3.0f);
        out.add(ITEM, Channel.X, 3.0f);
        out.add(ITEM, Channel.Y, -1.0f);
    }

    @Override
    public float blendTicks(Input input) {
        return super.blendTicks(input) * 1.2f;
    }

    @Override
    public float firstPersonScale() {
        // Drawn smaller in first person so the long haft frames the view instead of filling it.
        return 0.7f;
    }
}
