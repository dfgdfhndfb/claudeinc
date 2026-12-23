package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Cataclysm Maul: the head hangs low in front, held in both hands, and every blow is a swing of the
 * whole body. A side swing, an overhead blow, a two-handed smash into the ground, a ram with the head forward
 * behind the dash, a plunge from the air, the charge with the maul cocked over the shoulder, and Ground Collapse
 * (raised straight up, a held breath, and brought down with everything). Carried on the shoulder when sprinting.
 * The maul cannot block.
 */
public final class CataclysmMaulMotion extends WeaponMotion {

    public static final CataclysmMaulMotion INSTANCE = new CataclysmMaulMotion();

    /**
     * A separate instance for another weapon that shares this motion's choreography.
     * Each WeaponMotion is bound to exactly one weapon spec and its own model anchors.
     */
    public static CataclysmMaulMotion create() {
        return new CataclysmMaulMotion();
    }

    private static final float WALK_FREQUENCY = 0.6662f;
    /**
     * At rest the maul lies on top of the shoulder, its head up behind it: the hand is raised in front of the
     * shoulder so the haft clears it, and the weapon's angle (which only the grip sets) runs back over it.
     */
    private static final float REST_GRIP = 2.6f;
    private static final float REST_MAIN = -1.3f;
    private static final float REST_SUPPORT = -0.15f;
    private static final float REST_FIRST_PERSON_PITCH = 0.25f;

    private CataclysmMaulMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.3f, 9, -2.4f, 22, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.1f, 10, -2.2f, 22, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, -1.4f, 9, 2.2f, 14, 1.0f, 22, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.Y, keys(0, -14, 10, 4, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.6f, 10, 1.3f, 22, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 8, -1.2f, 11, -1.3f, 17, -1.0f,
                                22, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 8, 0.85f, 11, -0.95f, 17, -1.0f, 22, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 8, -1.1f, 17, -1.0f,
                                22, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.5f, 8, 1.0f, 11, -0.1f, 22, 0.5f))
                        .channel("body", Channel.YAW, keys(0, 0, 8, -0.85f, 11, 0.85f, 17, 0.95f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 8, 0.25f, 11, 0.0f, 17, -0.1f,
                                22, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.YAW, keys(0, 0, 8, -1.0f, 11, 1.25f, 17, 1.3f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 8, 0.2f, 17, 0.1f,
                                22, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 8, 6, 11, -9, 17, -10, 22, 0))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 9, -2.9f, 12, -0.5f, 18, -0.55f,
                                24, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 9, -2.8f, 12, -0.6f,
                                24, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 9, -0.15f, 12, 0.1f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 9, 2.5f, 11, 0.9f, 12, -0.9f, 18, -0.85f,
                                24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 9, 1.6f, 12, -1.0f,
                                18, -0.95f, 24, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 9, 6, 12, -6, 18, -5, 24, 0))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 26)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 10, -3.0f, 13, -0.3f, 20, -0.3f,
                                26, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 10, 0.35f, 13, 0, 26, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 10, -2.9f, 13, -0.4f,
                                26, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 10, -0.6f, 13, 0.2f, 26, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 10, 2.6f, 12, 0.6f, 13, -1.25f,
                                20, -1.2f, 26, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 26)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 10, 1.8f, 13, -1.3f,
                                20, -1.25f, 26, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 0, 10, -0.4f, 13, 0, 26, 0))
                        .channel("item", Channel.Y, keys(0, 0, 10, 7, 13, -8, 20, -7, 26, 0))
                        .build());
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -1.0f, 9, -1.3f, 14, -1.25f,
                                20, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 5, 1.5f, 9, -3.0f, 14, -2.5f, 20, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -1.0f, 9, -1.3f,
                                20, REST_SUPPORT))
                        .channel("support_arm", Channel.Z, keys(0, 0, 5, 1.5f, 9, -3.0f, 14, -2.5f, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 0.1f, 9, 0.0f, 14, 0.0f,
                                20, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.Z, keys(0, 0, 5, 3, 9, -8, 14, -7, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 0.05f, 14, 0.0f,
                                20, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 9, -3, 20, 0))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.9f, 10, -0.3f, 16, -0.35f,
                                22, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -2.8f, 10, -0.4f,
                                22, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 2.5f, 10, -1.3f, 16, -1.25f,
                                22, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, 1.7f, 10, -1.3f,
                                16, -1.2f, 22, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 6, 6, 10, -8, 22, 0))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 20, -2.6f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 20, 0.35f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 20, -2.5f))
                        .channel("body", Channel.YAW, keys(0, 0, 20, -0.4f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 20, 2.3f))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 20, 1.7f))
                        .channel("item", Channel.Y, keys(0, 0, 20, 6))
                        .channel("item", Channel.X, keys(0, 0, 20, 4))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, -2.6f, 6, -1.4f, 9, -0.3f, 16, -0.35f,
                                24, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0.35f, 9, 0, 24, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -2.5f, 9, -0.4f, 16, -0.45f,
                                24, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, -0.4f, 9, 0.25f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, 2.3f, 6, 0.8f, 9, -1.3f, 16, -1.25f, 24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.PITCH, keys(0, 1.7f, 6, 0.5f, 9, -1.3f, 16, -1.25f,
                                24, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 6, 9, -8, 16, -7, 24, 0))
                        .channel("item", Channel.X, keys(0, 4, 9, 0, 24, 0))
                        .build());
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 34)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 12, -3.1f, 16, -3.1f, 17, -2.0f,
                                18, -0.3f, 26, -0.3f, 34, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 12, -3.1f, 16, -3.1f,
                                18, -0.4f, 26, -0.4f, 34, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.5f, 12, 0.15f, 18, 0.3f, 34, 0.5f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 12, 1.57f, 16, 1.6f, 17, 0.4f, 18, -1.3f,
                                26, -1.3f, 34, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 34)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 12, 2.0f, 16, 2.05f,
                                18, -1.35f, 26, -1.3f, 34, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 12, 9, 16, 9, 18, -9, 26, -8, 34, 0))
                        .build());
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.15f);
        if (input.sprinting()) {
            out.set(MAIN, Channel.PITCH, -0.8f + sway * 0.5f);
            out.set(SUPPORT, Channel.PITCH, 0.6f - sway);
            out.set(GRIP, Channel.PITCH, 2.2f);
        } else {
            float breathe = (float) Math.sin(input.time() * 0.07f) * 0.03f;
            out.set(MAIN, Channel.PITCH, REST_MAIN + sway + breathe);
            out.set(SUPPORT, Channel.PITCH, REST_SUPPORT + sway + breathe);
            out.set(SUPPORT, Channel.YAW, 0.1f);
            // The head bobs a little with the steps.
            out.set(GRIP, Channel.PITCH, REST_GRIP - sway * 0.2f);
        }
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.07f) * 0.3f;
        float step = stride(input, WALK_FREQUENCY, 1.4f);
        out.set(ITEM, Channel.PITCH, REST_FIRST_PERSON_PITCH - step * 0.03f);
        out.set(ITEM, Channel.Y, bob + Math.abs(step) * 0.8f);
        if (input.sprinting()) {
            out.set(ITEM, Channel.PITCH, 1.1f);
            out.set(ITEM, Channel.Y, -3.0f + step);
            out.set(ITEM, Channel.ROLL, 0.4f);
        }
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // Gripped near the head so it stays in view, low and right of the crosshair, leaning in a little.
        out.add(ITEM, Channel.Z, 3.0f);
        out.add(ITEM, Channel.X, 5.0f);
        out.add(ITEM, Channel.Y, -3.0f);
        out.add(ITEM, Channel.ROLL, -0.3f);
    }

    @Override
    public float blendTicks(Input input) {
        return super.blendTicks(input) * 1.3f;
    }

    @Override
    public float firstPersonScale() {
        // Drawn smaller in first person so the head frames the view instead of filling it.
        return 0.7f;
    }
}
