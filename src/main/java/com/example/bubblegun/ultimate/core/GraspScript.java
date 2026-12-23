package com.example.bubblegun.ultimate.core;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What the hands of one grasp do, tick by tick from the moment they rise: they emerge, grab (the fingers close on
 * the target {@link #CONTACT_DELAY} ticks into the grab), act by their {@link GraspType} and sink back. The target
 * is held from {@link #contactTick} to {@link #releaseTick}; if the blow the grasp ends with (a slam, a throw, a
 * toss, a clash) lands while it is still held, {@link #strikes} is true and the blow lands on the release tick.
 *
 * <p>No one is held without end: a script is made for a limit (a player's or a boss's hold time), its holds are
 * shortened to fit it and, if that is not enough, the target is let go when the limit runs out and the blow does
 * not land; the hands go through their gestures empty-handed. Pure, so the limits can be tested.
 *
 * @param type        the grasp
 * @param phases      the hands' actions in order, back to back from tick 0
 * @param contactTick when the target is caught
 * @param releaseTick when it is let go (never before {@link #contactTick})
 * @param strikes     whether the grasp's blow lands on the release tick
 * @param effect      how far the hands move the target, as a share ({@link GraspTarget#effect()})
 */
public record GraspScript(GraspType type, List<Phase> phases, int contactTick, int releaseTick, boolean strikes,
                          double effect) {

    /** The fingers close on the target this many ticks into the grab. */
    public static final int CONTACT_DELAY = 4;
    /** A thrown target leaves the hands this many ticks into the throw. */
    public static final int THROW_RELEASE = 6;
    /** Two clashed targets meet this many ticks into the clash. */
    public static final int CLASH_CONTACT = 6;
    /** A rising hand lingers this long after its toss before it sinks, ticks. */
    public static final int TOSS_LINGER = 8;
    /** Crushing hands hold this many times longer than the others. */
    public static final int CRUSH_HOLD_FACTOR = 2;
    /** A limit that never runs out (a common creature). */
    public static final int NO_LIMIT = Integer.MAX_VALUE;

    /**
     * One action of the hands.
     *
     * @param action what they do
     * @param start  the tick it begins, from the grasp's rise
     * @param ticks  how long it lasts
     */
    public record Phase(HandAction action, int start, int ticks) {

        /** The tick after its last. */
        public int end() {
            return start + ticks;
        }
    }

    /** A script with its parts kept in order. */
    public GraspScript {
        phases = List.copyOf(phases);
        contactTick = Math.max(0, contactTick);
        releaseTick = Math.max(contactTick, releaseTick);
        effect = Double.isFinite(effect) ? Math.max(0.0, Math.min(1.0, effect)) : 0.0;
    }

    /**
     * The script of a grasp.
     *
     * @param holdTicks  how long a common hold lasts, ticks (crushing hands hold twice as long, a clash half)
     * @param limitTicks the longest the target may be held, ticks ({@link #NO_LIMIT} for none)
     */
    public static GraspScript of(GraspType type, GraspTarget target, int holdTicks, int limitTicks) {
        int hold = Math.max(0, holdTicks);
        int limit = Math.max(0, limitTicks);
        int holdPhase = switch (type) {
            case CRUSHING -> hold * CRUSH_HOLD_FACTOR;
            case CLASH -> hold / 2;
            case RISING -> 0;
            case GRIP, TWIN -> hold;
        };
        GraspScript script = build(type, holdPhase, target.effect());
        int excess = script.controlTicks() - limit;
        if (excess > 0 && holdPhase > 0) {
            script = build(type, Math.max(0, holdPhase - excess), target.effect());
        }
        if (script.controlTicks() > limit) {
            script = new GraspScript(type, script.phases, script.contactTick, script.contactTick + limit, false,
                    script.effect);
        }
        return script;
    }

    private static GraspScript build(GraspType type, int holdPhase, double effect) {
        List<Phase> phases = new ArrayList<>();
        int tick = add(phases, HandAction.EMERGE, 0, HandAction.EMERGE.ticks());
        int contact = tick + CONTACT_DELAY;
        tick = add(phases, HandAction.GRAB, tick, HandAction.GRAB.ticks());
        int release;
        boolean strikes = true;
        switch (type) {
            case GRIP -> {
                tick = add(phases, HandAction.HOLD, tick, holdPhase);
                tick = add(phases, HandAction.LIFT, tick, HandAction.LIFT.ticks());
                tick = add(phases, HandAction.SLAM, tick, HandAction.SLAM.ticks());
                release = tick;
            }
            case TWIN -> {
                tick = add(phases, HandAction.HOLD, tick, holdPhase);
                release = tick + THROW_RELEASE;
                tick = add(phases, HandAction.THROW, tick, HandAction.THROW.ticks());
            }
            case RISING -> {
                tick = add(phases, HandAction.LIFT, tick, HandAction.LIFT.ticks());
                release = tick;
                tick = add(phases, HandAction.IDLE, tick, TOSS_LINGER);
            }
            case CRUSHING -> {
                tick = add(phases, HandAction.HOLD, tick, holdPhase);
                release = tick;
                strikes = false;
            }
            case CLASH -> {
                tick = add(phases, HandAction.HOLD, tick, holdPhase);
                release = tick + CLASH_CONTACT;
                tick = add(phases, HandAction.CLASH, tick, HandAction.CLASH.ticks());
            }
            default -> throw new IllegalArgumentException("no script for " + type);
        }
        add(phases, HandAction.SINK, tick, HandAction.SINK.ticks());
        return new GraspScript(type, phases, contact, release, strikes, effect);
    }

    private static int add(List<Phase> phases, HandAction action, int start, int ticks) {
        if (ticks > 0) {
            phases.add(new Phase(action, start, ticks));
        }
        return start + Math.max(0, ticks);
    }

    /** How long the target is held, ticks. */
    public int controlTicks() {
        return releaseTick - contactTick;
    }

    /** How long the whole script runs, ticks: once it is over, the hands have sunk. */
    public int length() {
        return phases.isEmpty() ? 0 : phases.get(phases.size() - 1).end();
    }

    /** The phase at {@code tick} since the rise, or null once the script is over (or before it). */
    @Nullable
    public Phase phaseAt(int tick) {
        for (Phase phase : phases) {
            if (tick >= phase.start() && tick < phase.end()) {
                return phase;
            }
        }
        return null;
    }

    /** The first phase of an action, or null if the script has none. */
    @Nullable
    public Phase first(HandAction action) {
        for (Phase phase : phases) {
            if (phase.action() == action) {
                return phase;
            }
        }
        return null;
    }

    /** Whether the target is held at {@code tick} since the rise. */
    public boolean holding(int tick) {
        return tick >= contactTick && tick < releaseTick;
    }

    /**
     * How far the hand has risen over where it stood at {@code tick} since the rise, blocks: up by {@code lift}
     * through the lift, then, for a slam, down by {@code lift + slamDrop} through the slam (driving the target into
     * the ground); a raised hand comes back down to its stand as it sinks, a buried one stays buried.
     *
     * @param lift     how high a lift raises the hand, blocks
     * @param slamDrop how far below its stand the slam drives it, blocks
     */
    public double riseAt(double tick, double lift, double slamDrop) {
        double height = 0.0;
        for (Phase phase : phases) {
            if (tick < phase.start()) {
                break;
            }
            double share = Math.min(1.0, (tick - phase.start()) / Math.max(1, phase.ticks()));
            switch (phase.action()) {
                case LIFT -> height = lift * smooth(share);
                case SLAM -> height = lift - (lift + slamDrop) * share * share;
                case SINK -> height = height > 0.0 ? height * (1.0 - smooth(share)) : height;
                default -> {
                }
            }
        }
        return height;
    }

    /**
     * How far a clashing hand has swung towards the other one at {@code tick} since the rise, 0 to 1: out to 1
     * when the targets meet, back to 0 by the end of the clash; 0 outside it.
     */
    public double clashAt(double tick) {
        Phase clash = first(HandAction.CLASH);
        if (clash == null || tick < clash.start() || tick >= clash.end()) {
            return 0.0;
        }
        double into = tick - clash.start();
        if (into <= CLASH_CONTACT) {
            double share = into / CLASH_CONTACT;
            return share * share;
        }
        return 1.0 - smooth((into - CLASH_CONTACT) / Math.max(1, clash.ticks() - CLASH_CONTACT));
    }

    private static double smooth(double share) {
        double clamped = Math.max(0.0, Math.min(1.0, share));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
