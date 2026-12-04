package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.Track;
import com.example.bubblegun.mop.MopAnimation;

/**
 * Motion of the Bubble Mop Spear, for a right-handed holder (the game mirrors yaw, roll and sideways offsets for
 * the left hand). Every move is a keyframed clip; switching between moves is smoothed by an
 * {@link com.example.bubblegun.client.anim.Inertializer} keyed by {@link #stateKey}.
 *
 * <ul>
 *   <li>Third person ({@link #THIRD_PERSON}): the main arm grips the pole, the support arm reaches across, the
 *       body twists, and the {@code pole} part sets how steep the mop points (so a thrust goes straight
 *       forward along the arm instead of the mop standing up in the fist). Idle and walking: pole forward and
 *       a little up, swaying with the steps; sprinting: carried along, pointing down.</li>
 *   <li>First person ({@link #FIRST_PERSON}): the held mop as one part, offsets in model pixels.</li>
 * </ul>
 * Moves: swing (wind up, sweep across, follow through), thrust and Soap Strike (pull back while charging,
 * a small anticipation, a lunge that overshoots, recovery), slam (raised in the jump, struck down hard, a small
 * rebound) and Bubble Sweep (arms out while the whole body spins, {@link #sweepSpin}).
 */
public final class MopMotion {

    /**
     * What the motion depends on.
     *
     * @param move         the move being played, or {@code null}
     * @param moveStart    when it started (tells a new play of the same move from the old one)
     * @param elapsed      ticks since it started
     * @param power        its power (charge of a thrust, length of a sweep)
     * @param thrustCharge charge 0..1 of a thrust being held
     * @param strikeCharge charge 0..1 of a Soap Strike being held
     * @param walkPhase    distance walked (limb angle)
     * @param walkAmount   walking speed 0..1 (limb distance)
     * @param swing        progress 0..1 of a plain swing, 0 if none
     * @param swingCount   number of swings started so far (tells a new swing from the old one)
     * @param kick         hit kick 1..0 (1 right at the hit)
     * @param time         the holder's age in ticks, with the frame's fraction
     */
    public record Input(MopAnimation move, float moveStart, float elapsed, float power, float thrustCharge,
                        float strikeCharge, boolean sprinting, float walkPhase, float walkAmount, float swing,
                        int swingCount, float kick, float time) {

        /** Whether a plain swing is playing (it only shows when no move overrides it). */
        public boolean swinging() {
            return swing > 0.0f && (move == null || move == MopAnimation.CANCEL);
        }
    }

    /** What the transition smoothing compares: a change of any part starts a blend. */
    private record StateKey(MopAnimation move, float moveStart, boolean sprinting, int swing) {
    }

    public static final Rig THIRD_PERSON = Rig.of("main_arm", "support_arm", "body", "pole");
    public static final Rig FIRST_PERSON = Rig.of("item");

    private static final int MAIN = THIRD_PERSON.part("main_arm");
    private static final int SUPPORT = THIRD_PERSON.part("support_arm");
    private static final int BODY = THIRD_PERSON.part("body");
    private static final int POLE = THIRD_PERSON.part("pole");
    private static final int ITEM = FIRST_PERSON.part("item");

    private static final float SWING_TICKS = 10.0f;
    /** Where in a swing (of {@link #SWING_TICKS}) the wind-up ends and the sweep across ends. */
    private static final float SWING_WIND_UP = 2.5f;
    private static final float SWING_STRIKE_END = 5.5f;

    // ---- Third person clips (radians; Z is the arm pivot moving forward/back in pixels; the pole's PITCH is its
    // elevation above the horizon, up positive, which the game turns into a turn of the mop in the hand) ----

    private static final Clip THRUST_CHARGE_3P = Clip.builder(THIRD_PERSON, 6)
            .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.7f).key(6, -1.35f, Ease.CUBIC_OUT))
            .channel("main_arm", Channel.Z, k -> k.key(0, 0.0f).key(6, 2.0f, Ease.CUBIC_OUT))
            .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.95f).key(6, -1.45f, Ease.CUBIC_OUT))
            .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(6, -0.2f, Ease.CUBIC_OUT))
            .channel("pole", Channel.PITCH, k -> k.key(0, 0.3f).key(6, 0.05f, Ease.CUBIC_OUT))
            .build();
    private static final Clip STRIKE_CHARGE_3P = Clip.builder(THIRD_PERSON, 8)
            .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.7f).key(8, -1.9f, Ease.CUBIC_OUT))
            .channel("main_arm", Channel.Z, k -> k.key(0, 0.0f).key(8, 2.0f, Ease.CUBIC_OUT))
            .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.95f).key(8, -2.0f, Ease.CUBIC_OUT))
            .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(8, -0.25f, Ease.CUBIC_OUT))
            .channel("pole", Channel.PITCH, k -> k.key(0, 0.3f).key(8, 0.55f, Ease.CUBIC_OUT))
            .build();
    private static final Clip LUNGE_3P = Clip.builder(THIRD_PERSON, 10)
            .channel("main_arm", Channel.PITCH, k -> k.key(0, -1.35f).key(1, -1.42f).key(3, -1.6f, Ease.BACK_OUT)
                    .key(5.5f, -1.55f).key(10, -0.75f))
            .channel("main_arm", Channel.Z, k -> k.key(0, 2.0f).key(1, 2.6f).key(3, -3.2f, Ease.BACK_OUT)
                    .key(5.5f, -2.6f).key(10, 0.0f))
            .channel("support_arm", Channel.PITCH, k -> k.key(0, -1.45f).key(3, -1.55f, Ease.BACK_OUT)
                    .key(5.5f, -1.5f).key(10, -0.95f))
            .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(3, 0.3f).key(10, 0.5f))
            .channel("body", Channel.YAW, k -> k.key(0, -0.2f).key(1, -0.25f).key(3, 0.22f, Ease.BACK_OUT)
                    .key(6, 0.15f).key(10, 0.0f))
            .channel("pole", Channel.PITCH, k -> k.key(0, 0.05f).key(1, 0.1f).key(3, -0.04f, Ease.BACK_OUT)
                    .key(6, 0.0f).key(10, 0.3f))
            .build();
    private static final Clip SLAM_RAISE_3P = Clip.builder(THIRD_PERSON, 6)
            .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.7f).key(6, -2.9f, Ease.BACK_OUT))
            .channel("main_arm", Channel.YAW, k -> k.key(0, -0.15f).key(6, -0.05f))
            .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.95f).key(6, -2.85f, Ease.BACK_OUT))
            .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(6, 0.2f))
            .channel("pole", Channel.PITCH, k -> k.key(0, 0.3f).key(6, 2.0f, Ease.BACK_OUT))
            .build();
    private static final Clip SLAM_IMPACT_3P = Clip.builder(THIRD_PERSON, 12)
            .channel("main_arm", Channel.PITCH, k -> k.key(0, -2.9f).key(2, -0.3f, Ease.CUBIC_IN)
                    .key(3.5f, -0.55f).key(5, -0.4f).key(12, -0.7f))
            .channel("main_arm", Channel.Z, k -> k.key(0, 0.0f).key(2, -1.5f, Ease.CUBIC_IN).key(6, -0.5f)
                    .key(12, 0.0f))
            .channel("support_arm", Channel.PITCH, k -> k.key(0, -2.85f).key(2, -0.35f, Ease.CUBIC_IN)
                    .key(3.5f, -0.6f).key(5, -0.5f).key(12, -0.95f))
            .channel("support_arm", Channel.YAW, k -> k.key(0, 0.2f).key(4, 0.35f).key(12, 0.5f))
            .channel("pole", Channel.PITCH, k -> k.key(0, 2.0f).key(2, -0.7f, Ease.CUBIC_IN).key(3.5f, -0.5f)
                    .key(5, -0.58f).key(12, 0.3f))
            .build();
    private static final Clip SWEEP_3P = Clip.builder(THIRD_PERSON, 1)
            .channel("main_arm", Channel.PITCH, k -> k.key(0, -1.45f))
            .channel("main_arm", Channel.YAW, k -> k.key(0, -0.35f))
            .channel("support_arm", Channel.PITCH, k -> k.key(0, -1.45f))
            .channel("support_arm", Channel.YAW, k -> k.key(0, 0.35f))
            .channel("pole", Channel.PITCH, k -> k.key(0, 0.0f))
            .build();
    /** The sweep of a swing (main arm yaw): wound out, swept across, back; also aims the swing's soap spray. */
    private static final Track SWING_YAW = Track.builder().key(0, 0.0f).key(SWING_WIND_UP, -0.7f)
            .key(SWING_STRIKE_END, 1.0f).key(SWING_TICKS, 0.0f).build();
    private static final Clip SWING_3P = Clip.builder(THIRD_PERSON, SWING_TICKS)
            .channel("main_arm", Channel.YAW, SWING_YAW)
            .channel("main_arm", Channel.PITCH, k -> k.key(0, -0.7f).key(2, -1.25f).key(7, -1.25f)
                    .key(10, -0.85f))
            .channel("support_arm", Channel.YAW, k -> k.key(0, 0.5f).key(2.5f, -0.2f).key(5.5f, 1.5f)
                    .key(10, 0.5f))
            .channel("support_arm", Channel.PITCH, k -> k.key(0, -0.95f).key(2, -1.2f).key(7, -1.2f)
                    .key(10, -1.0f))
            .channel("body", Channel.YAW, k -> k.key(0, 0.0f).key(2.5f, -0.28f).key(5.5f, 0.4f).key(10, 0.0f))
            .channel("pole", Channel.PITCH, k -> k.key(0, 0.3f).key(2, 0.12f).key(7, 0.05f).key(10, 0.25f))
            .build();

    // ---- First person clips (offsets in model pixels: +x right, +y up, +z towards the camera) ----

    private static final Clip THRUST_CHARGE_1P = Clip.builder(FIRST_PERSON, 6)
            .channel("item", Channel.Z, k -> k.key(0, 0.0f).key(6, 4.5f, Ease.CUBIC_OUT))
            .build();
    private static final Clip STRIKE_CHARGE_1P = Clip.builder(FIRST_PERSON, 8)
            .channel("item", Channel.X, k -> k.key(0, 0.0f).key(8, -2.4f, Ease.CUBIC_OUT))
            .channel("item", Channel.Y, k -> k.key(0, 0.0f).key(8, 0.8f, Ease.CUBIC_OUT))
            .channel("item", Channel.Z, k -> k.key(0, 0.0f).key(8, 1.6f, Ease.CUBIC_OUT))
            .channel("item", Channel.PITCH, k -> k.key(0, 0.0f).key(8, 0.31f, Ease.CUBIC_OUT))
            .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(8, 0.14f, Ease.CUBIC_OUT))
            .build();
    /** Reach of a jab over its ten ticks, as a fraction of the full reach (positive is a pull back). */
    private static final Track JAB = Track.builder().key(0, 0.0f).key(1, 0.1f).key(3, -1.0f, Ease.BACK_OUT)
            .key(5, -0.92f).key(10, 0.0f).build();
    private static final Clip SLAM_RAISE_1P = Clip.builder(FIRST_PERSON, 6)
            .channel("item", Channel.Y, k -> k.key(0, 0.0f).key(6, 1.3f, Ease.BACK_OUT))
            .channel("item", Channel.Z, k -> k.key(0, 0.0f).key(6, -1.6f))
            .channel("item", Channel.PITCH, k -> k.key(0, 0.0f).key(6, 0.52f, Ease.BACK_OUT))
            .build();
    private static final Clip SLAM_IMPACT_1P = Clip.builder(FIRST_PERSON, 12)
            .channel("item", Channel.PITCH, k -> k.key(0, 0.52f).key(2, -0.44f, Ease.CUBIC_IN).key(3.5f, -0.3f)
                    .key(5, -0.36f).key(12, 0.0f))
            .channel("item", Channel.Y, k -> k.key(0, 1.3f).key(2, -0.8f, Ease.CUBIC_IN).key(5, -0.4f)
                    .key(12, 0.0f))
            .channel("item", Channel.Z, k -> k.key(0, -1.6f).key(2, -2.0f).key(12, 0.0f))
            .build();
    private static final Clip SWING_1P = Clip.builder(FIRST_PERSON, SWING_TICKS)
            .channel("item", Channel.YAW, k -> k.key(0, 0.0f).key(2.5f, -0.44f).key(6, 0.79f).key(10, 0.0f))
            .channel("item", Channel.ROLL, k -> k.key(0, 0.0f).key(2.5f, -0.17f).key(6, 0.26f).key(10, 0.0f))
            .channel("item", Channel.X, k -> k.key(0, 0.0f).key(2.5f, -1.3f).key(4, 0.0f).key(6, -2.4f)
                    .key(10, 0.0f))
            .channel("item", Channel.Y, k -> k.key(0, 0.0f).key(2.5f, 0.45f).key(4, 0.0f).key(6, 0.8f)
                    .key(10, 0.0f))
            .build();

    /** Squash of the mop head over a hit, 0..1 of its length. */
    private static final Track HIT_SQUASH = Track.builder().key(0, 0.0f).key(0.12f, 1.0f, Ease.QUAD_OUT)
            .key(0.45f, 0.15f).key(0.65f, 0.3f).key(1.0f, 0.0f).build();

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float WALK_SWAY = 0.25f;
    private static final float STRIKE_TREMBLE = 0.05f;
    /** Pole elevation at rest (pointing forward, a little up) and while sprinting (forward and down). */
    private static final float REST_POLE = 0.3f;
    private static final float SPRINT_POLE = -0.35f;
    private static final float FIRST_PERSON_BOB = 0.16f;
    private static final float SPRINT_YAW = 0.61f;
    private static final float SPRINT_PITCH = -0.44f;
    private static final float SWEEP_YAW = 0.87f;
    private static final float KICK_PITCH = -0.07f;
    private static final float THRUST_REACH = 8.8f;
    private static final float THRUST_REACH_PER_POWER = 4.0f;
    private static final float STRIKE_REACH = 12.8f;

    private MopMotion() {
    }

    /** The state the transition smoothing tracks for this input. */
    public static Object stateKey(Input input) {
        boolean idle = input.move() == null && !input.swinging();
        return new StateKey(input.move(), input.move() == null ? 0.0f : input.moveStart(),
                idle && input.sprinting(), input.swinging() ? input.swingCount() : -1);
    }

    /** How long the transition into this input's state takes, in ticks: quick into strikes, slow back to rest. */
    public static float blendTicks(Input input) {
        if (input.swinging()) {
            return 2.5f;
        }
        if (input.move() == null) {
            return 6.0f;
        }
        return switch (input.move()) {
            case THRUST, STRIKE -> 2.5f;
            case SLAM_IMPACT -> 1.5f;
            case SLAM_RAISE, SWEEP -> 3.0f;
            case THRUST_CHARGE, STRIKE_CHARGE -> 4.0f;
            case CANCEL, HIT, CRIT -> 6.0f;
        };
    }

    /** Sets the third person target pose (right-handed). */
    public static void thirdPerson(Input input, Pose out) {
        out.reset();
        float sway = (float) Math.cos(input.walkPhase() * WALK_FREQUENCY) * WALK_SWAY * input.walkAmount();
        if (input.sprinting()) {
            out.set(MAIN, Channel.PITCH, 0.35f + sway);
            out.set(SUPPORT, Channel.PITCH, 0.1f);
            out.set(SUPPORT, Channel.YAW, 0.35f);
            out.set(POLE, Channel.PITCH, SPRINT_POLE);
        } else {
            out.set(MAIN, Channel.PITCH, -0.7f + sway);
            out.set(SUPPORT, Channel.PITCH, -0.95f + sway * 0.5f);
            out.set(SUPPORT, Channel.YAW, 0.5f);
            out.set(POLE, Channel.PITCH, REST_POLE - sway * 0.5f);
        }
        out.set(MAIN, Channel.YAW, -0.15f);

        MopAnimation move = input.move();
        float elapsed = input.elapsed();
        if (move != null) {
            switch (move) {
                case THRUST_CHARGE -> THRUST_CHARGE_3P.apply(out, elapsed);
                case STRIKE_CHARGE -> {
                    STRIKE_CHARGE_3P.apply(out, elapsed);
                    float tremble = (float) Math.sin(elapsed * 2.5f) * STRIKE_TREMBLE * input.strikeCharge();
                    out.add(MAIN, Channel.PITCH, tremble);
                    out.add(SUPPORT, Channel.PITCH, tremble);
                }
                case THRUST, STRIKE -> LUNGE_3P.applyStretched(out, elapsed, move.ticks());
                case SLAM_RAISE -> SLAM_RAISE_3P.apply(out, elapsed);
                case SLAM_IMPACT -> SLAM_IMPACT_3P.applyStretched(out, elapsed, move.ticks());
                case SWEEP -> SWEEP_3P.apply(out, 0.0f);
                case CANCEL, HIT, CRIT -> {
                    // The base pose: the transition eases back into it.
                }
            }
        }
        if (input.swinging()) {
            SWING_3P.apply(out, input.swing() * SWING_TICKS);
        }
    }

    /** Sets the first person target pose (right-handed). */
    public static void firstPerson(Input input, Pose out) {
        out.reset();
        out.set(ITEM, Channel.Y, (float) Math.sin(input.time() * 0.07f) * FIRST_PERSON_BOB);
        MopAnimation move = input.move();
        float elapsed = input.elapsed();
        if (move == null && input.sprinting() && !input.swinging()) {
            out.set(ITEM, Channel.X, -1.6f);
            out.set(ITEM, Channel.Y, -1.3f);
            out.set(ITEM, Channel.Z, 1.6f);
            out.set(ITEM, Channel.YAW, SPRINT_YAW);
            out.set(ITEM, Channel.PITCH, SPRINT_PITCH);
        }
        if (move != null) {
            switch (move) {
                case THRUST_CHARGE -> {
                    THRUST_CHARGE_1P.apply(out, elapsed);
                    float charge = input.thrustCharge();
                    out.add(ITEM, Channel.Z, 0.8f * charge);
                    if (charge >= 1.0f) {
                        float shake = (float) Math.sin(elapsed * 2.3f) * 0.13f;
                        out.add(ITEM, Channel.X, shake);
                        out.add(ITEM, Channel.Y, shake);
                    }
                }
                case STRIKE_CHARGE -> {
                    STRIKE_CHARGE_1P.apply(out, elapsed);
                    float shake = (float) Math.sin(elapsed * 2.7f) * 0.19f * input.strikeCharge();
                    out.add(ITEM, Channel.X, shake);
                    out.add(ITEM, Channel.Y, shake);
                }
                case THRUST, STRIKE -> {
                    float reach = move == MopAnimation.STRIKE ? STRIKE_REACH
                            : THRUST_REACH + THRUST_REACH_PER_POWER * input.power();
                    out.set(ITEM, Channel.Z, reach * JAB.sample(elapsed * JAB.length() / move.ticks()));
                }
                case SLAM_RAISE -> SLAM_RAISE_1P.apply(out, elapsed);
                case SLAM_IMPACT -> SLAM_IMPACT_1P.applyStretched(out, elapsed, move.ticks());
                case SWEEP -> {
                    // The spin is seen from inside: the mop sweeps across the view and back, twice.
                    float turn = elapsed / Math.max(1.0f, input.power());
                    out.set(ITEM, Channel.X, -1.6f);
                    out.set(ITEM, Channel.YAW, SWEEP_YAW * (float) Math.sin(turn * Math.PI * 4.0));
                }
                case CANCEL, HIT, CRIT -> {
                    // Nothing extra: the transition eases back.
                }
            }
        }
        if (input.swinging()) {
            SWING_1P.apply(out, input.swing() * SWING_TICKS);
        }
        // A hit jolts the mop with the same snap and bounce as the head's squash.
        out.add(ITEM, Channel.PITCH, KICK_PITCH * hitSquash(1.0f - Math.max(0.0f, Math.min(1.0f, input.kick()))));
    }

    /**
     * How far the mop turns in the fist (radians, about the hand's sideways axis) to point at the pose's pole
     * elevation: unturned, the pole stands at right angles to the arm, so it points straight forward with the
     * arm hanging down and rises as much as the arm is raised.
     */
    public static float gripAngle(Pose thirdPerson) {
        return thirdPerson.get(POLE, Channel.PITCH) + thirdPerson.get(MAIN, Channel.PITCH);
    }

    /** Sideways angle of the swing at a swing progress, radians (negative wound out, positive swept across). */
    public static float swingSweep(float progress) {
        return SWING_YAW.sample(progress * SWING_TICKS);
    }

    /** Whether the swing at this progress is sweeping across (between wind-up and follow-through). */
    public static boolean swingStriking(float progress) {
        float tick = progress * SWING_TICKS;
        return tick > SWING_WIND_UP && tick < SWING_STRIKE_END;
    }

    /**
     * How squashed the mop head is over a hit (0 = the hit, 1 = over): squashed at once, springing back with a
     * small second bounce.
     */
    public static float hitSquash(float progress) {
        return HIT_SQUASH.sample(progress);
    }

    /** Spin of the whole body around its vertical axis during a Bubble Sweep, in radians (0 otherwise). */
    public static float sweepSpin(Input input) {
        if (input.move() != MopAnimation.SWEEP) {
            return 0.0f;
        }
        float turn = input.elapsed() / Math.max(1.0f, input.power());
        return (float) (-Math.PI * 4.0) * Ease.SINE_IN_OUT.apply(turn);
    }
}
