package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Quadruple Reaper: a long haft held in the middle in both hands, two hooked blades at each end.
 * At rest it is held in a guard across the front of the body, the upper end forward to the left, the lower end
 * back to the right, both clear of the ground. A reap sweeping the upper blades
 * through the front, a reap back with the staff turned so the lower blades lead, a twirl (the body turning with
 * the staff held out across it, both ends sweeping a circle), a crossing double reap (down with the upper end,
 * up with the lower), a double chop from the air, a charged spin and Reaper's Maelstrom (three turns in place,
 * then a cross). The block holds the haft across the front. Every cut is turned edge first by the base class.
 */
public final class QuadrupleReaperMotion extends WeaponMotion {

    private static final float PI = (float) Math.PI;
    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float REST_MAIN = -0.9f;
    private static final float REST_SUPPORT = -1.0f;
    private static final float REST_SUPPORT_YAW = 0.5f;
    private static final float REST_GRIP = 0.5f;
    private static final float REST_GRIP_YAW = 0.9f;
    private static final float REST_FIRST_PERSON_PITCH = 0.5f;
    private static final float REST_FIRST_PERSON_YAW = 0.35f;
    private static final float REST_FIRST_PERSON_ROLL = 0.3f;
    /** First person yaw that lays the staff across the view, for spinning it like a windmill. */
    private static final float TWIRL_YAW = (float) Math.PI * 0.5f;
    /** Body turns (start, end, clip length in ticks, turns) of the twirl, the charged spin and the special. */
    private static final float[] TWIRL = {4, 18, 24, 1};
    private static final float[] CHARGED_SPIN = {4, 21, 26, 1};
    private static final float[] MAELSTROM = {5, 30, 44, 3};

    /** Declared after the constants above, which the constructor reads. */
    public static final QuadrupleReaperMotion INSTANCE = new QuadrupleReaperMotion();

    private QuadrupleReaperMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.3f, 8, -2.2f, 14, -1.0f, 20, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.1f, 10, -1.6f, 20, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 20, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, -1.2f, 8, 0.4f, 14, 1.0f, 20, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 0, 8, 1.4f, 14, -0.6f, 20, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.Y, keys(0, -14, 9, 2, 20, 0))
                        .channel("item", Channel.YAW, keys(0, 0, 9, 1.2f, 14, -0.6f, 20, REST_FIRST_PERSON_YAW))
                        .channel("item", Channel.PITCH, keys(0, -0.4f, 9, 1.2f, 20, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_1, reap(18, 8, 1.0f, 0.0f), firstPersonReap(18, 8, 1.0f));
        // The reap back: the staff turned end over end on the way, so the lower blades lead.
        clips(WarriorMove.COMBO_2, reap(18, 8, -1.0f, PI), firstPersonReap(18, 8, -1.0f));
        clips(WarriorMove.COMBO_3, outstretched(24, TWIRL[0], TWIRL[1]), firstPersonTwirl(24, TWIRL[0], TWIRL[1], 2));
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -2.3f, 9, -0.9f, 10.5f, -1.0f,
                                12, -2.1f, 15, -2.0f, 22, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 5, 0.6f, 9, -0.6f, 10.5f, -0.6f, 12, 0.5f,
                                15, 0.6f, 22, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -2.1f, 9, -1.0f, 12, -1.9f,
                                22, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 9, 0.2f, 12, 0.4f,
                                22, REST_SUPPORT_YAW))
                        .channel("body", Channel.YAW, keys(0, 0, 5, -0.4f, 9, 0.45f, 12, -0.3f, 15, -0.4f, 22, 0))
                        // Down to the left with the upper blades, then the lower end swung up to the right.
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 1.1f, 9, -0.45f, 10.5f, -0.6f,
                                12, -2.2f, 15, -2.1f, 22, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 5, 0.3f, 9, -0.2f, 12, 0.2f,
                                22, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 1.6f, 9, -0.12f,
                                10.5f, -0.2f, 12, 1.4f, 15, 1.3f, 22, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, REST_FIRST_PERSON_YAW, 5, -0.6f, 9, 0.7f, 12, -0.5f,
                                22, REST_FIRST_PERSON_YAW))
                        .channel("item", Channel.X, keys(0, 0, 5, 4, 9, -5, 12, 4, 22, 0))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -2.7f, 7, -0.8f, 9, -2.5f,
                                11, -0.9f, 14, -0.95f, 20, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 3, -2.5f, 7, -0.9f, 9, -2.3f,
                                11, -1.0f, 20, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, 2.0f, 7, -0.6f, 9, 1.9f, 11, -0.6f,
                                14, -0.55f, 20, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 3, 0, 14, 0, 20, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 1.7f, 7, -0.15f, 9, 1.6f,
                                11, -0.15f, 14, -0.1f, 20, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 3, 6, 7, 1, 9, 6, 11, 1, 20, 0))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 18, -1.1f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 18, 1.0f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 18, -1.1f))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 18, 1.2f))
                        .channel("body", Channel.YAW, keys(0, 0, 18, -0.85f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 18, 0.15f))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 18, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.YAW, keys(0, REST_FIRST_PERSON_YAW, 18, -1.1f))
                        .channel("item", Channel.X, keys(0, 0, 18, 8))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 18, 0.2f))
                        .build());
        clips(WarriorMove.CHARGED, outstretched(26, CHARGED_SPIN[0], CHARGED_SPIN[1]),
                firstPersonTwirl(26, CHARGED_SPIN[0], CHARGED_SPIN[1], 2));
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 44)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, MAELSTROM[0], -1.55f, 29, -1.55f,
                                32, -2.4f, 34, -0.8f, 38, -0.85f, 44, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, MAELSTROM[0], 0.8f, 29, 0.8f, 32, 0.3f,
                                34, -0.5f, 44, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, MAELSTROM[0], -1.45f,
                                29, -1.45f, 32, -2.2f, 34, -0.9f, 44, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, MAELSTROM[0], 1.1f, 29, 1.1f,
                                34, 0.3f, 44, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, MAELSTROM[0], 0.05f, 29, 0.05f,
                                32, 1.6f, 34, -0.5f, 38, -0.45f, 44, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, MAELSTROM[0], 0, 38, 0,
                                44, REST_GRIP_YAW))
                        .build(),
                maelstromFirstPerson());
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 5)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -1.35f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 5, -0.25f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -1.4f))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 5, 0.45f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 0.25f))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 5, 1.5f))
                        .build(),
                Clip.builder(FIRST_PERSON, 5)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 0.2f))
                        .channel("item", Channel.YAW, keys(0, REST_FIRST_PERSON_YAW, 5, 1.45f))
                        .channel("item", Channel.Y, keys(0, 0, 5, 2))
                        .channel("item", Channel.Z, keys(0, 0, 5, -6))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.35f, 2, -1.55f, 8, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 2, -2.5f, 8, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.4f, 2, -1.6f, 8, REST_SUPPORT))
                        .channel("support_arm", Channel.Z, keys(0, 0, 2, -2.5f, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.25f, 8, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 1.5f, 8, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("item", Channel.Z, keys(0, -6, 2, -10, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.2f, 8, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 1.45f, 8, REST_FIRST_PERSON_YAW))
                        .build());
        // The riposte: two quick reaps, one end then the other.
        clips(WarriorMove.COUNTER,
                Clip.builder(THIRD_PERSON, 14)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.35f, 2, -1.3f, 4, -1.4f, 5.5f, -1.35f,
                                7, -1.4f, 9, -1.2f, 14, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, -0.25f, 2, 1.0f, 4, -0.3f, 5.5f, -0.9f, 7, 0.3f,
                                9, 0.9f, 14, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.4f, 4, -1.3f, 9, -1.2f, 14, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, 0, 2, -0.6f, 4, 0.3f, 5.5f, 0.6f, 7, -0.2f, 9, -0.6f,
                                14, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.25f, 2, 0.2f, 4, 0.0f, 7, 0.0f, 9, 0.2f,
                                14, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 1.5f, 2, 0.2f, 4, 0.0f, 5.5f, PI * 0.5f, 7, PI,
                                9, PI, 14, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 14)
                        .channel("item", Channel.YAW, keys(0, 1.45f, 2, -1.1f, 4, 0.3f, 5.5f, 1.2f, 7, -0.3f,
                                9, -1.2f, 14, REST_FIRST_PERSON_YAW))
                        .channel("item", Channel.PITCH, keys(0, 0.2f, 4, 0.25f, 9, 0.3f, 14, REST_FIRST_PERSON_PITCH))
                        .build());
    }

    /**
     * A reap landing at {@code impact} ({@code side} 1 from right to left, -1 back), the staff turned by
     * {@code flip} about the hand (0, or a half turn so the lower blades lead): wound round to one side, held a
     * moment, then swept level through the front, the leading blades straight ahead as the blow lands, running
     * on past the other shoulder and slowing.
     */
    private static Clip reap(float length, float impact, float side, float flip) {
        float wind = impact * 0.4f;
        float load = impact - 2.6f;
        float through = impact + 2.2f;
        float settle = Math.min(length - 3.0f, impact + 5.5f);
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, wind, -1.15f, load, -1.2f, impact, -1.35f,
                        through, -1.3f, settle, -1.05f, length, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, wind, 1.05f * side, load, 1.2f * side, impact, 0.0f,
                        through, -1.1f * side, settle, -1.25f * side, length, 0))
                .channel("main_arm", Channel.Z, keys(0, 0, load, 1.5f, impact, -2.0f, settle, 0.5f, length, 0))
                .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, wind, -1.1f, impact, -1.3f,
                        settle, -1.0f, length, REST_SUPPORT))
                .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, wind, 1.0f * side, impact, 0.2f * side,
                        settle, -0.8f * side, length, REST_SUPPORT_YAW))
                .channel("body", Channel.YAW, keys(0, 0, wind, -0.8f * side, load, -0.95f * side, impact, 0.15f * side,
                        through, 0.75f * side, settle, 0.9f * side, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, wind, 0.4f, load, 0.35f, impact, -0.05f,
                        through, 0.0f, settle, 0.25f, length, REST_GRIP))
                // A flipped staff turns back over on the way to rest.
                .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, wind, flip, settle, flip, length,
                        REST_GRIP_YAW))
                .build();
    }

    /** First person reap: the blades drawn across the whole view, straight ahead as the blow lands. */
    private static Clip firstPersonReap(float length, float impact, float side) {
        float wind = impact * 0.4f;
        float load = impact - 2.6f;
        float through = impact + 2.2f;
        float settle = Math.min(length - 3.0f, impact + 5.5f);
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.YAW, keys(0, REST_FIRST_PERSON_YAW, wind, -1.1f * side, load, -1.25f * side,
                        impact, 0.2f * side, through, 1.2f * side, settle, 1.35f * side, length,
                        REST_FIRST_PERSON_YAW))
                .channel("item", Channel.X, keys(0, 0, wind, 8 * side, load, 9 * side, impact, -1 * side,
                        through, -9 * side, settle, -10 * side, length, 0))
                .channel("item", Channel.Z, keys(0, 0, load, 2, impact, -4, settle, 0, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, wind, 0.25f, impact, 0.1f,
                        through, 0.15f, settle, 0.25f, length, REST_FIRST_PERSON_PITCH))
                .build();
    }

    /** Both arms out holding the staff level across, for a turn of the body between {@code from} and {@code to}. */
    private static Clip outstretched(float length, float from, float to) {
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, from, -1.45f, to, -1.45f, length, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, from, 0.85f, to, 0.85f, length, 0))
                .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, from, -1.35f, to, -1.35f,
                        length, REST_SUPPORT))
                .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, from, 1.1f, to, 1.1f,
                        length, REST_SUPPORT_YAW))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, from, 0.05f, to, 0.05f, length, REST_GRIP))
                .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, from, 0, to, 0, length, REST_GRIP_YAW))
                .build();
    }

    /**
     * First person twirl: the staff turned crosswise and spun like a windmill in front of the view, {@code turns}
     * whole turns between {@code from} and {@code to}, both ends sweeping through the middle every turn. It ends
     * whole turns on from its rest pose, which looks the same (the blend back takes the short way).
     */
    private static Clip firstPersonTwirl(float length, float from, float to, int turns) {
        float spun = REST_FIRST_PERSON_PITCH + PI * 2.0f * turns;
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.YAW, keys(0, REST_FIRST_PERSON_YAW, from, TWIRL_YAW, to, TWIRL_YAW,
                        length, REST_FIRST_PERSON_YAW))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, from, REST_FIRST_PERSON_PITCH + 0.3f,
                        to, spun - 0.3f, length, spun))
                .channel("item", Channel.Z, keys(0, 0, from, -10, to, -10, length, 0))
                .channel("item", Channel.Y, keys(0, 0, from, -2, to, -2, length, 0))
                .build();
    }

    /** First person Maelstrom: three turns of the windmill, then the staff raised and brought down in a cross. */
    private static Clip maelstromFirstPerson() {
        float spun = REST_FIRST_PERSON_PITCH + PI * 2.0f * MAELSTROM[3];
        return Clip.builder(FIRST_PERSON, 44)
                .channel("item", Channel.YAW, keys(0, REST_FIRST_PERSON_YAW, MAELSTROM[0], TWIRL_YAW, MAELSTROM[1],
                        TWIRL_YAW, 32, 0.2f, 44, REST_FIRST_PERSON_YAW))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, MAELSTROM[0],
                        REST_FIRST_PERSON_PITCH + 0.3f, MAELSTROM[1], spun - 0.3f, 32, spun + 1.1f, 34, spun - 1.1f,
                        38, spun - 1.05f, 44, spun))
                .channel("item", Channel.Z, keys(0, 0, MAELSTROM[0], -10, MAELSTROM[1], -10, 34, -4, 44, 0))
                .build();
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.15f);
        if (input.sprinting()) {
            out.set(MAIN, Channel.PITCH, 0.4f + sway);
            out.set(SUPPORT, Channel.PITCH, -sway);
            out.set(GRIP, Channel.PITCH, -0.5f);
            return;
        }
        float breathe = (float) Math.sin(input.time() * 0.07f) * 0.03f;
        out.set(MAIN, Channel.PITCH, REST_MAIN + sway + breathe);
        out.set(SUPPORT, Channel.PITCH, REST_SUPPORT + sway * 0.5f + breathe);
        out.set(SUPPORT, Channel.YAW, REST_SUPPORT_YAW);
        out.set(GRIP, Channel.PITCH, REST_GRIP);
        out.set(GRIP, Channel.YAW, REST_GRIP_YAW);
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.07f) * 0.3f;
        float step = stride(input, WALK_FREQUENCY, 1.4f);
        out.set(ITEM, Channel.PITCH, input.sprinting() ? -0.3f : REST_FIRST_PERSON_PITCH);
        out.set(ITEM, Channel.ROLL, REST_FIRST_PERSON_ROLL);
        out.set(ITEM, Channel.YAW, input.sprinting() ? 0.0f : REST_FIRST_PERSON_YAW);
        out.set(ITEM, Channel.Y, (input.sprinting() ? -3.5f : 0.0f) + bob + Math.abs(step) * 0.8f);
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // Held by the middle, a little lower and further in, so both ends show.
        out.add(ITEM, Channel.Z, 2.0f);
        out.add(ITEM, Channel.X, 1.0f);
        out.add(ITEM, Channel.Y, -3.0f);
    }

    @Override
    public float blendTicks(Input input) {
        return super.blendTicks(input) * 1.1f;
    }

    @Override
    public float bodySpin(Input input) {
        WarriorMove move = input.move();
        float[] spin = move == WarriorMove.COMBO_3 ? TWIRL : move == WarriorMove.CHARGED ? CHARGED_SPIN
                : move == WarriorMove.SPECIAL ? MAELSTROM : null;
        return spin == null ? 0.0f : turns(input, spin[0], spin[1], spin[2], (int) spin[3]);
    }

    @Override
    public float firstPersonScale() {
        // The staff is long both ways: drawn smaller in first person so both ends fit the view.
        return 0.6f;
    }
}
