package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.Track;
import com.example.bubblegun.warrior.WarriorMove;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Motion of one warrior weapon, for a right-handed holder (the game mirrors yaw, roll and sideways offsets for the
 * left hand). Each weapon declares its own keyframed clip for every move in both views, and its own rest, walk and
 * sprint poses; this base plays them, stretched to the move's real length so the blow on screen lands on the
 * server's impact tick. Switches between moves are smoothed by the caller's inertializer, keyed by
 * {@link #stateKey}.
 *
 * <ul>
 *   <li>Third person ({@link #THIRD_PERSON}): radians for the arms and body twist; the arms' {@code Z} is the
 *       shoulder moving forward (negative) or back in pixels; the {@code item} part aims the weapon: its
 *       {@code PITCH} is the weapon's elevation above the horizon (up positive), whatever the arm does (see
 *       {@link #gripPitch}); {@code YAW} turns it sideways in the fist and {@code ROLL} rolls it. A paired
 *       weapon's second half is aimed the same way by {@code off_item} in the support hand (see
 *       {@link #offGripPitch}); its yaw and roll are in the body's frame, like the support arm's.</li>
 *   <li>First person ({@link #FIRST_PERSON}): the held weapon as one part: offsets in model pixels ({@code X} to
 *       the right, {@code Y} up, {@code Z} back) and angles ({@code PITCH} tip up, {@code YAW} tip to the left,
 *       {@code ROLL}). A paired weapon's second half is {@code off_item}, held in the other hand and mirrored
 *       like it: its {@code X} points outwards (to the left of the screen) and its yaw and roll are mirrored.</li>
 * </ul>
 */
public abstract class WeaponMotion {

    public static final Rig THIRD_PERSON = Rig.of("main_arm", "support_arm", "body", "item", "off_item");
    public static final Rig FIRST_PERSON = Rig.of("item", "off_item");

    protected static final int MAIN = THIRD_PERSON.part("main_arm");
    protected static final int SUPPORT = THIRD_PERSON.part("support_arm");
    protected static final int BODY = THIRD_PERSON.part("body");
    protected static final int GRIP = THIRD_PERSON.part("item");
    protected static final int OFF_GRIP = THIRD_PERSON.part("off_item");
    protected static final int ITEM = FIRST_PERSON.part("item");
    protected static final int OFF_ITEM = FIRST_PERSON.part("off_item");

    /** Shaking of a full charge, radians and pixels. */
    private static final float FULL_CHARGE_TREMBLE = 0.035f;
    private static final float HIT_KICK = 0.12f;

    /**
     * What the motion depends on.
     *
     * @param move       the move being played, or {@code null}
     * @param moveStart  when it started (tells a new play of the same move from the old one)
     * @param elapsed    ticks since it started
     * @param length     its length in ticks (for timed moves; held moves ignore it)
     * @param power      its power (the charge of a charged attack)
     * @param charge     charge 0..1 of a heavy attack being held
     * @param sprinting  whether the holder sprints
     * @param walkPhase  distance walked (limb angle)
     * @param walkAmount walking speed 0..1 (limb distance)
     * @param kick       hit kick 1..0 (1 right at the hit)
     * @param crit       whether the kick is a critical hit
     * @param time       the holder's age in ticks, with the frame's fraction
     */
    public record Input(@Nullable WarriorMove move, float moveStart, float elapsed, float length, float power,
                        float charge, boolean sprinting, float walkPhase, float walkAmount, float kick,
                        boolean crit, float time) {
    }

    /** What the transition smoothing compares: a change of any part starts a blend. */
    private record StateKey(@Nullable WarriorMove move, float moveStart, boolean sprinting) {
    }

    private final Map<WarriorMove, Clip> thirdPersonClips = new EnumMap<>(WarriorMove.class);
    private final Map<WarriorMove, Clip> firstPersonClips = new EnumMap<>(WarriorMove.class);

    /** Gives a move its clips in both views. */
    protected final void clips(WarriorMove move, Clip thirdPerson, Clip firstPerson) {
        thirdPersonClips.put(move, thirdPerson);
        firstPersonClips.put(move, firstPerson);
    }

    /** The idle, walking or sprinting pose in third person (right-handed). */
    protected abstract void restThirdPerson(Input input, Pose out);

    /** The idle, walking or sprinting pose in first person. */
    protected abstract void restFirstPerson(Input input, Pose out);

    /**
     * Where the weapon is held in first person on top of every pose, added after the clips: long weapons are
     * gripped further up so their heads are in view. Nothing by default.
     */
    protected void holdFirstPerson(Pose out) {
    }

    /** Sets the third person target pose (right-handed). */
    public final void thirdPerson(Input input, Pose out) {
        out.reset();
        restThirdPerson(input, out);
        play(thirdPersonClips, input, out);
        float tremble = tremble(input);
        out.add(MAIN, Channel.PITCH, tremble - HIT_KICK * input.kick());
        out.add(SUPPORT, Channel.PITCH, tremble);
    }

    /** Sets the first person target pose. */
    public final void firstPerson(Input input, Pose out) {
        out.reset();
        restFirstPerson(input, out);
        play(firstPersonClips, input, out);
        holdFirstPerson(out);
        float tremble = tremble(input);
        float kick = input.kick() * (input.crit() ? 2.5f : 1.5f);
        for (int part : new int[] {ITEM, OFF_ITEM}) {
            out.add(part, Channel.X, tremble * 12.0f);
            out.add(part, Channel.Y, tremble * 8.0f);
            out.add(part, Channel.Z, kick);
        }
    }

    private static void play(Map<WarriorMove, Clip> clips, Input input, Pose out) {
        WarriorMove move = input.move();
        Clip clip = move == null ? null : clips.get(move);
        if (clip == null) {
            return;
        }
        if (move.held()) {
            clip.apply(out, Math.min(input.elapsed(), clip.length()));
        } else {
            clip.applyStretched(out, input.elapsed(), Math.max(1.0f, input.length()));
        }
    }

    /** A full charge trembles under the strain. */
    private static float tremble(Input input) {
        if (input.move() != WarriorMove.CHARGE || input.charge() < 1.0f) {
            return 0.0f;
        }
        return (float) Math.sin(input.time() * 2.7f) * FULL_CHARGE_TREMBLE;
    }

    /** The state the transition smoothing tracks for this input. */
    public Object stateKey(Input input) {
        return new StateKey(input.move(), input.move() == null ? 0.0f : input.moveStart(),
                input.move() == null && input.sprinting());
    }

    /** How long the transition into this input's state takes, in ticks: quick into blows, slow back to rest. */
    public float blendTicks(Input input) {
        WarriorMove move = input.move();
        if (move == null) {
            return 6.0f;
        }
        return switch (move) {
            case PARRY, COUNTER -> 1.5f;
            case BLOCK -> 2.5f;
            case CHARGE -> 4.0f;
            case CANCEL -> 6.0f;
            case EQUIP -> 1.0f;
            default -> 2.0f;
        };
    }

    /**
     * How far the weapon turns in the fist (radians, about the hand's sideways axis) to point at the pose's
     * elevation: unturned, the weapon stands at right angles to the arm, so it points straight forward with the
     * arm hanging down and rises as much as the arm is raised. Weapons worn on the hand rather than held
     * (gauntlets) override this to keep a fixed turn.
     */
    public float gripPitch(Pose thirdPerson) {
        return thirdPerson.get(GRIP, Channel.PITCH) + thirdPerson.get(MAIN, Channel.PITCH);
    }

    /** As {@link #gripPitch}, for a paired weapon's second half in the support hand. */
    public float offGripPitch(Pose thirdPerson) {
        return thirdPerson.get(OFF_GRIP, Channel.PITCH) + thirdPerson.get(SUPPORT, Channel.PITCH);
    }

    /**
     * How big the weapon is drawn in first person, as a share of its real size: big weapons are drawn smaller so
     * they frame the view instead of filling it (third person always shows the real size).
     */
    public float firstPersonScale() {
        return 1.0f;
    }

    /** Turn of the whole body around its vertical axis for spinning moves, in radians (0 for most moves). */
    public float bodySpin(Input input) {
        return 0.0f;
    }

    /**
     * Keys for a track from (time, value) pairs, eased with the default monotone spline (no overshoot).
     *
     * @throws IllegalArgumentException if the values do not come in pairs
     */
    protected static UnaryOperator<Track.Builder> keys(float... pairs) {
        if (pairs.length == 0 || pairs.length % 2 != 0) {
            throw new IllegalArgumentException("keys need (time, value) pairs, got " + pairs.length + " values");
        }
        return builder -> {
            for (int i = 0; i < pairs.length; i += 2) {
                builder.key(pairs[i], pairs[i + 1]);
            }
            return builder;
        };
    }

    /**
     * A full turn of the body (radians) between two keys of a clip {@code clipLength} ticks long, eased in and out;
     * 0 outside them. For {@link #bodySpin}.
     */
    protected static float fullTurn(Input input, float from, float to, float clipLength) {
        float scale = clipLength / Math.max(1.0f, input.length());
        float t = input.elapsed() * scale;
        if (t <= from || t >= to) {
            return 0.0f;
        }
        float progress = (t - from) / (to - from);
        return Ease.SINE_IN_OUT.apply(progress) * (float) Math.PI * 2.0f;
    }

    /** Cosine of the walk phase scaled by the walking speed: the basic stride sway. */
    protected static float stride(Input input, float frequency, float amount) {
        return (float) Math.cos(input.walkPhase() * frequency) * amount * input.walkAmount();
    }
}
