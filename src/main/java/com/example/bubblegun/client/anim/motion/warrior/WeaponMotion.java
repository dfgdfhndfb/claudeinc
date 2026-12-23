package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.Track;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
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
    /** Blade speeds (blocks per tick, across the blade) from which its edge starts turning into the cut, and fully. */
    private static final double EDGE_SPEED_FROM = 0.1;
    private static final double EDGE_SPEED_FULL = 0.4;
    /** How far the blade's way can turn from the way of the strike before its edge stops leading (cosines). */
    private static final double EDGE_COURSE_FROM = 0.15;
    private static final double EDGE_COURSE_FULL = 0.6;
    /** Half the time step the blade's speed is measured over, ticks (long enough to smooth out flicks). */
    private static final float EDGE_SAMPLE_TICKS = 0.9f;
    /** The largest turn of the edge into the cut made in full, radians (beyond it the turn fades out). */
    private static final double MAX_EDGE_TURN = Math.PI * 0.88;
    /** How long the blade takes to turn its edge in as the strike begins, and back as it ends, ticks. */
    private static final double EDGE_RAMP_TICKS = 3.0;
    /** Samples of a move scanned for the moment its blade is fastest. */
    private static final int STRIKE_SCAN_STEPS = 48;
    /** Where along the main blade its speed is measured (share of the trail line from root to tip). */
    private static final float EDGE_POINT = 0.7f;
    /** Cutting directions shorter than this across the blade's length are not used to turn it. */
    private static final double MIN_CUT_ACROSS = 0.25;
    /** How far the support shoulder may go forward (negative) or back to reach the weapon, pixels. */
    private static final float SHOULDER_REACH_FORWARD = -4.5f;
    private static final float SHOULDER_REACH_BACK = 3.0f;
    private static final int GRIP_ITERATIONS = 3;
    /** The ground under the holder's feet in the player model's space (pixels, y down), less a pixel of give. */
    private static final double GROUND_Y = 23.0;
    /** The most a blade is turned to keep it out of the ground, radians, and the steps tried each way. */
    private static final float MAX_GROUND_LIFT = 1.6f;
    private static final int GROUND_LIFT_STEPS = 24;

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

        /** The same input at another moment of the move (for measuring how fast the weapon moves). */
        public Input at(float elapsedTicks) {
            return new Input(move, moveStart, elapsedTicks, length, power, charge, sprinting, walkPhase, walkAmount,
                    kick, crit, time + (elapsedTicks - elapsed));
        }
    }

    /** What the transition smoothing compares: a change of any part starts a blend. */
    private record StateKey(@Nullable WarriorMove move, float moveStart, boolean sprinting) {
    }

    /**
     * The way a move strikes, found once: which of the blade's cutting directions leads it and the way the blade
     * travels at its fastest (across the blade, in the frame its roll turns about).
     */
    private record Strike(int cut, double courseX, double courseY, boolean spins) {
    }

    /** Which strike of which half in which view. */
    private record StrikeKey(WarriorMove move, boolean firstPerson, boolean off, float length) {
    }

    /**
     * How a move swings, for its sound: the top speed of the main weapon's tip while it strikes (blocks per tick,
     * third person) and whether the body spins.
     */
    public record Swing(float speed, boolean spins) {
    }

    /** A strike with no blade fast enough to turn. */
    private static final Strike NO_STRIKE = new Strike(-1, 0.0, 0.0, false);

    private final Map<WarriorMove, Clip> thirdPersonClips = new EnumMap<>(WarriorMove.class);
    private final Map<WarriorMove, Clip> firstPersonClips = new EnumMap<>(WarriorMove.class);
    private final Map<StrikeKey, Strike> strikes = new HashMap<>();
    private final Map<StrikeKey, Swing> swings = new HashMap<>();
    private final Pose thirdBefore = new Pose(THIRD_PERSON);
    private final Pose thirdAfter = new Pose(THIRD_PERSON);
    private final Pose firstBefore = new Pose(FIRST_PERSON);
    private final Pose firstAfter = new Pose(FIRST_PERSON);
    @Nullable
    private WarriorWeaponSpec spec;
    @Nullable
    private WeaponAnchors anchors;
    @Nullable
    private WeaponAnchors offAnchors;
    private List<double[]> cuts = List.of();
    private List<double[]> offCuts = List.of();

    /** Gives a move its clips in both views. */
    protected final void clips(WarriorMove move, Clip thirdPerson, Clip firstPerson) {
        thirdPersonClips.put(move, thirdPerson);
        firstPersonClips.put(move, firstPerson);
    }

    /**
     * A clip played instead of the move's own for this input, in third or first person, or null for the move's own.
     * It runs on its own clock (not stretched to the move's length), so a weapon can play a longer gesture of its
     * own under a held move (the Tidal Breaker's World Tidebreaker under {@link WarriorMove#CHARGE}). None by
     * default.
     */
    @Nullable
    protected Clip variant(Input input, boolean firstPerson) {
        return null;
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
        rawThirdPerson(input, out);
        if (strikes(input)) {
            rawThirdPerson(input.at(input.elapsed() - EDGE_SAMPLE_TICKS), thirdBefore);
            rawThirdPerson(input.at(input.elapsed() + EDGE_SAMPLE_TICKS), thirdAfter);
            orient(input, out, false);
            orient(input, out, true);
        }
        keepOffGround(input, out);
        float tremble = tremble(input);
        out.add(MAIN, Channel.PITCH, tremble - HIT_KICK * input.kick());
        out.add(SUPPORT, Channel.PITCH, tremble);
        gripSupportHand(input, out);
    }

    /** Sets the first person target pose. */
    public final void firstPerson(Input input, Pose out) {
        rawFirstPerson(input, out);
        if (strikes(input)) {
            rawFirstPerson(input.at(input.elapsed() - EDGE_SAMPLE_TICKS), firstBefore);
            rawFirstPerson(input.at(input.elapsed() + EDGE_SAMPLE_TICKS), firstAfter);
            orientFirstPerson(input, out, false);
            orientFirstPerson(input, out, true);
        }
        float tremble = tremble(input);
        float kick = input.kick() * (input.crit() ? 2.5f : 1.5f);
        for (int part : new int[] {ITEM, OFF_ITEM}) {
            out.add(part, Channel.X, tremble * 12.0f);
            out.add(part, Channel.Y, tremble * 8.0f);
            out.add(part, Channel.Z, kick);
        }
    }

    /** The third person pose as the clips give it, before the blade is turned into the cut. */
    private void rawThirdPerson(Input input, Pose out) {
        out.reset();
        restThirdPerson(input, out);
        play(thirdPersonClips, input, out);
    }

    /** The first person pose as the clips give it, before the blade is turned into the cut. */
    private void rawFirstPerson(Input input, Pose out) {
        out.reset();
        restFirstPerson(input, out);
        play(firstPersonClips, input, out);
        holdFirstPerson(out);
    }

    /**
     * Gives the motion its weapon: when its moves strike, and the shape of its blades, where it is held and where
     * it cuts (the second half's for a paired weapon). Without anchors the blade is not turned into the cut and
     * the second hand is left as posed.
     */
    public final void bind(WarriorWeaponSpec spec, @Nullable WeaponAnchors main, @Nullable WeaponAnchors off) {
        this.spec = spec;
        this.anchors = main;
        this.offAnchors = off;
        this.cuts = cutDirections(main, tipLeads());
        this.offCuts = cutDirections(off, tipLeads());
        this.strikes.clear();
        this.swings.clear();
    }

    /**
     * How the input's move swings (see {@link Swing}), worked out once per move from its clips: a weapon without
     * anchors, or no move, swings at a moderate speed without spinning.
     */
    public final Swing swing(Input input) {
        WarriorMove move = input.move();
        if (move == null || anchors == null) {
            return new Swing(1.0f, false);
        }
        StrikeKey key = new StrikeKey(move, false, false, input.length());
        Swing known = swings.get(key);
        if (known != null) {
            return known;
        }
        Pose before = new Pose(THIRD_PERSON);
        Pose after = new Pose(THIRD_PERSON);
        WeaponAnchors.Point tip = anchors.bladeTip();
        float[] window = strikeWindow(input);
        double fastest = 0.0;
        boolean spins = false;
        for (int step = 0; step <= STRIKE_SCAN_STEPS; step++) {
            Input sample = input.at(window[0] + (window[1] - window[0]) * step / STRIKE_SCAN_STEPS);
            Input early = sample.at(sample.elapsed() - EDGE_SAMPLE_TICKS);
            Input late = sample.at(sample.elapsed() + EDGE_SAMPLE_TICKS);
            spins |= bodySpin(sample) != 0.0f;
            rawThirdPerson(early, before);
            rawThirdPerson(late, after);
            double[] from = WeaponKinematics.weapon(this, before, false, bodySpin(early), true).apply(tip);
            double[] to = WeaponKinematics.weapon(this, after, false, bodySpin(late), true).apply(tip);
            double distance = Math.sqrt((to[0] - from[0]) * (to[0] - from[0]) + (to[1] - from[1]) * (to[1] - from[1])
                    + (to[2] - from[2]) * (to[2] - from[2]));
            fastest = Math.max(fastest, distance / 16.0 / (2.0 * EDGE_SAMPLE_TICKS));
        }
        Swing found = new Swing((float) fastest, spins);
        swings.put(key, found);
        return found;
    }

    /** Whether {@link #bind} was called. */
    public final boolean bound() {
        return spec != null;
    }

    /**
     * How strongly the blade turns its edge into the cut while it strikes, 0..1. A blade swung by its clips alone
     * leads with whatever side faces the way it goes; turned, the cutting edge (or striking face) leads, as with a
     * wrist turning the blade. Weapons that do not cut with an edge (fists, discs, a thrown blade) return 0.
     */
    protected float bladeOrientation() {
        return 1.0f;
    }

    /**
     * Whether the blade strikes tip first rather than edge first: a scythe's hooked blade sweeps ahead of its
     * snath, its inner edge drawn through what it reaches, so the blade (never the snath) meets the target first.
     */
    protected boolean tipLeads() {
        return false;
    }

    /**
     * How far the second hand lets go of a two-handed weapon during this input, 0 (holding it) to 1 (free, as the
     * clips pose it). Holding on by default.
     */
    protected float supportRelease(Input input) {
        // Running, the weapon is carried in one hand and the other swings free.
        return input.move() == null && input.sprinting() ? 1.0f : 0.0f;
    }

    /**
     * Puts the second hand of a two-handed weapon on its haft, where its anchors say it is held: the support arm
     * is aimed at that point and its shoulder moves forward or back (within reach) so the fist meets it. Part of
     * every target pose, so a blend between two poses keeps the hand on the haft and a hand letting go (see
     * {@link #supportRelease}) leaves it smoothly. Does nothing for one-handed and paired weapons.
     */
    private void gripSupportHand(Input input, Pose pose) {
        WeaponAnchors held = anchors;
        if (held == null || held.support() == null) {
            return;
        }
        float hold = 1.0f - Math.max(0.0f, Math.min(1.0f, supportRelease(input)));
        if (hold <= 0.0f) {
            return;
        }
        double[] target = WeaponKinematics.weapon(this, pose, false, 0.0f, true).apply(held.support());
        double[] reach = WeaponKinematics.fistReach(false);
        double length = Math.sqrt(reach[0] * reach[0] + reach[1] * reach[1] + reach[2] * reach[2]);
        float posedPitch = pose.get(SUPPORT, Channel.PITCH);
        float posedYaw = pose.get(SUPPORT, Channel.YAW);
        float posedZ = pose.get(SUPPORT, Channel.Z);
        float roll = pose.get(SUPPORT, Channel.ROLL);
        float shoulderZ = posedZ;
        float pitch = posedPitch;
        float yaw = posedYaw;
        for (int iteration = 0; iteration < GRIP_ITERATIONS; iteration++) {
            pose.set(SUPPORT, Channel.Z, shoulderZ);
            double[] pivot = WeaponKinematics.shoulder(pose, false);
            double dx = target[0] - pivot[0];
            double dy = target[1] - pivot[1];
            double dz = target[2] - pivot[2];
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance < 1.0e-3) {
                break;
            }
            // Into the frame after the arm's roll, scaled to the arm's reach.
            double cos = Math.cos(roll);
            double sin = Math.sin(roll);
            double ax = (dx * cos + dy * sin) * length / distance;
            double ay = (-dx * sin + dy * cos) * length / distance;
            double az = dz * length / distance;
            double radius = Math.hypot(reach[1], reach[2]);
            double phase = Math.atan2(reach[2], reach[1]);
            double swing = Math.acos(Math.max(-1.0, Math.min(1.0, ay / radius)));
            float pitchA = (float) (swing - phase);
            float pitchB = (float) (-swing - phase);
            pitch = Math.abs(wrap(pitchA - pitch)) <= Math.abs(wrap(pitchB - pitch))
                    ? pitch + wrap(pitchA - pitch) : pitch + wrap(pitchB - pitch);
            double turnedZ = reach[1] * Math.sin(pitch) + reach[2] * Math.cos(pitch);
            float aimedYaw = (float) (Math.atan2(ax, az) - Math.atan2(reach[0], turnedZ));
            yaw = yaw + wrap(aimedYaw - yaw);
            // Move the shoulder along z so the fist's reach meets the haft.
            if (Math.abs(dz) > 0.25 * distance) {
                float shift = (float) ((distance - length) * distance / dz);
                float forward = Math.min(SHOULDER_REACH_FORWARD, posedZ);
                float back = Math.max(SHOULDER_REACH_BACK, posedZ);
                shoulderZ = Math.max(forward, Math.min(back, shoulderZ + shift));
            }
        }
        pose.set(SUPPORT, Channel.PITCH, posedPitch + hold * wrap(pitch - posedPitch));
        pose.set(SUPPORT, Channel.YAW, posedYaw + hold * wrap(yaw - posedYaw));
        pose.set(SUPPORT, Channel.Z, posedZ + hold * (shoulderZ - posedZ));
    }

    /**
     * Stops a blade that would go through the ground at the ground, as a heavy blow ends on it: the weapon is
     * turned in the fist just enough to keep its lowest striking point above the holder's feet. Weapons that do
     * not cut with an edge (see {@link #bladeOrientation}) are left alone: a fist or a thrown blade is posed as
     * it is.
     */
    private void keepOffGround(Input input, Pose out) {
        if (anchors == null || input.move() == null || bladeOrientation() <= 0.0f) {
            return;
        }
        float spin = bodySpin(input);
        if (lowestPoint(out, spin) <= GROUND_Y) {
            return;
        }
        // The smallest turn either way that clears the ground (a weapon with blades at both ends may need to
        // be lowered rather than lifted); if none does, the turn that keeps it highest.
        float posed = out.get(GRIP, Channel.PITCH);
        float best = 0.0f;
        double bestLow = Double.POSITIVE_INFINITY;
        boolean cleared = false;
        for (int step = 1; step <= GROUND_LIFT_STEPS && !cleared; step++) {
            float turn = MAX_GROUND_LIFT * step / GROUND_LIFT_STEPS;
            for (float lift : new float[] {turn, -turn}) {
                out.set(GRIP, Channel.PITCH, posed + lift);
                double low = lowestPoint(out, spin);
                if (low <= GROUND_Y) {
                    best = lift;
                    cleared = true;
                    break;
                }
                if (low < bestLow) {
                    bestLow = low;
                    best = lift;
                }
            }
        }
        out.set(GRIP, Channel.PITCH, posed + best);
    }

    /** How low the main weapon's blades reach in the pose (the largest y of their lines and edges, pixels). */
    private double lowestPoint(Pose pose, float spin) {
        WeaponKinematics.Frame frame = WeaponKinematics.weapon(this, pose, false, spin, true);
        double lowest = Double.NEGATIVE_INFINITY;
        for (WeaponAnchors.Blade blade : anchors.blades()) {
            for (WeaponAnchors.Point point : blade.trail()) {
                lowest = Math.max(lowest, frame.apply(point)[1]);
            }
            for (WeaponAnchors.Edge edge : blade.edges()) {
                for (WeaponAnchors.Point point : edge.points()) {
                    lowest = Math.max(lowest, frame.apply(point)[1]);
                }
            }
        }
        return lowest;
    }

    /** Whether the input is a strike whose blade turns into the cut. */
    private boolean strikes(Input input) {
        WarriorMove move = input.move();
        if (move == null || move.held() || anchors == null || bladeOrientation() <= 0.0f) {
            return false;
        }
        return move.combo() || move == WarriorMove.AIR || move == WarriorMove.CHARGED || move == WarriorMove.SPECIAL
                || move == WarriorMove.COUNTER;
    }

    /** Third person: turns one half's blade so its edge leads (see {@link #bladeOrientation}). */
    private void orient(Input input, Pose out, boolean off) {
        turnEdge(input, out, false, off, thirdBefore, thirdAfter);
    }

    /** First person: turns one half's blade so its edge leads. */
    private void orientFirstPerson(Input input, Pose out, boolean off) {
        turnEdge(input, out, true, off, firstBefore, firstAfter);
    }

    private void turnEdge(Input input, Pose out, boolean firstPerson, boolean off, Pose before, Pose after) {
        WeaponAnchors shape = off ? offAnchors : anchors;
        List<double[]> cutList = off ? offCuts : cuts;
        if (shape == null || cutList.isEmpty()) {
            return;
        }
        Strike strike = strike(input, firstPerson, off);
        // A whirl seen in first person is the blade swept to and fro across the view: it keeps its pose.
        if (strike.cut() < 0 || firstPerson && strike.spins()) {
            return;
        }
        double[] across = across(input, out, before, after, firstPerson, off, shape);
        // Slow, the blade is turned for the strike to come; fast, it follows the way it really goes, unless that
        // is back against the strike (a wind-up), when it is left as posed.
        double speedWeight = smoothStep(EDGE_SPEED_FROM, EDGE_SPEED_FULL, across[2]);
        double length = Math.hypot(across[0], across[1]);
        double headingX = strike.courseX();
        double headingY = strike.courseY();
        double courseWeight = 1.0;
        if (length > 1.0e-9) {
            double unitX = across[0] / length;
            double unitY = across[1] / length;
            double course = unitX * strike.courseX() + unitY * strike.courseY();
            courseWeight = 1.0 - speedWeight * (1.0 - smoothStep(EDGE_COURSE_FROM, EDGE_COURSE_FULL, course));
            headingX = unitX * speedWeight + strike.courseX() * (1.0 - speedWeight);
            headingY = unitY * speedWeight + strike.courseY() * (1.0 - speedWeight);
        }
        double weight = courseWeight * bladeOrientation() * strikeEnvelope(input);
        if (weight <= 0.0 || Math.hypot(headingX, headingY) < 1.0e-6) {
            return;
        }
        int part = rollPart(firstPerson, off);
        float side = firstPerson && off ? -1.0f : 1.0f;
        double[] cut = cutList.get(strike.cut());
        float current = out.get(part, Channel.ROLL) * side;
        float wanted = (float) (Math.atan2(headingY, headingX) - Math.atan2(cut[1], cut[0]));
        float turn = wrap(wanted - current);
        // A wrist turns the blade by up to half a turn; near that the way round is undecided, so it gives up
        // smoothly rather than flipping from one way to the other.
        double reach = 1.0 - smoothStep(MAX_EDGE_TURN, Math.PI, Math.abs(turn));
        float turned = current + (float) (weight * reach) * turn;
        out.set(part, Channel.ROLL, turned * side);
    }

    /** 1 while the move strikes, easing in and out at the ends of its strike window (see {@link #strikeWindow}). */
    private double strikeEnvelope(Input input) {
        float[] window = strikeWindow(input);
        double ramp = Math.max(0.5, Math.min(EDGE_RAMP_TICKS, (window[1] - window[0]) * 0.25));
        double elapsed = input.elapsed();
        return smoothStep(window[0], window[0] + ramp, elapsed)
                * (1.0 - smoothStep(window[1] - ramp, window[1], elapsed));
    }

    private static int rollPart(boolean firstPerson, boolean off) {
        if (firstPerson) {
            return off ? OFF_ITEM : ITEM;
        }
        return off ? OFF_GRIP : GRIP;
    }

    /**
     * How the blade moves across its length at the input's moment: {x, y} in the frame its roll turns about
     * (any scale) and the speed across in blocks per tick.
     */
    private double[] across(Input input, Pose now, Pose before, Pose after, boolean firstPerson, boolean off,
                            WeaponAnchors shape) {
        WeaponAnchors.Point point = trailPoint(shape.blades().get(0), EDGE_POINT);
        double[] from;
        double[] to;
        WeaponKinematics.Frame unturned;
        double unit;
        if (firstPerson) {
            from = WeaponKinematics.firstPerson(this, before, off, true).apply(point);
            to = WeaponKinematics.firstPerson(this, after, off, true).apply(point);
            unturned = WeaponKinematics.firstPerson(this, now, off, false);
            unit = 1.0;
        } else {
            float elapsed = input.elapsed();
            from = WeaponKinematics.weapon(this, before, off, bodySpin(input.at(elapsed - EDGE_SAMPLE_TICKS)), true)
                    .apply(point);
            to = WeaponKinematics.weapon(this, after, off, bodySpin(input.at(elapsed + EDGE_SAMPLE_TICKS)), true)
                    .apply(point);
            unturned = WeaponKinematics.weapon(this, now, off, bodySpin(input), false);
            unit = 1.0 / 16.0;
        }
        double step = 2.0 * EDGE_SAMPLE_TICKS;
        double[] velocity = {(to[0] - from[0]) / step, (to[1] - from[1]) / step, (to[2] - from[2]) / step};
        double speed = Math.sqrt(velocity[0] * velocity[0] + velocity[1] * velocity[1] + velocity[2] * velocity[2]);
        double[] local = unturned.unapplyDirection(velocity);
        double localLength = Math.sqrt(local[0] * local[0] + local[1] * local[1] + local[2] * local[2]);
        if (localLength < 1.0e-12) {
            return new double[3];
        }
        double share = Math.hypot(local[0], local[1]) / localLength;
        return new double[] {local[0], local[1], speed * share * unit};
    }

    /** The strike of a move, scanned once per move, view and half. */
    private Strike strike(Input input, boolean firstPerson, boolean off) {
        StrikeKey key = new StrikeKey(input.move(), firstPerson, off, input.length());
        Strike known = strikes.get(key);
        if (known != null) {
            return known;
        }
        Strike found = scanStrike(input, firstPerson, off);
        strikes.put(key, found);
        return found;
    }

    /**
     * Finds how the move strikes: the way the blade travels as its first blow lands (or, if it is barely moving
     * then, when it is fastest during the strike) and which cut leads it then with the least turn of the wrist.
     */
    private Strike scanStrike(Input input, boolean firstPerson, boolean off) {
        WeaponAnchors shape = off ? offAnchors : anchors;
        List<double[]> cutList = off ? offCuts : cuts;
        if (shape == null || cutList.isEmpty()) {
            return NO_STRIKE;
        }
        Rig rig = firstPerson ? FIRST_PERSON : THIRD_PERSON;
        Pose now = new Pose(rig);
        Pose before = new Pose(rig);
        Pose after = new Pose(rig);
        int part = rollPart(firstPerson, off);
        float side = firstPerson && off ? -1.0f : 1.0f;
        float[] window = strikeWindow(input);
        double[] chosenAcross = null;
        float chosenRoll = 0.0f;
        double fastest = EDGE_SPEED_FROM;
        boolean spins = false;
        // The moment the first blow lands comes first; the fastest moment of the strike is the fallback.
        for (int step = -1; step <= STRIKE_SCAN_STEPS; step++) {
            float elapsed = step < 0 ? window[2] : window[0] + (window[1] - window[0]) * step / STRIKE_SCAN_STEPS;
            Input sample = input.at(elapsed);
            spins |= bodySpin(sample) != 0.0f;
            Input early = sample.at(elapsed - EDGE_SAMPLE_TICKS);
            Input late = sample.at(elapsed + EDGE_SAMPLE_TICKS);
            if (firstPerson) {
                rawFirstPerson(sample, now);
                rawFirstPerson(early, before);
                rawFirstPerson(late, after);
            } else {
                rawThirdPerson(sample, now);
                rawThirdPerson(early, before);
                rawThirdPerson(late, after);
            }
            double[] across = across(sample, now, before, after, firstPerson, off, shape);
            if (step < 0 && across[2] >= EDGE_SPEED_FULL) {
                chosenAcross = across;
                chosenRoll = now.get(part, Channel.ROLL) * side;
                fastest = Double.POSITIVE_INFINITY;
                continue;
            }
            if (across[2] > fastest) {
                fastest = across[2];
                chosenAcross = across;
                chosenRoll = now.get(part, Channel.ROLL) * side;
            }
        }
        if (chosenAcross == null) {
            return NO_STRIKE;
        }
        double heading = Math.atan2(chosenAcross[1], chosenAcross[0]);
        int chosen = 0;
        float smallest = Float.MAX_VALUE;
        for (int index = 0; index < cutList.size(); index++) {
            double[] cut = cutList.get(index);
            float turn = Math.abs(wrap((float) (heading - Math.atan2(cut[1], cut[0])) - chosenRoll));
            if (turn < smallest) {
                smallest = turn;
                chosen = index;
            }
        }
        double norm = Math.hypot(chosenAcross[0], chosenAcross[1]);
        return new Strike(chosen, chosenAcross[0] / norm, chosenAcross[1] / norm, spins);
    }

    /**
     * When a move's blade is striking, in ticks of the move: {start, end, first blow}, from a little before its
     * first blow lands to a little after its last one (the whole move if its timing is unknown).
     */
    private float[] strikeWindow(Input input) {
        float length = Math.max(1.0f, input.length());
        WarriorWeaponSpec.MoveTiming timing = spec == null || input.move() == null ? null : spec.timing(input.move());
        if (timing == null) {
            return new float[] {0.0f, length, length * 0.5f};
        }
        float first = timing.impact();
        float last = timing.strikeAt(timing.strikes() - 1);
        float lead = Math.max(2.0f, Math.min(7.0f, first * 0.7f));
        float follow = Math.max(1.5f, Math.min(5.0f, (timing.duration() - last) * 0.5f));
        float scale = length / Math.max(1.0f, timing.duration());
        return new float[] {Math.max(0.0f, (first - lead) * scale), Math.min(length, (last + follow) * scale),
                first * scale};
    }

    /**
     * The directions the main blade cuts in, across its length (unit {x, y} in the weapon's model): one per edge
     * that points far enough sideways, or the way from the blade's root to its tip if the tip leads.
     */
    private static List<double[]> cutDirections(@Nullable WeaponAnchors shape, boolean tipFirst) {
        if (shape == null) {
            return List.of();
        }
        if (tipFirst) {
            WeaponAnchors.Point root = shape.bladeRoot();
            WeaponAnchors.Point tip = shape.bladeTip();
            double x = tip.x() - root.x();
            double y = tip.y() - root.y();
            double across = Math.hypot(x, y);
            return across < 1.0e-6 ? List.of() : List.of(new double[] {x / across, y / across});
        }
        List<double[]> found = new ArrayList<>();
        for (WeaponAnchors.Edge edge : shape.blades().get(0).edges()) {
            double x = 0.0;
            double y = 0.0;
            for (WeaponAnchors.Point normal : edge.normals()) {
                x += normal.x();
                y += normal.y();
            }
            int count = edge.normals().size();
            double across = Math.hypot(x, y) / count;
            if (across >= MIN_CUT_ACROSS) {
                found.add(new double[] {x / (across * count), y / (across * count)});
            }
        }
        return List.copyOf(found);
    }

    /** A point on a blade's trail line, {@code share} of the way from its root to its tip. */
    private static WeaponAnchors.Point trailPoint(WeaponAnchors.Blade blade, float share) {
        List<WeaponAnchors.Point> line = blade.trail();
        float position = share * (line.size() - 1);
        int index = Math.min(line.size() - 2, (int) position);
        float fraction = position - index;
        WeaponAnchors.Point a = line.get(index);
        WeaponAnchors.Point b = line.get(index + 1);
        return new WeaponAnchors.Point(a.x() + (b.x() - a.x()) * fraction, a.y() + (b.y() - a.y()) * fraction,
                a.z() + (b.z() - a.z()) * fraction);
    }

    /** An angle brought into -pi..pi. */
    private static float wrap(float angle) {
        double wrapped = Math.IEEEremainder(angle, Math.PI * 2.0);
        return (float) wrapped;
    }

    /** 0 below {@code from}, 1 above {@code full}, smooth between. */
    private static double smoothStep(double from, double full, double value) {
        double t = Math.max(0.0, Math.min(1.0, (value - from) / (full - from)));
        return t * t * (3.0 - 2.0 * t);
    }

    private void play(Map<WarriorMove, Clip> clips, Input input, Pose out) {
        WarriorMove move = input.move();
        if (move == null) {
            return;
        }
        Clip own = variant(input, clips == firstPersonClips);
        if (own != null) {
            // A variant runs on its own clock: its timing is its own, not the move's.
            own.apply(out, Math.min(input.elapsed(), own.length()));
            return;
        }
        Clip clip = clips.get(move);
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

    /**
     * Several whole turns of the body (radians) between two keys of a clip {@code clipLength} ticks long, eased in
     * and out; 0 outside them (whole turns, so the end matches the start). For {@link #bodySpin}.
     *
     * @param count how many turns (at least 1)
     */
    protected static float turns(Input input, float from, float to, float clipLength, int count) {
        return fullTurn(input, from, to, clipLength) * Math.max(1, count);
    }

    /** Cosine of the walk phase scaled by the walking speed: the basic stride sway. */
    protected static float stride(Input input, float frequency, float amount) {
        return (float) Math.cos(input.walkPhase() * frequency) * amount * input.walkAmount();
    }
}
