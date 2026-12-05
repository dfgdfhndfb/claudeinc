package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Worldsplitter Greatblade: held low and forward in both hands, point raised, poised rather than
 * shouldered: heavy but controlled. A heavy horizontal blow, a vertical blow from overhead, a lunge behind a short
 * dash, a double slash (down from the right, then from the left), a plunge from the air, the charge with the blade
 * raised back over the shoulder, and Worldsplitter: the blade lifted straight up in both hands and held there,
 * trembling with each pulse of gathering energy, then brought down with everything. The block shows the flat of
 * the blade. Dragged low behind when sprinting.
 */
public final class WorldsplitterMotion extends WeaponMotion {

    private static final float WALK_FREQUENCY = 0.6662f;
    /** The blocking guard: the blade's direction (by the grip) and its flat turned to face the enemy. */
    private static final float GUARD_PITCH = 1.86f;
    private static final float GUARD_YAW = 1.02f;
    private static final float GUARD_ROLL = 1.57f;
    /** The guard in first person: the blade rising across the view to the left, its flat facing the eyes. */
    private static final float GUARD_FIRST_PERSON_PITCH = 0.9f;
    private static final float GUARD_FIRST_PERSON_YAW = 1.2f;
    private static final float REST_MAIN = -1.4f;
    private static final float REST_SUPPORT = -0.15f;
    private static final float REST_SUPPORT_YAW = 0.1f;
    /** At rest the blade points forward and a little up. */
    /**
     * At rest the greatblade lies on top of the shoulder, the blade reaching up behind it, steep enough for its
     * very wide blade to clear the shoulder.
     */
    private static final float REST_GRIP = 2.45f;
    private static final float REST_FIRST_PERSON_PITCH = 0.7f;

    /** Declared after the constants above, which the constructor reads. */
    public static final WorldsplitterMotion INSTANCE = new WorldsplitterMotion();

    private WorldsplitterMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.3f, 12, -3.0f, 24, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.1f, 12, -2.9f, 24, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 12, 0.2f, 24, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, -1.3f, 12, 1.57f, 24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.Y, keys(0, -14, 12, 8, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.5f, 12, 1.9f, 24, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 8, -1.35f, 11, -1.4f, 17, -1.2f,
                                24, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 8, 0.9f, 11, -1.0f, 17, -1.1f, 24, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 8, -1.3f, 17, -1.1f,
                                24, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 8, 1.1f, 11, 0.0f,
                                24, REST_SUPPORT_YAW))
                        .channel("body", Channel.YAW, keys(0, 0, 8, -0.95f, 11, 0.9f, 17, 1.0f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 8, 0.3f, 11, 0.1f, 17, 0.15f,
                                24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.YAW, keys(0, 0, 8, -1.1f, 11, 1.2f, 17, 1.35f, 24, 0))
                        .channel("item", Channel.X, keys(0, 0, 8, 8, 11, -10, 17, -11, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 8, 0.2f, 17, 0.1f,
                                24, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 26)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 9, -3.0f, 12, -0.4f, 19, -0.45f,
                                26, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 9, -2.9f, 12, -0.5f,
                                26, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 9, 0.2f,
                                26, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 9, 2.5f, 11, 0.9f, 12, -0.8f, 19, -0.75f,
                                26, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 26)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 9, 1.8f, 12, -1.0f,
                                19, -0.95f, 26, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 9, 7, 12, -7, 19, -6, 26, 0))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -0.9f, 9, -1.55f, 14, -1.5f,
                                22, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 5, 1.5f, 9, -3.0f, 14, -2.5f, 22, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -0.9f, 9, -1.5f,
                                22, REST_SUPPORT))
                        .channel("support_arm", Channel.Z, keys(0, 0, 5, 1.5f, 9, -2.5f, 22, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 5, -0.3f, 9, 0.15f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 0.4f, 9, 0.0f, 14, 0.0f,
                                22, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.Z, keys(0, 0, 5, 4, 9, -10, 14, -9, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 9, 0.05f, 14, 0.05f,
                                22, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 28)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -2.5f, 8, -0.8f, 12, -2.4f,
                                16, -0.8f, 22, -0.85f, 28, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 5, 0.6f, 8, -0.6f, 12, -0.5f, 16, 0.6f,
                                28, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -2.4f, 8, -0.9f, 12, -2.3f,
                                16, -0.9f, 28, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 5, -0.4f, 8, 0.45f, 12, 0.4f, 16, -0.45f, 28, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 2.0f, 8, -0.6f, 12, 2.0f, 16, -0.6f,
                                22, -0.55f, 28, REST_GRIP))
                        .channel("item", Channel.ROLL, keys(0, 0, 5, -0.6f, 8, -0.6f, 12, 0.6f, 16, 0.6f, 28, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 28)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 1.6f, 8, -0.8f,
                                12, 1.6f, 16, -0.8f, 28, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 0, 5, -0.6f, 8, 0.7f, 12, 0.6f, 16, -0.7f, 28, 0))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.9f, 10, -0.3f, 16, -0.35f,
                                24, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -2.8f, 10, -0.4f,
                                24, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 2.4f, 10, -1.1f, 16, -1.05f,
                                24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, 1.7f, 10, -1.2f,
                                16, -1.1f, 24, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 6, 6, 10, -8, 24, 0))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 20, -2.8f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 20, 0.3f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 20, -2.7f))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 20, 0.4f))
                        .channel("body", Channel.YAW, keys(0, 0, 20, -0.45f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 20, 2.0f))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 20, 1.75f))
                        .channel("item", Channel.Y, keys(0, 0, 20, 6))
                        .channel("item", Channel.X, keys(0, 0, 20, 4))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 26)
                        .channel("main_arm", Channel.PITCH, keys(0, -2.8f, 6, -1.5f, 9, -0.5f, 16, -0.55f,
                                26, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0.3f, 9, -0.6f, 16, -0.65f, 26, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -2.7f, 9, -0.6f, 26, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, -0.45f, 9, 0.5f, 16, 0.55f, 26, 0))
                        .channel("item", Channel.PITCH, keys(0, 2.0f, 6, 0.8f, 9, -0.7f, 16, -0.65f, 26, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 26)
                        .channel("item", Channel.PITCH, keys(0, 1.75f, 6, 0.6f, 9, -1.0f, 16, -0.95f,
                                26, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 0, 9, 0.8f, 16, 0.9f, 26, 0))
                        .channel("item", Channel.Y, keys(0, 6, 9, -7, 26, 0))
                        .build());
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 44)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -3.1f, 10, -3.05f, 11, -3.12f,
                                16, -3.05f, 17, -3.12f, 21, -3.1f, 23, -1.8f, 24, -0.3f, 32, -0.35f, 44, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -3.1f, 21, -3.1f, 24, -0.4f,
                                32, -0.45f, 44, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 6, 0.15f, 24, 0.3f,
                                44, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 1.57f, 21, 1.6f, 23, 0.6f, 24, -1.0f,
                                32, -0.95f, 44, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 44)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, 2.0f, 21, 2.05f,
                                24, -1.2f, 32, -1.15f, 44, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 6, 10, 21, 10, 24, -8, 32, -7, 44, 0))
                        .channel("item", Channel.X, keys(0, 0, 10, 0.8f, 11, -0.8f, 16, 0.8f, 17, -0.8f, 21, 0,
                                44, 0))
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
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, GUARD_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 0, 5, GUARD_FIRST_PERSON_YAW))
                        .channel("item", Channel.ROLL, keys(0, 0.35f, 5, 0))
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
                        .channel("item", Channel.PITCH, keys(0, GUARD_FIRST_PERSON_PITCH, 10, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, GUARD_FIRST_PERSON_YAW, 10, 0))
                        .channel("item", Channel.ROLL, keys(0, 0, 10, 0.35f))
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
                                14, 1.6f, 20, REST_FIRST_PERSON_PITCH))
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
            return;
        }
        float breathe = (float) Math.sin(input.time() * 0.06f) * 0.03f;
        out.set(MAIN, Channel.PITCH, REST_MAIN + sway + breathe);
        out.set(SUPPORT, Channel.PITCH, REST_SUPPORT + sway * 0.5f + breathe);
        out.set(SUPPORT, Channel.YAW, REST_SUPPORT_YAW);
        out.set(GRIP, Channel.PITCH, REST_GRIP + Math.abs(sway) * 0.15f);
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.06f) * 0.3f;
        float step = stride(input, WALK_FREQUENCY, 1.4f);
        out.set(ITEM, Channel.PITCH, input.sprinting() ? -0.4f : REST_FIRST_PERSON_PITCH);
        out.set(ITEM, Channel.ROLL, 0.35f);
        out.set(ITEM, Channel.Y, (input.sprinting() ? -4.0f : 0.0f) + bob + Math.abs(step) * 0.8f);
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        out.add(ITEM, Channel.X, 2.5f);
        out.add(ITEM, Channel.Y, -2.0f);
    }

    @Override
    public float blendTicks(Input input) {
        return super.blendTicks(input) * 1.3f;
    }

    @Override
    public float firstPersonScale() {
        // The giant blade is drawn at half size in first person so it frames the view instead of walling it off.
        return 0.5f;
    }
}
