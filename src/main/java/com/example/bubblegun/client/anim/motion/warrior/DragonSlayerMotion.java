package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Dragon Slayer: the colossal blade rests on the shoulder, and every move fights its weight. Long
 * wind-ups, a short violent strike, a follow-through that carries the body round and a slow recovery: a slow
 * sweep, an overhead slam that plants the blade in the ground, a drag along the ground, a plunge from the air,
 * the charge with the sword raised high behind the head, Dragon Execution (raised straight up in both hands,
 * a pause, and down), a flat-of-the-blade block and a rising counter slash. Dragged low behind when sprinting.
 */
public final class DragonSlayerMotion extends WeaponMotion {

    public static final DragonSlayerMotion INSTANCE = new DragonSlayerMotion();

    private static final float WALK_FREQUENCY = 0.6662f;
    /** At rest the blade lies on the shoulder, pointing up and back. */
    /**
     * At rest the sword lies on top of the shoulder, the blade reaching up behind it: steeper than a haft, so the
     * wide blade's lower edge clears the shoulder.
     */
    private static final float REST_GRIP = 2.5f;
    /** The blocking guard: the blade's direction (by the grip) and its flat turned to face the enemy. */
    private static final float GUARD_PITCH = 1.86f;
    private static final float GUARD_YAW = 1.02f;
    private static final float GUARD_ROLL = 1.57f;
    /** The guard in first person: the blade rising across the view to the left, its flat facing the eyes. */
    private static final float GUARD_FIRST_PERSON_PITCH = 0.9f;
    private static final float GUARD_FIRST_PERSON_YAW = 1.2f;
    private static final float REST_MAIN = -1.35f;
    private static final float REST_SUPPORT = -0.15f;

    private DragonSlayerMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.4f, 10, -2.6f, 24, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.2f, 12, -2.4f, 24, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, -0.3f, 12, 0.1f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, 2.8f, 10, 1.6f, 24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.Y, keys(0, -14, 12, 3, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.5f, 12, 1.5f, 24, 1.2f))
                        .channel("item", Channel.ROLL, keys(0, 0.6f, 24, 0.3f))
                        .build());
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 26)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 9, -1.3f, 13, -1.4f, 20, -1.2f,
                                26, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, -0.1f, 9, 0.85f, 12, -0.6f, 14, -1.05f, 20, -1.1f,
                                26, -0.1f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 9, -1.2f, 20, -1.1f,
                                26, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.6f, 9, 1.0f, 14, 0.0f, 26, 0.6f))
                        .channel("body", Channel.YAW, keys(0, 0, 9, -0.95f, 12, 0.3f, 14, 0.95f, 20, 1.05f, 26, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 9, 0.35f, 14, 0.1f, 20, 0.2f,
                                26, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 26)
                        .channel("item", Channel.YAW, keys(0, 0, 9, -1.05f, 12, 0.4f, 14, 1.3f, 20, 1.4f, 26, 0))
                        .channel("item", Channel.PITCH, keys(0, 1.2f, 9, 0.15f, 20, 0.05f, 26, 1.2f))
                        .channel("item", Channel.X, keys(0, 0, 9, 7, 14, -10, 20, -11, 26, 0))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 30)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 11, -3.0f, 13, -1.6f, 15, -0.4f,
                                22, -0.45f, 30, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 11, -2.9f, 15, -0.5f, 22, -0.55f,
                                30, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.6f, 11, 0.3f, 30, 0.6f))
                        .channel("body", Channel.YAW, keys(0, 0, 11, -0.2f, 15, 0.15f, 30, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 11, 2.6f, 13, 1.0f, 15, -0.8f, 22, -0.75f,
                                30, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 30)
                        .channel("item", Channel.PITCH, keys(0, 1.2f, 11, 1.7f, 13, 0.4f, 15, -1.0f, 22, -0.95f,
                                30, 1.2f))
                        .channel("item", Channel.Y, keys(0, 0, 11, 6, 15, -6, 22, -5, 30, 0))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 28)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -0.25f, 12, -0.4f, 18, -0.9f,
                                28, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, -0.1f, 6, 0.75f, 12, -0.9f, 18, -1.0f, 28, -0.1f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -0.5f, 12, -0.6f,
                                28, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 6, -0.5f, 12, 0.85f, 18, 0.9f, 28, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, -0.6f, 12, -0.5f, 18, 0.4f,
                                28, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 28)
                        .channel("item", Channel.PITCH, keys(0, 1.2f, 6, -0.6f, 12, -0.55f, 18, 0.3f, 28, 1.2f))
                        .channel("item", Channel.YAW, keys(0, 0, 6, -0.9f, 12, 1.2f, 18, 1.3f, 28, 0))
                        .channel("item", Channel.Y, keys(0, 0, 6, -6, 12, -6, 18, -2, 28, 0))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.9f, 10, -0.3f, 16, -0.35f,
                                24, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -2.8f, 10, -0.4f,
                                24, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 2.4f, 10, -1.0f, 16, -0.95f,
                                24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.PITCH, keys(0, 1.2f, 6, 1.6f, 10, -1.2f, 16, -1.1f, 24, 1.2f))
                        .channel("item", Channel.Y, keys(0, 0, 6, 5, 10, -7, 24, 0))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 20, -2.8f))
                        .channel("main_arm", Channel.YAW, keys(0, -0.1f, 20, 0.3f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 20, -2.7f))
                        .channel("body", Channel.YAW, keys(0, 0, 20, -0.45f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 20, 2.0f))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.PITCH, keys(0, 1.2f, 20, 1.75f))
                        .channel("item", Channel.Y, keys(0, 0, 20, 5))
                        .channel("item", Channel.X, keys(0, 0, 20, 4))
                        .channel("item", Channel.ROLL, keys(0, 0.3f, 20, 0.45f))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, -2.8f, 5, -1.5f, 8, -0.4f, 15, -0.45f,
                                24, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, -2.7f, 8, -0.5f, 15, -0.55f, 24, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, -0.45f, 8, 0.3f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, 2.0f, 5, 0.8f, 8, -0.9f, 15, -0.85f, 24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.PITCH, keys(0, 1.75f, 5, 0.6f, 8, -1.1f, 15, -1.05f, 24, 1.2f))
                        .channel("item", Channel.Y, keys(0, 5, 8, -7, 15, -6, 24, 0))
                        .channel("item", Channel.X, keys(0, 4, 8, 0, 24, 0))
                        .build());
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 40)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 14, -3.1f, 18, -3.1f, 20, -1.8f,
                                22, -0.3f, 30, -0.35f, 40, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 14, -3.1f, 18, -3.1f, 22, -0.4f,
                                30, -0.45f, 40, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.6f, 14, 0.15f, 22, 0.3f, 40, 0.6f))
                        .channel("body", Channel.YAW, keys(0, 0, 14, -0.1f, 22, 0.1f, 40, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 14, 1.57f, 18, 1.6f, 20, 0.6f, 22, -1.0f,
                                30, -0.95f, 40, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 40)
                        .channel("item", Channel.PITCH, keys(0, 1.2f, 14, 1.95f, 18, 2.0f, 22, -1.2f, 30, -1.15f,
                                40, 1.2f))
                        .channel("item", Channel.Y, keys(0, 0, 14, 9, 18, 9, 22, -8, 30, -7, 40, 0))
                        .channel("item", Channel.X, keys(0, 0, 14, -2, 22, 0, 40, 0))
                        .build());
        // A cross guard: the blade held flat across the front of the body, rising to the left.
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 5)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -1.4f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 5, 0.35f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -1.5f))
                        .channel("support_arm", Channel.YAW, keys(0, 0.1f, 5, 0.5f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, GUARD_PITCH))
                        .channel("item", Channel.YAW, keys(0, 0, 5, GUARD_YAW))
                        .channel("item", Channel.ROLL, keys(0, 0, 5, GUARD_ROLL))
                        .build(),
                Clip.builder(FIRST_PERSON, 5)
                        .channel("item", Channel.PITCH, keys(0, 1.2f, 5, GUARD_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 0, 5, GUARD_FIRST_PERSON_YAW))
                        .channel("item", Channel.ROLL, keys(0, 0.3f, 5, 0))
                        .channel("item", Channel.X, keys(0, 0, 5, -1))
                        .channel("item", Channel.Y, keys(0, 0, 5, -2))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 10)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.4f, 3, -1.6f, 10, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0.35f, 10, 0))
                        .channel("main_arm", Channel.Z, keys(0, 0, 3, -2.5f, 10, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.5f, 3, -1.7f, 10, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, GUARD_PITCH, 10, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, GUARD_YAW, 3, GUARD_YAW * 0.85f, 10, 0))
                        .channel("item", Channel.ROLL, keys(0, GUARD_ROLL, 3, GUARD_ROLL, 10, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 10)
                        .channel("item", Channel.Z, keys(0, 0, 3, -5, 10, 0))
                        .channel("item", Channel.PITCH, keys(0, GUARD_FIRST_PERSON_PITCH, 10, 1.2f))
                        .channel("item", Channel.YAW, keys(0, GUARD_FIRST_PERSON_YAW, 10, 0))
                        .channel("item", Channel.ROLL, keys(0, 0, 10, 0.3f))
                        .build());
        // The riposte: from the guard the blade dips, then rises through the front as the blow lands and
        // finishes high over the shoulder.
        clips(WarriorMove.COUNTER,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, -0.6f, 3.6f, -0.35f, 8, -1.45f, 11, -2.4f,
                                14, -2.3f, 20, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, -0.7f, 3.6f, -0.45f, 8, -1.4f,
                                11, -2.2f, 20, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 3.6f, -0.45f, 8, 0.25f, 11, 0.65f, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.0f, 3.6f, -0.5f, 8, 0.05f, 11, 1.9f,
                                14, 1.8f, 20, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.PITCH, keys(0, 0.0f, 3.6f, -0.7f, 8, 0.4f, 11, 1.7f,
                                14, 1.6f, 20, 1.2f))
                        .channel("item", Channel.YAW, keys(0, 0, 3.6f, 0.6f, 8, 0.1f, 11, -0.5f, 20, 0))
                        .build());
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.15f);
        if (input.sprinting()) {
            out.set(MAIN, Channel.PITCH, 0.4f + sway);
            out.set(SUPPORT, Channel.PITCH, 0.2f - sway);
            out.set(SUPPORT, Channel.YAW, 0.2f);
            out.set(GRIP, Channel.PITCH, -0.7f);
        } else {
            float breathe = (float) Math.sin(input.time() * 0.06f) * 0.03f;
            out.set(MAIN, Channel.PITCH, REST_MAIN + sway + breathe);
            out.set(SUPPORT, Channel.PITCH, REST_SUPPORT + sway * 0.5f + breathe);
            out.set(SUPPORT, Channel.YAW, 0.1f);
            out.set(GRIP, Channel.PITCH, REST_GRIP + Math.abs(sway) * 0.15f);
        }
        out.set(MAIN, Channel.YAW, -0.1f);
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.06f) * 0.3f;
        float step = stride(input, WALK_FREQUENCY, 1.4f);
        out.set(ITEM, Channel.PITCH, 1.2f);
        out.set(ITEM, Channel.ROLL, 0.3f);
        out.set(ITEM, Channel.Y, bob + Math.abs(step) * 0.8f);
        if (input.sprinting()) {
            out.set(ITEM, Channel.PITCH, -0.4f);
            out.set(ITEM, Channel.Y, -4.0f + step);
        }
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // Held low and to the side, so the huge blade frames the view instead of covering it.
        out.add(ITEM, Channel.X, 4.0f);
        out.add(ITEM, Channel.Y, -2.0f);
    }

    @Override
    public float blendTicks(Input input) {
        // A heavy blade takes longer to change direction.
        return super.blendTicks(input) * 1.4f;
    }

    @Override
    public float firstPersonScale() {
        // The huge blade is drawn smaller in first person so it frames the view instead of covering it.
        return 0.5f;
    }
}
