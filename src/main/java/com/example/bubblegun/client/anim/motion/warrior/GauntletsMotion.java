package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

import java.util.ArrayList;
import java.util.List;

/**
 * Motion of the Bubblebreaker Gauntlets: worn, not held, so each gauntlet keeps a fixed turn in its fist (it
 * covers the hand and forearm) and every move is a move of the arms. A boxer's guard at rest; a left jab, a right
 * jab, a left-right-left flurry, a rising uppercut and a two-handed hammer blow; a dive with both fists down from
 * the air; the charge with the right fist cocked back; Bubble Barrage (a storm of alternating punches and one last
 * big blow); and a block with both forearms up. Sprinting pumps the fists like a runner.
 */
public final class GauntletsMotion extends WeaponMotion {

    /** The gauntlet's turn in the fist: its length runs along the forearm, knuckles past the fist. */
    private static final float WORN_TURN = (float) (-Math.PI / 2.0);
    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float GUARD_PITCH = -1.25f;
    private static final float GUARD_MAIN_YAW = -0.35f;
    private static final float GUARD_SUPPORT_YAW = 0.35f;
    private static final float PUNCH_PITCH = -1.6f;
    private static final float PUNCH_REACH = -3.5f;
    private static final float FIRST_PERSON_GUARD_Y = 5.0f;
    private static final float FIRST_PERSON_PUNCH = -8.0f;
    /** Ticks of Bubble Barrage's punches (spec SPECIAL 40/4, 7, ..., 25, 32). */
    private static final float[] BARRAGE_PUNCHES = {4, 7, 10, 13, 16, 19, 22, 25};
    private static final float BARRAGE_FINISH = 32.0f;
    private static final float SPECIAL_LENGTH = 40.0f;

    /** Declared after the key tables above, which the constructor reads. */
    public static final GauntletsMotion INSTANCE = new GauntletsMotion();

    /** Which fist throws a punch. */
    private enum Fist {
        MAIN("main_arm", "item", GUARD_MAIN_YAW, -0.15f),
        SUPPORT("support_arm", "off_item", GUARD_SUPPORT_YAW, 0.15f);

        final String arm;
        final String firstPerson;
        final float guardYaw;
        final float punchYaw;

        Fist(String arm, String firstPerson, float guardYaw, float punchYaw) {
            this.arm = arm;
            this.firstPerson = firstPerson;
            this.guardYaw = guardYaw;
            this.punchYaw = punchYaw;
        }
    }

    private GauntletsMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 12)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.0f, 4, -1.5f, 6, -1.45f, 12, GUARD_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 4, -0.7f, 6, -0.75f, 12, GUARD_MAIN_YAW))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.0f, 4, -1.5f, 6, -1.45f, 12, GUARD_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 4, 0.7f, 6, 0.75f, 12, GUARD_SUPPORT_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 12)
                        .channel("item", Channel.Y, keys(0, -10, 4, 3, 12, FIRST_PERSON_GUARD_Y))
                        .channel("item", Channel.X, keys(0, 0, 4, -6, 6, -6.5f, 12, 0))
                        .channel("off_item", Channel.Y, keys(0, -10, 4, 3, 12, FIRST_PERSON_GUARD_Y))
                        .channel("off_item", Channel.X, keys(0, 0, 4, -6, 6, -6.5f, 12, 0))
                        .build());
        clips(WarriorMove.COMBO_1, punches(7, Fist.SUPPORT, 2), firstPersonPunches(7, Fist.SUPPORT, 2));
        clips(WarriorMove.COMBO_2, punches(7, Fist.MAIN, 2), firstPersonPunches(7, Fist.MAIN, 2));
        clips(WarriorMove.COMBO_3, punches(12, Fist.SUPPORT, 3, 6, 9), firstPersonPunches(12, Fist.SUPPORT, 3, 6, 9));
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, keys(0, GUARD_PITCH, 2, -0.3f, 5, -2.7f, 8, -2.6f,
                                14, GUARD_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, GUARD_MAIN_YAW, 2, 0.1f, 5, -0.2f,
                                14, GUARD_MAIN_YAW))
                        .channel("main_arm", Channel.Z, keys(0, 0, 2, 1.0f, 5, -2.0f, 14, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 2, -0.3f, 5, 0.3f, 14, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.Y, keys(0, FIRST_PERSON_GUARD_Y, 2, -5, 5, 9, 8, 8,
                                14, FIRST_PERSON_GUARD_Y))
                        .channel("item", Channel.Z, keys(0, 0, 2, 2, 5, -4, 14, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.15f, 2, -0.3f, 5, 0.9f, 14, 0.15f))
                        .build());
        clips(WarriorMove.COMBO_5,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, GUARD_PITCH, 5, -2.9f, 8, -0.9f, 12, -0.95f,
                                18, GUARD_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, GUARD_MAIN_YAW, 5, -0.4f, 8, -0.35f,
                                18, GUARD_MAIN_YAW))
                        .channel("support_arm", Channel.PITCH, keys(0, GUARD_PITCH, 5, -2.9f, 8, -0.9f, 12, -0.95f,
                                18, GUARD_PITCH))
                        .channel("support_arm", Channel.YAW, keys(0, GUARD_SUPPORT_YAW, 5, 0.4f, 8, 0.35f,
                                18, GUARD_SUPPORT_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.Y, keys(0, FIRST_PERSON_GUARD_Y, 5, 11, 8, -6, 12, -5,
                                18, FIRST_PERSON_GUARD_Y))
                        .channel("item", Channel.X, keys(0, 0, 5, -5, 8, -4, 18, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.15f, 5, 0.8f, 8, -0.6f, 18, 0.15f))
                        .channel("off_item", Channel.Y, keys(0, FIRST_PERSON_GUARD_Y, 5, 11, 8, -6, 12, -5,
                                18, FIRST_PERSON_GUARD_Y))
                        .channel("off_item", Channel.X, keys(0, 0, 5, -5, 8, -4, 18, 0))
                        .channel("off_item", Channel.PITCH, keys(0, 0.15f, 5, 0.8f, 8, -0.6f, 18, 0.15f))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, GUARD_PITCH, 4, -2.9f, 8, -0.1f, 12, -0.15f,
                                16, GUARD_PITCH))
                        .channel("support_arm", Channel.PITCH, keys(0, GUARD_PITCH, 4, -2.9f, 8, -0.1f, 12, -0.15f,
                                16, GUARD_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, GUARD_MAIN_YAW, 8, -0.2f, 16, GUARD_MAIN_YAW))
                        .channel("support_arm", Channel.YAW, keys(0, GUARD_SUPPORT_YAW, 8, 0.2f,
                                16, GUARD_SUPPORT_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.Y, keys(0, FIRST_PERSON_GUARD_Y, 4, 10, 8, -9, 12, -8,
                                16, FIRST_PERSON_GUARD_Y))
                        .channel("item", Channel.PITCH, keys(0, 0.15f, 4, 0.7f, 8, -1.0f, 16, 0.15f))
                        .channel("off_item", Channel.Y, keys(0, FIRST_PERSON_GUARD_Y, 4, 10, 8, -9, 12, -8,
                                16, FIRST_PERSON_GUARD_Y))
                        .channel("off_item", Channel.PITCH, keys(0, 0.15f, 4, 0.7f, 8, -1.0f, 16, 0.15f))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, GUARD_PITCH, 20, -0.5f))
                        .channel("main_arm", Channel.YAW, keys(0, GUARD_MAIN_YAW, 20, 0.2f))
                        .channel("main_arm", Channel.Z, keys(0, 0, 20, 2.5f))
                        .channel("body", Channel.YAW, keys(0, 0, 20, -0.5f))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.Z, keys(0, 0, 20, 6))
                        .channel("item", Channel.X, keys(0, 0, 20, 3))
                        .channel("item", Channel.Y, keys(0, FIRST_PERSON_GUARD_Y, 20, 0))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, -0.5f, 3, -1.4f, 5, PUNCH_PITCH, 9, -1.55f,
                                16, GUARD_PITCH))
                        .channel("main_arm", Channel.YAW, keys(0, 0.2f, 5, -0.15f, 16, GUARD_MAIN_YAW))
                        .channel("main_arm", Channel.Z, keys(0, 2.5f, 5, -4.5f, 9, -4.0f, 16, 0))
                        .channel("body", Channel.YAW, keys(0, -0.5f, 5, 0.6f, 9, 0.55f, 16, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.Z, keys(0, 6, 5, -11, 9, -10, 16, 0))
                        .channel("item", Channel.X, keys(0, 3, 5, -5, 16, 0))
                        .channel("item", Channel.Y, keys(0, 0, 5, 4, 16, FIRST_PERSON_GUARD_Y))
                        .build());
        clips(WarriorMove.SPECIAL, barrage(), firstPersonBarrage());
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 4)
                        .channel("main_arm", Channel.PITCH, keys(0, GUARD_PITCH, 4, -2.1f))
                        .channel("main_arm", Channel.YAW, keys(0, GUARD_MAIN_YAW, 4, -0.75f))
                        .channel("support_arm", Channel.PITCH, keys(0, GUARD_PITCH, 4, -2.1f))
                        .channel("support_arm", Channel.YAW, keys(0, GUARD_SUPPORT_YAW, 4, 0.75f))
                        .build(),
                Clip.builder(FIRST_PERSON, 4)
                        .channel("item", Channel.Y, keys(0, FIRST_PERSON_GUARD_Y, 4, 7))
                        .channel("item", Channel.X, keys(0, 0, 4, -5))
                        .channel("item", Channel.PITCH, keys(0, 0.15f, 4, 0.9f))
                        .channel("off_item", Channel.Y, keys(0, FIRST_PERSON_GUARD_Y, 4, 7))
                        .channel("off_item", Channel.X, keys(0, 0, 4, -5))
                        .channel("off_item", Channel.PITCH, keys(0, 0.15f, 4, 0.9f))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("main_arm", Channel.PITCH, keys(0, -2.1f, 2, -1.7f, 8, GUARD_PITCH))
                        .channel("main_arm", Channel.Z, keys(0, 0, 2, -2.5f, 8, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -2.1f, 2, -1.7f, 8, GUARD_PITCH))
                        .channel("support_arm", Channel.Z, keys(0, 0, 2, -2.5f, 8, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("item", Channel.Z, keys(0, 0, 2, -5, 8, 0))
                        .channel("item", Channel.Y, keys(0, 7, 8, FIRST_PERSON_GUARD_Y))
                        .channel("off_item", Channel.Z, keys(0, 0, 2, -5, 8, 0))
                        .channel("off_item", Channel.Y, keys(0, 7, 8, FIRST_PERSON_GUARD_Y))
                        .build());
        clips(WarriorMove.COUNTER, punches(8, Fist.SUPPORT, 2, 5), firstPersonPunches(8, Fist.SUPPORT, 2, 5));
    }

    /**
     * Third person punches landing at the given ticks, the fists taking turns from {@code first}: each fist is
     * drawn back a moment before its punch, shoots forward with the shoulder behind it, and returns to the guard.
     */
    private static Clip punches(float length, Fist first, float... at) {
        Clip.Builder clip = Clip.builder(THIRD_PERSON, length);
        List<float[]> body = new ArrayList<>(List.of(new float[] {0, 0}));
        for (Fist fist : Fist.values()) {
            List<float[]> pitch = new ArrayList<>(List.of(new float[] {0, GUARD_PITCH}));
            List<float[]> yaw = new ArrayList<>(List.of(new float[] {0, fist.guardYaw}));
            List<float[]> reach = new ArrayList<>(List.of(new float[] {0, 0}));
            for (int i = 0; i < at.length; i++) {
                if ((i % 2 == 0) != (fist == first)) {
                    continue;
                }
                float hit = at[i];
                float back = Math.max(lastTime(pitch) + 0.5f, hit - 1.5f);
                float returned = i + 1 < at.length ? Math.min(at[i + 1] - 0.5f, hit + 2.5f) : hit + 3.0f;
                pitch.add(new float[] {back, GUARD_PITCH + 0.15f});
                pitch.add(new float[] {hit, PUNCH_PITCH});
                yaw.add(new float[] {hit, fist.punchYaw});
                reach.add(new float[] {back, 1.0f});
                reach.add(new float[] {hit, PUNCH_REACH});
                if (returned < length) {
                    pitch.add(new float[] {returned, GUARD_PITCH});
                    yaw.add(new float[] {returned, fist.guardYaw});
                    reach.add(new float[] {returned, 0});
                }
                if (fist == Fist.MAIN) {
                    body.add(new float[] {hit, 0.3f});
                } else {
                    body.add(new float[] {hit, -0.3f});
                }
            }
            close(pitch, length, GUARD_PITCH);
            close(yaw, length, fist.guardYaw);
            close(reach, length, 0.0f);
            clip.channel(fist.arm, Channel.PITCH, keys(flatten(pitch)))
                    .channel(fist.arm, Channel.YAW, keys(flatten(yaw)))
                    .channel(fist.arm, Channel.Z, keys(flatten(reach)));
        }
        body.sort((a, b) -> Float.compare(a[0], b[0]));
        close(body, length, 0.0f);
        return clip.channel("body", Channel.YAW, keys(flatten(body))).build();
    }

    /** First person punches landing at the given ticks, the fists taking turns from {@code first}. */
    private static Clip firstPersonPunches(float length, Fist first, float... at) {
        Clip.Builder clip = Clip.builder(FIRST_PERSON, length);
        for (Fist fist : Fist.values()) {
            List<float[]> forward = new ArrayList<>(List.of(new float[] {0, 0}));
            List<float[]> inward = new ArrayList<>(List.of(new float[] {0, 0}));
            for (int i = 0; i < at.length; i++) {
                if ((i % 2 == 0) != (fist == first)) {
                    continue;
                }
                float hit = at[i];
                float back = Math.max(lastTime(forward) + 0.5f, hit - 1.5f);
                float returned = i + 1 < at.length ? Math.min(at[i + 1] - 0.5f, hit + 2.5f) : hit + 3.0f;
                forward.add(new float[] {back, 1.5f});
                forward.add(new float[] {hit, FIRST_PERSON_PUNCH});
                inward.add(new float[] {hit, -4.0f});
                if (returned < length) {
                    forward.add(new float[] {returned, 0});
                    inward.add(new float[] {returned, 0});
                }
            }
            close(forward, length, 0.0f);
            close(inward, length, 0.0f);
            clip.channel(fist.firstPerson, Channel.Z, keys(flatten(forward)))
                    .channel(fist.firstPerson, Channel.X, keys(flatten(inward)));
        }
        return clip.build();
    }

    /** Bubble Barrage in third person: alternating punches, then the finishing blow. */
    private static Clip barrage() {
        return punches(SPECIAL_LENGTH, Fist.SUPPORT, withFinish(BARRAGE_PUNCHES));
    }

    /** Bubble Barrage in first person. */
    private static Clip firstPersonBarrage() {
        return firstPersonPunches(SPECIAL_LENGTH, Fist.SUPPORT, withFinish(BARRAGE_PUNCHES));
    }

    /** The barrage's punch ticks plus its finishing blow, thrown by whichever fist's turn it is. */
    private static float[] withFinish(float[] punches) {
        float[] all = new float[punches.length + 1];
        System.arraycopy(punches, 0, all, 0, punches.length);
        all[punches.length] = BARRAGE_FINISH;
        return all;
    }

    private static float lastTime(List<float[]> keys) {
        return keys.get(keys.size() - 1)[0];
    }

    /** Ends a track at the clip's end on a value, unless it already ends there. */
    private static void close(List<float[]> keys, float length, float value) {
        if (lastTime(keys) < length) {
            keys.add(new float[] {length, value});
        }
    }

    private static float[] flatten(List<float[]> keys) {
        float[] pairs = new float[keys.size() * 2];
        for (int i = 0; i < keys.size(); i++) {
            pairs[i * 2] = keys.get(i)[0];
            pairs[i * 2 + 1] = keys.get(i)[1];
        }
        return pairs;
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.2f);
        if (input.sprinting()) {
            // Fists pumping like a runner's.
            float pump = stride(input, WALK_FREQUENCY, 0.6f);
            out.set(MAIN, Channel.PITCH, -0.6f + pump);
            out.set(SUPPORT, Channel.PITCH, -0.6f - pump);
            return;
        }
        float bounce = (float) Math.sin(input.time() * 0.15f) * 0.05f;
        out.set(MAIN, Channel.PITCH, GUARD_PITCH + sway * 0.3f + bounce);
        out.set(SUPPORT, Channel.PITCH, GUARD_PITCH - sway * 0.3f + bounce);
        out.set(MAIN, Channel.YAW, GUARD_MAIN_YAW);
        out.set(SUPPORT, Channel.YAW, GUARD_SUPPORT_YAW);
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bounce = (float) Math.sin(input.time() * 0.15f) * 0.4f;
        float step = stride(input, WALK_FREQUENCY, 1.2f);
        out.set(ITEM, Channel.Y, FIRST_PERSON_GUARD_Y + bounce + step * 0.5f);
        out.set(OFF_ITEM, Channel.Y, FIRST_PERSON_GUARD_Y + bounce - step * 0.5f);
        for (int part : new int[] {ITEM, OFF_ITEM}) {
            out.set(part, Channel.PITCH, 0.15f);
            if (input.sprinting()) {
                out.set(part, Channel.Y, -3.0f + (part == ITEM ? step : -step) * 2.0f);
            }
        }
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // The fists come in towards the middle, a boxer's guard in front of the face.
        out.add(ITEM, Channel.X, -2.5f);
        out.add(OFF_ITEM, Channel.X, -2.5f);
    }

    @Override
    public float gripPitch(Pose thirdPerson) {
        return WORN_TURN;
    }

    @Override
    public float offGripPitch(Pose thirdPerson) {
        return WORN_TURN;
    }

    @Override
    public float blendTicks(Input input) {
        return super.blendTicks(input) * 0.8f;
    }

    @Override
    protected float bladeOrientation() {
        // Fists strike with their faces whichever way they turn: nothing to turn into the cut.
        return 0.0f;
    }

    @Override
    public float firstPersonScale() {
        // The big fists are drawn smaller in first person so they sit in the corners of the view.
        return 0.65f;
    }
}
