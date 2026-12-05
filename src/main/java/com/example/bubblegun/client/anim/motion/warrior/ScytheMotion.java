package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of the Eclipse Scythe: held in both hands across the body, the blade high behind the head. Wide flowing
 * sweeps from right to left and back with the whole body turning, a whirl with the scythe held out, a thrust and a
 * reaping pull back, a reap down from overhead in the air, the charge wound back to the side and released as a
 * whirl, and Eclipse Harvest (the scythe raised, then a great whirl). The block holds the haft across in front.
 */
public final class ScytheMotion extends WeaponMotion {

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float PI = (float) Math.PI;
    private static final float REST_MAIN = -0.5f;
    private static final float REST_SUPPORT = -0.9f;
    private static final float REST_SUPPORT_YAW = 0.7f;
    private static final float REST_GRIP = 1.2f;
    private static final float REST_GRIP_YAW = 0.5f;
    private static final float REST_FIRST_PERSON_PITCH = 0.35f;
    /** The whirls (start, end, clip length in ticks) of the third combo step, the charged reap and the special. */
    private static final float[] WHIRL = {3, 12, 22};
    private static final float[] CHARGED_WHIRL = {2, 10, 22};
    private static final float[] HARVEST_WHIRL = {8, 20, 30};

    /** Declared after the constants above, which the constructor reads. */
    public static final ScytheMotion INSTANCE = new ScytheMotion();

    private ScytheMotion() {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.3f, 8, -2.4f, 18, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.1f, 10, -1.8f, 18, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0, 18, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, -1.0f, 8, 2.2f, 18, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 0, 18, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.Y, keys(0, -12, 9, 3, 18, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.4f, 9, 1.5f, 18, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_1, sweep(18, 8, 1.0f), firstPersonSweep(18, 8, 1.0f));
        clips(WarriorMove.COMBO_2, sweep(18, 8, -1.0f), firstPersonSweep(18, 8, -1.0f));
        clips(WarriorMove.COMBO_3, outstretched(22, WHIRL[0], WHIRL[1]), firstPersonSpin(22, WHIRL[0], WHIRL[1]));
        // The reaping pull: the snath driven straight out with the blade turned down like a hook, then dragged
        // back so the inner edge reaps whatever it caught.
        clips(WarriorMove.COMBO_4,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -0.95f, 6, -1.5f, 9, -1.2f,
                                12, -0.9f, 20, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 3, 2.0f, 6, -3.0f, 9, 1.5f, 12, 3.0f, 20, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 3, -1.0f, 6, -1.45f, 9, -1.15f,
                                12, -0.95f, 20, REST_SUPPORT))
                        .channel("support_arm", Channel.Z, keys(0, 0, 3, 2.0f, 6, -3.0f, 9, 1.5f, 12, 3.0f, 20, 0))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 6, 0.3f, 12, 0.3f,
                                20, REST_SUPPORT_YAW))
                        .channel("body", Channel.YAW, keys(0, 0, 3, 0.3f, 6, -0.2f, 9, 0.1f, 12, 0.25f, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, 0.35f, 6, -0.05f, 9, 0.0f, 12, 0.2f,
                                20, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 4, 0, 13, 0, 20, REST_GRIP_YAW))
                        .channel("item", Channel.ROLL, keys(0, 0, 3, 1.4f, 5, PI, 12, PI, 20, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.Z, keys(0, 0, 3, 3, 6, -9, 9, 2, 12, 5, 20, 0))
                        .channel("item", Channel.Y, keys(0, 0, 6, 1, 12, -1, 20, 0))
                        .channel("item", Channel.X, keys(0, 0, 5, -4, 12, -3, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 0.25f, 6, 0.05f,
                                9, 0.1f, 12, 0.3f, 20, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.ROLL, keys(0, 1.3f, 5, PI, 12, PI, 20, 1.3f))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -2.8f, 8, -0.6f, 12, -0.65f,
                                18, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 4, -2.6f, 8, -0.7f,
                                18, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 2.2f, 8, -0.9f, 12, -0.85f,
                                18, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 4, 0, 12, 0, 18, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 1.8f, 8, -1.0f,
                                12, -0.95f, 18, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 4, 7, 8, -6, 18, 0))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 18, -1.2f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 18, 0.9f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 18, -1.1f))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 18, 1.1f))
                        .channel("body", Channel.YAW, keys(0, 0, 18, -0.8f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 18, 0.3f))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 18, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.YAW, keys(0, 0, 18, -1.0f))
                        .channel("item", Channel.X, keys(0, 0, 18, 7))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 18, 0.3f))
                        .build());
        clips(WarriorMove.CHARGED, outstretched(22, CHARGED_WHIRL[0], CHARGED_WHIRL[1]),
                firstPersonSpin(22, CHARGED_WHIRL[0], CHARGED_WHIRL[1]));
        clips(WarriorMove.SPECIAL,
                Clip.builder(THIRD_PERSON, 30)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.9f, 8, -1.5f, 20, -1.5f,
                                30, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 8, 0.9f, 20, 0.9f, 30, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -2.8f, 8, -1.4f, 20, -1.4f,
                                30, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 8, 1.1f, 20, 1.1f,
                                30, REST_SUPPORT_YAW))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 2.4f, 8, 0.2f, 20, 0.2f,
                                30, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 8, 0, 20, 0, 30, REST_GRIP_YAW))
                        .build(),
                firstPersonSpin(30, 8, 20));
        clips(WarriorMove.BLOCK,
                Clip.builder(THIRD_PERSON, 5)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -1.3f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 5, -0.3f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -1.35f))
                        .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, 5, 0.45f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 0.25f))
                        .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, 5, 1.4f))
                        .build(),
                Clip.builder(FIRST_PERSON, 5)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 0.3f))
                        .channel("item", Channel.YAW, keys(0, 0, 5, 1.35f))
                        .channel("item", Channel.Y, keys(0, 0, 5, 3))
                        .build());
        clips(WarriorMove.PARRY,
                Clip.builder(THIRD_PERSON, 8)
                        .channel("main_arm", Channel.PITCH, keys(0, -1.3f, 2, -1.5f, 8, REST_MAIN))
                        .channel("main_arm", Channel.Z, keys(0, 0, 2, -2.5f, 8, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.35f, 2, -1.55f, 8, REST_SUPPORT))
                        .channel("support_arm", Channel.Z, keys(0, 0, 2, -2.5f, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.25f, 8, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 1.4f, 8, REST_GRIP_YAW))
                        .build(),
                Clip.builder(FIRST_PERSON, 8)
                        .channel("item", Channel.Z, keys(0, 0, 2, -5, 8, 0))
                        .channel("item", Channel.PITCH, keys(0, 0.3f, 8, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.YAW, keys(0, 1.35f, 8, 0))
                        .build());
        clips(WarriorMove.COUNTER, sweep(16, 6, 1.0f), firstPersonSweep(16, 6, 1.0f));
    }

    /**
     * A wide reaping sweep landing at {@code impact} ({@code side} 1 from right to left, -1 back): the scythe is
     * wound far round to one side with the body turned away and held there a moment, then the hips lead the turn,
     * the snath swings level through the front so the blade passes straight ahead as the blow lands, and the
     * sweep runs on past the other shoulder, slowing, before the scythe comes back up. The blade lies flat in the
     * sweep with its point ahead (see {@link #tipLeads}).
     */
    private static Clip sweep(float length, float impact, float side) {
        float wind = impact * 0.4f;
        float load = impact - 2.6f;
        float through = impact + 2.2f;
        float settle = Math.min(length - 3.0f, impact + 5.5f);
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, wind, -1.15f, load, -1.2f, impact, -1.35f,
                        through, -1.3f, settle, -1.05f, length, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, wind, 1.1f * side, load, 1.25f * side, impact, 0.0f,
                        through, -1.15f * side, settle, -1.3f * side, length, 0))
                .channel("main_arm", Channel.Z, keys(0, 0, load, 1.5f, impact, -2.0f, settle, 0.5f, length, 0))
                .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, wind, -1.1f, impact, -1.3f,
                        settle, -1.0f, length, REST_SUPPORT))
                .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, wind, 1.0f * side, impact, 0.2f * side,
                        settle, -0.8f * side, length, REST_SUPPORT_YAW))
                .channel("body", Channel.YAW, keys(0, 0, wind, -0.85f * side, load, -1.0f * side, impact, 0.15f * side,
                        through, 0.8f * side, settle, 0.95f * side, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, wind, 0.45f, load, 0.4f, impact, -0.05f,
                        through, 0.0f, settle, 0.25f, length, REST_GRIP))
                .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, wind, 0, settle, 0, length, REST_GRIP_YAW))
                .build();
    }

    /** First person sweep: the blade drawn across the whole view, straight ahead as the blow lands. */
    private static Clip firstPersonSweep(float length, float impact, float side) {
        float wind = impact * 0.4f;
        float load = impact - 2.6f;
        float through = impact + 2.2f;
        float settle = Math.min(length - 3.0f, impact + 5.5f);
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.YAW, keys(0, 0, wind, -1.15f * side, load, -1.3f * side, impact, 0.2f * side,
                        through, 1.25f * side, settle, 1.4f * side, length, 0))
                .channel("item", Channel.X, keys(0, 0, wind, 8 * side, load, 9 * side, impact, -1 * side,
                        through, -9 * side, settle, -10 * side, length, 0))
                .channel("item", Channel.Z, keys(0, 0, load, 2, impact, -4, settle, 0, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, wind, 0.3f, impact, 0.12f,
                        through, 0.15f, settle, 0.25f, length, REST_FIRST_PERSON_PITCH))
                .build();
    }

    /** Both arms out holding the scythe level, for a whirl between {@code from} and {@code to}. */
    private static Clip outstretched(float length, float from, float to) {
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, from, -1.5f, to, -1.5f, length, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, from, 0.9f, to, 0.9f, length, 0))
                .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, from, -1.4f, to, -1.4f,
                        length, REST_SUPPORT))
                .channel("support_arm", Channel.YAW, keys(0, REST_SUPPORT_YAW, from, 1.1f, to, 1.1f,
                        length, REST_SUPPORT_YAW))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, from, 0.2f, to, 0.2f, length, REST_GRIP))
                .channel("item", Channel.YAW, keys(0, REST_GRIP_YAW, from, 0, to, 0, length, REST_GRIP_YAW))
                .build();
    }

    /** First person whirl: the blade swept across the view again and again. */
    private static Clip firstPersonSpin(float length, float from, float to) {
        float middle = (from + to) * 0.5f;
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.YAW, keys(0, 0, from, -1.2f, middle, 1.3f, middle + 0.5f, -1.2f, to, 1.3f,
                        length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, from, 0.2f, to, 0.2f,
                        length, REST_FIRST_PERSON_PITCH))
                .build();
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.15f);
        if (input.sprinting()) {
            out.set(MAIN, Channel.PITCH, 0.4f + sway);
            out.set(SUPPORT, Channel.PITCH, -sway);
            out.set(GRIP, Channel.PITCH, -0.6f);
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
        // Rolled so the blade reaches in over the crosshair instead of up out of view.
        out.set(ITEM, Channel.ROLL, 1.3f);
        out.set(ITEM, Channel.Y, (input.sprinting() ? -3.5f : 0.0f) + bob + Math.abs(step) * 0.8f);
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // The haft runs up and away to the right, so the blade hangs in view above the crosshair.
        out.add(ITEM, Channel.Z, -3.0f);
        out.add(ITEM, Channel.X, 3.0f);
        out.add(ITEM, Channel.Y, -2.0f);
    }

    @Override
    public float blendTicks(Input input) {
        return super.blendTicks(input) * 1.15f;
    }

    @Override
    public float bodySpin(Input input) {
        WarriorMove move = input.move();
        float[] spin = move == WarriorMove.COMBO_3 ? WHIRL : move == WarriorMove.CHARGED ? CHARGED_WHIRL
                : move == WarriorMove.SPECIAL ? HARVEST_WHIRL : null;
        return spin == null ? 0.0f : fullTurn(input, spin[0], spin[1], spin[2]);
    }

    @Override
    protected boolean tipLeads() {
        return true;
    }

    @Override
    public float firstPersonScale() {
        // Smaller in first person so the long snath fits the view.
        return 0.75f;
    }
}
