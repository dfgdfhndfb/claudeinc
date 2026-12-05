package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Twin Abyss Blades: one blade in each hand, held low and forward, ready. Everything is quick and
 * snappy: a slash from the right blade, then from the left, a double whirl, a lunge with both blades forward, and
 * the cross strike (both raised and brought down crossing). In the air the blades cut in turn; the charge crouches
 * with both blades swept back and releases into a dash; Phantom Dance is a storm of alternating cuts ending in a
 * crossing blow; the block crosses the blades in front. Sprinting carries them low behind, like wings.
 */
public final class TwinBladesMotion extends WeaponMotion {

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float REST_MAIN = -0.45f;
    private static final float REST_SUPPORT = -0.45f;
    /** At rest both blades point forward and a little up. */
    /** At rest both blades point forward and down, relaxed but ready. */
    private static final float REST_GRIP = -0.9f;
    private static final float REST_FIRST_PERSON_PITCH = 0.45f;
    /** Ticks of Phantom Dance's strikes (spec SPECIAL 40/6, 10, 14, 18, 22, 26, 32). */
    private static final float[] DANCE_STRIKES = {6, 10, 14, 18, 22, 26};
    private static final float DANCE_FINISH = 32.0f;
    private static final float SPECIAL_LENGTH = 40.0f;
    private static final float WHIRL_START = 2.0f;
    private static final float WHIRL_END = 7.0f;
    private static final float WHIRL_LENGTH = 10.0f;

    /** Declared after the key tables above, which the constructor reads. */
    public static final TwinBladesMotion INSTANCE = new TwinBladesMotion();

    private TwinBladesMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.2f, 6, -1.7f, 14, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 6, -0.8f, 14, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.2f, 6, -1.7f, 14, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 6, 0.8f, 14, 0))
                        .channel("item", Channel.PITCH, keys(0, -1.2f, 6, 1.4f, 14, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, -1.2f, 6, 1.4f, 14, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.Y, keys(0, -10, 7, 2, 14, 0))
                        .channel("item", Channel.X, keys(0, 0, 7, -4, 14, 0))
                        .channel("item", Channel.YAW, keys(0, 0, 7, 0.6f, 14, 0))
                        .channel("off_item", Channel.Y, keys(0, -10, 7, 2, 14, 0))
                        .channel("off_item", Channel.X, keys(0, 0, 7, -4, 14, 0))
                        .channel("off_item", Channel.YAW, keys(0, 0, 7, 0.6f, 14, 0))
                        .build());
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 1, -1.9f, 3, -1.1f, 5, -0.8f,
                                8, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 1, 0.6f, 3, -0.9f, 5, -1.0f, 8, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 1, -0.3f, 3, 0.35f, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 1, 1.0f, 3, -0.1f, 5, -0.2f,
                                8, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("item", Channel.YAW, keys(0, 0, 1, -0.7f, 3, 1.0f, 5, 1.1f, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 1, 0.9f, 3, 0.0f,
                                8, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 1, 4, 3, -8, 5, -9, 8, 0))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 1, -1.9f, 3, -1.1f, 5, -0.8f,
                                8, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 1, -0.6f, 3, 0.9f, 5, 1.0f, 8, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 1, 0.3f, 3, -0.35f, 8, 0))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 1, 1.0f, 3, -0.1f, 5, -0.2f,
                                8, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("off_item", Channel.YAW, keys(0, 0, 1, -0.7f, 3, 1.0f, 5, 1.1f, 8, 0))
                        .channel("off_item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 1, 0.9f, 3, 0.0f,
                                8, REST_FIRST_PERSON_PITCH))
                        .channel("off_item", Channel.X, keys(0, 0, 1, 4, 3, -8, 5, -9, 8, 0))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 10)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -1.45f, 7, -1.45f, 10, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 2, 1.2f, 7, 1.2f, 10, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 2, -1.45f, 7, -1.45f,
                                10, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 2, -1.2f, 7, -1.2f, 10, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 2, 0.0f, 7, 0.0f, 10, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 2, 0.0f, 7, 0.0f, 10, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 10)
                        .channel("item", Channel.YAW, keys(0, 0, 2, -1.2f, 4, 1.3f, 7, 1.3f, 10, 0))
                        .channel("item", Channel.X, keys(0, 0, 2, 6, 4, -9, 7, -9, 10, 0))
                        .channel("off_item", Channel.YAW, keys(0, 0, 4, -1.2f, 6, 1.3f, 8, 1.3f, 10, 0))
                        .channel("off_item", Channel.X, keys(0, 0, 4, 6, 6, -9, 8, -9, 10, 0))
                        .build());
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 12)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, 0.3f, 5, -1.55f, 8, -1.5f,
                                12, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 2, 1.5f, 5, -2.5f, 8, -2.0f, 12, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 2, 0.3f, 5, -1.55f, 8, -1.5f,
                                12, REST_SUPPORT))
                        .channel("support_arm", Channel.Z, keys(0, 0, 2, 1.5f, 5, -2.5f, 8, -2.0f, 12, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 2, 0.5f, 5, -0.05f, 8, 0.0f,
                                12, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 2, 0.5f, 5, -0.05f, 8, 0.0f,
                                12, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 12)
                        .channel("item", Channel.Z, keys(0, 0, 2, 4, 5, -8, 8, -7, 12, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 0.0f, 8, 0.0f,
                                12, REST_FIRST_PERSON_PITCH))
                        .channel("off_item", Channel.Z, keys(0, 0, 2, 4, 5, -8, 8, -7, 12, 0))
                        .channel("off_item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 0.0f, 8, 0.0f,
                                12, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_5,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -2.6f, 7, -0.9f, 11, -0.95f,
                                16, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 5, -0.4f, 7, 0.5f, 11, 0.5f, 16, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -2.6f, 7, -0.9f, 11, -0.95f,
                                16, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 5, 0.4f, 7, -0.5f, 11, -0.5f, 16, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 2.0f, 7, -0.4f, 11, -0.35f,
                                16, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 5, 2.0f, 7, -0.4f, 11, -0.35f,
                                16, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 1.6f, 7, -0.6f,
                                11, -0.55f, 16, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 5, 2, 7, -7, 11, -7, 16, 0))
                        .channel("item", Channel.Y, keys(0, 0, 5, 7, 7, -3, 16, 0))
                        .channel("off_item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 1.6f, 7, -0.6f,
                                11, -0.55f, 16, REST_FIRST_PERSON_PITCH))
                        .channel("off_item", Channel.X, keys(0, 0, 5, 2, 7, -7, 11, -7, 16, 0))
                        .channel("off_item", Channel.Y, keys(0, 0, 5, 7, 7, -3, 16, 0))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -2.4f, 4, -0.7f, 8, -0.8f,
                                14, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 4, -0.5f, 6, -2.4f, 8, -0.7f,
                                14, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 4, 0.3f, 8, -0.3f, 14, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 2, 1.8f, 4, -0.6f, 8, -0.5f, 14, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 6, 1.8f, 8, -0.6f, 11, -0.5f,
                                14, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 2, 1.4f, 4, -0.6f,
                                14, REST_FIRST_PERSON_PITCH))
                        .channel("off_item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, 1.4f, 8, -0.6f,
                                14, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 16, 0.7f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 16, 0.3f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 16, 0.7f))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 16, -0.3f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 16, -0.2f))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 16, -0.2f))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.Y, keys(0, 0, 16, -5))
                        .channel("item", Channel.Z, keys(0, 0, 16, 5))
                        .channel("item", Channel.YAW, keys(0, 0, 16, -0.5f))
                        .channel("off_item", Channel.Y, keys(0, 0, 16, -5))
                        .channel("off_item", Channel.Z, keys(0, 0, 16, 5))
                        .channel("off_item", Channel.YAW, keys(0, 0, 16, -0.5f))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.7f, 3, -1.5f, 5, -1.4f, 9, -1.3f, 14, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0.3f, 3, -0.2f, 5, 0.7f, 9, 0.7f, 14, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.7f, 3, -1.5f, 5, -1.4f, 9, -1.3f,
                                14, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, -0.3f, 3, 0.2f, 5, -0.7f, 9, -0.7f, 14, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.2f, 3, 0.0f, 5, -0.2f, 14, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, -0.2f, 3, 0.0f, 5, -0.2f, 14, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.Z, keys(0, 5, 3, -8, 5, -6, 14, 0))
                        .channel("item", Channel.X, keys(0, 0, 3, -2, 5, 6, 9, 6, 14, 0))
                        .channel("item", Channel.YAW, keys(0, -0.5f, 3, 0.4f, 5, -0.8f, 9, -0.8f, 14, 0))
                        .channel("off_item", Channel.Z, keys(0, 5, 3, -8, 5, -6, 14, 0))
                        .channel("off_item", Channel.X, keys(0, 0, 3, -2, 5, 6, 9, 6, 14, 0))
                        .channel("off_item", Channel.YAW, keys(0, -0.5f, 3, 0.4f, 5, -0.8f, 9, -0.8f, 14, 0))
                        .build());
        clips(WarriorMove.SPECIAL, danceThirdPerson(), danceFirstPerson());
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 4)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -1.5f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 4, -0.5f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 4, -1.5f))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 4, 0.5f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 1.0f))
                        .channel("item", Channel.ROLL, keys(0, 0, 4, 0.6f))
                        .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, 4, 1.0f))
                        .channel("off_item", Channel.ROLL, keys(0, 0, 4, -0.6f))
                        .build(),
                Clip.builder(FIRST_PERSON, 4)
                        .channel("item", Channel.X, keys(0, 0, 4, -6))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 1.0f))
                        .channel("item", Channel.ROLL, keys(0, 0, 4, 0.7f))
                        .channel("off_item", Channel.X, keys(0, 0, 4, -6))
                        .channel("off_item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 1.0f))
                        .channel("off_item", Channel.ROLL, keys(0, 0, 4, 0.7f))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.5f, 2, -1.6f, 8, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, -0.5f, 2, 0.5f, 8, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.5f, 2, -1.6f, 8, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.5f, 2, -0.5f, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 1.0f, 8, REST_GRIP))
                        .channel("off_item", Channel.PITCH, keys(0, 1.0f, 8, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("item", Channel.X, keys(0, -6, 2, 5, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 1.0f, 8, REST_FIRST_PERSON_PITCH))
                        .channel("off_item", Channel.X, keys(0, -6, 2, 5, 8, 0))
                        .channel("off_item", Channel.PITCH, keys(0, 1.0f, 8, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COUNTER,
                Clip.builder(THIRD_PERSON, 10)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 1, -1.8f, 3, -0.9f, 10, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 1, 0.6f, 3, -0.9f, 10, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 4, -1.8f, 6, -0.9f,
                                10, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 4, -0.6f, 6, 0.9f, 10, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 3, 0.35f, 6, -0.35f, 10, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 10)
                        .channel("item", Channel.YAW, keys(0, 0, 1, -0.7f, 3, 1.0f, 10, 0))
                        .channel("item", Channel.X, keys(0, 0, 1, 4, 3, -8, 10, 0))
                        .channel("off_item", Channel.YAW, keys(0, 0, 4, -0.7f, 6, 1.0f, 10, 0))
                        .channel("off_item", Channel.X, keys(0, 0, 4, 4, 6, -8, 10, 0))
                        .build());
    }

    /**
     * Phantom Dance in third person: a cut at every strike, the blades taking turns, then both raised and brought
     * down crossing for the finish.
     */
    private static Clip danceThirdPerson() {
        int keyCount = DANCE_STRIKES.length * 2 + 5;
        float[] mainPitch = new float[keyCount * 2];
        float[] supportPitch = new float[keyCount * 2];
        float[] mainYaw = new float[keyCount * 2];
        float[] supportYaw = new float[keyCount * 2];
        float[] body = new float[keyCount * 2];
        int key = 0;
        key = set(key, 0, REST_MAIN, REST_SUPPORT, 0, 0, 0, mainPitch, supportPitch, mainYaw, supportYaw, body);
        for (int i = 0; i < DANCE_STRIKES.length; i++) {
            boolean right = i % 2 == 0;
            float strike = DANCE_STRIKES[i];
            // Wound up two ticks before the strike, the cut lands on it.
            key = set(key, strike - 2, right ? -1.9f : -0.6f, right ? -0.6f : -1.9f, right ? 0.6f : 0.0f,
                    right ? 0.0f : -0.6f, right ? -0.3f : 0.3f, mainPitch, supportPitch, mainYaw, supportYaw, body);
            key = set(key, strike, right ? -1.0f : -0.7f, right ? -0.7f : -1.0f, right ? -0.9f : 0.0f,
                    right ? 0.0f : 0.9f, right ? 0.35f : -0.35f, mainPitch, supportPitch, mainYaw, supportYaw, body);
        }
        key = set(key, DANCE_FINISH - 3, -2.7f, -2.7f, -0.4f, 0.4f, 0, mainPitch, supportPitch, mainYaw, supportYaw,
                body);
        key = set(key, DANCE_FINISH, -0.9f, -0.9f, 0.5f, -0.5f, 0, mainPitch, supportPitch, mainYaw, supportYaw,
                body);
        key = set(key, DANCE_FINISH + 4, -0.95f, -0.95f, 0.5f, -0.5f, 0, mainPitch, supportPitch, mainYaw,
                supportYaw, body);
        set(key, SPECIAL_LENGTH, REST_MAIN, REST_SUPPORT, 0, 0, 0, mainPitch, supportPitch, mainYaw, supportYaw,
                body);
        return Clip.builder(THIRD_PERSON, SPECIAL_LENGTH)
                .channel("main_arm", Channel.PITCH, keys(mainPitch))
                .channel("main_arm", Channel.YAW, keys(mainYaw))
                .channel("support_arm", Channel.PITCH, keys(supportPitch))
                .channel("support_arm", Channel.YAW, keys(supportYaw))
                .channel("body", Channel.YAW, keys(body))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, DANCE_FINISH - 3, 2.0f, DANCE_FINISH, -0.4f,
                        SPECIAL_LENGTH, REST_GRIP))
                .channel("off_item", Channel.PITCH, keys(0, REST_GRIP, DANCE_FINISH - 3, 2.0f, DANCE_FINISH, -0.4f,
                        SPECIAL_LENGTH, REST_GRIP))
                .build();
    }

    /** Phantom Dance in first person: the blades cut across the view in turn, then cross. */
    private static Clip danceFirstPerson() {
        int keyCount = DANCE_STRIKES.length + 5;
        float[] mainYaw = new float[keyCount * 2];
        float[] offYaw = new float[keyCount * 2];
        int key = 0;
        mainYaw[0] = 0;
        mainYaw[1] = 0;
        offYaw[0] = 0;
        offYaw[1] = 0;
        key++;
        for (int i = 0; i < DANCE_STRIKES.length; i++) {
            boolean right = i % 2 == 0;
            mainYaw[key * 2] = DANCE_STRIKES[i];
            mainYaw[key * 2 + 1] = right ? 1.1f : -0.5f;
            offYaw[key * 2] = DANCE_STRIKES[i];
            offYaw[key * 2 + 1] = right ? -0.5f : 1.1f;
            key++;
        }
        float[][] tail = {{DANCE_FINISH - 3, 0}, {DANCE_FINISH, 0.6f}, {DANCE_FINISH + 4, 0.6f}};
        for (float[] point : tail) {
            mainYaw[key * 2] = point[0];
            mainYaw[key * 2 + 1] = point[1];
            offYaw[key * 2] = point[0];
            offYaw[key * 2 + 1] = point[1];
            key++;
        }
        mainYaw[key * 2] = SPECIAL_LENGTH;
        offYaw[key * 2] = SPECIAL_LENGTH;
        return Clip.builder(FIRST_PERSON, SPECIAL_LENGTH)
                .channel("item", Channel.YAW, keys(mainYaw))
                .channel("off_item", Channel.YAW, keys(offYaw))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, DANCE_FINISH - 3, 1.5f,
                        DANCE_FINISH, -0.6f, SPECIAL_LENGTH, REST_FIRST_PERSON_PITCH))
                .channel("off_item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, DANCE_FINISH - 3, 1.5f,
                        DANCE_FINISH, -0.6f, SPECIAL_LENGTH, REST_FIRST_PERSON_PITCH))
                .channel("item", Channel.X, keys(0, 0, 6, -4, DANCE_FINISH, -7, SPECIAL_LENGTH, 0))
                .channel("off_item", Channel.X, keys(0, 0, 6, -4, DANCE_FINISH, -7, SPECIAL_LENGTH, 0))
                .build();
    }

    /** Writes one key (time and five values) into the dance's key arrays; returns the next key's index. */
    private static int set(int key, float time, float mainPitch, float supportPitch, float mainYaw, float supportYaw,
                           float body, float[] mainPitches, float[] supportPitches, float[] mainYaws,
                           float[] supportYaws, float[] bodies) {
        float[][] tracks = {mainPitches, supportPitches, mainYaws, supportYaws, bodies};
        float[] values = {mainPitch, supportPitch, mainYaw, supportYaw, body};
        for (int i = 0; i < tracks.length; i++) {
            tracks[i][key * 2] = time;
            tracks[i][key * 2 + 1] = values[i];
        }
        return key + 1;
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.25f);
        if (input.sprinting()) {
            // Blades swept low behind, like wings.
            out.set(MAIN, Channel.PITCH, 0.9f + sway * 0.4f);
            out.set(SUPPORT, Channel.PITCH, 0.9f - sway * 0.4f);
            out.set(MAIN, Channel.ROLL, 0.25f);
            out.set(SUPPORT, Channel.ROLL, -0.25f);
            out.set(GRIP, Channel.PITCH, -0.6f);
            out.set(OFF_GRIP, Channel.PITCH, -0.6f);
            return;
        }
        float breathe = (float) Math.sin(input.time() * 0.08f) * 0.04f;
        out.set(MAIN, Channel.PITCH, REST_MAIN + sway + breathe);
        out.set(SUPPORT, Channel.PITCH, REST_SUPPORT - sway + breathe);
        out.set(MAIN, Channel.YAW, 0.1f);
        out.set(SUPPORT, Channel.YAW, -0.1f);
        out.set(GRIP, Channel.PITCH, REST_GRIP);
        out.set(OFF_GRIP, Channel.PITCH, REST_GRIP);
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.08f) * 0.35f;
        float step = stride(input, WALK_FREQUENCY, 1.2f);
        for (int part : new int[] {ITEM, OFF_ITEM}) {
            out.set(part, Channel.PITCH, input.sprinting() ? -0.5f : REST_FIRST_PERSON_PITCH);
            out.set(part, Channel.Y, (input.sprinting() ? -3.0f : 0.0f) + bob + Math.abs(step) * 0.6f);
            // Rolled so the flat of each blade, not its edge, faces the camera.
            out.set(part, Channel.ROLL, 0.9f);
        }
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // Both blades a little further in, so they frame the crosshair.
        out.add(ITEM, Channel.X, -1.0f);
        out.add(OFF_ITEM, Channel.X, -1.0f);
        out.add(ITEM, Channel.Y, -3.0f);
        out.add(OFF_ITEM, Channel.Y, -3.0f);
    }

    @Override
    public float blendTicks(Input input) {
        // The lightest weapon changes direction fastest.
        return super.blendTicks(input) * 0.75f;
    }

    @Override
    public float bodySpin(Input input) {
        return input.move() == WarriorMove.COMBO_3 ? fullTurn(input, WHIRL_START, WHIRL_END, WHIRL_LENGTH) : 0.0f;
    }

    @Override
    public float firstPersonScale() {
        // Smaller in first person so the two blades frame the crosshair instead of crowding it.
        return 0.75f;
    }
}
