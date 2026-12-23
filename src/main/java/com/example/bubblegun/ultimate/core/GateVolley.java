package com.example.bubblegun.ultimate.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * How many shots Gate of a Thousand Bubbles looses, when, and whether it may loose another now: the cast's whole
 * budget ({@code gate.maxShots}) is shared out between the four patterns and the Judgment, each pattern's shots are
 * spread evenly over its time, and a {@link Load} keeps the shots in flight (split children included) under
 * {@code gate.maxActiveShots}.
 */
public final class GateVolley {

    /** The share of the cast's shots kept for the Judgment. */
    public static final double JUDGMENT_SHARE = 0.25;
    /** A formation holds its shots within this many rings round its middle. */
    public static final int FORMATION_RINGS = 3;
    /**
     * How the four patterns share the rest (SINGLE, BARRAGE, SPIRAL, RAIN): the barrage is the densest, the single
     * target the sparsest (its lances and homing bubbles count for more).
     */
    private static final double[] PATTERN_WEIGHTS = {0.8, 1.4, 0.9, 0.9};

    private GateVolley() {
    }

    /**
     * How many shots the Judgment gathers: its share of the cast's budget, no more than may fly at once and no more
     * than the formations hold.
     */
    public static int judgmentShots(int maxShots, int maxActive, int formations) {
        if (maxShots <= 0 || maxActive <= 0 || formations <= 0) {
            return 0;
        }
        int share = (int) Math.round(maxShots * JUDGMENT_SHARE);
        int room = formations * ThousandGatePlan.slotsWithin(FORMATION_RINGS);
        return Math.max(1, Math.min(share, Math.min(maxActive, room)));
    }

    /**
     * How many shots each pattern looses (SINGLE, BARRAGE, SPIRAL, RAIN), together the budget left after the
     * Judgment; what rounding leaves over goes to the barrage.
     */
    public static int[] patternShots(int maxShots, int judgmentShots) {
        int left = Math.max(0, maxShots - Math.max(0, judgmentShots));
        double total = 0.0;
        for (double weight : PATTERN_WEIGHTS) {
            total += weight;
        }
        int[] shots = new int[PATTERN_WEIGHTS.length];
        int given = 0;
        for (int index = 0; index < shots.length; index++) {
            shots[index] = (int) Math.floor(left * PATTERN_WEIGHTS[index] / total);
            given += shots[index];
        }
        shots[1] += left - given;
        return shots;
    }

    /**
     * When each of {@code shots} shots goes in a window of {@code ticks}: ticks from the window's start, spread
     * evenly, in order, every one within the window (several share a tick when there are more shots than ticks).
     */
    public static int[] timings(int shots, int ticks) {
        int count = Math.max(0, shots);
        int window = Math.max(1, ticks);
        int[] offsets = new int[count];
        for (int index = 0; index < count; index++) {
            offsets[index] = (int) ((long) index * window / count);
        }
        return offsets;
    }

    /**
     * The cast's shots in flight against its limits. Each live shot weighs one plus the projectiles it may still
     * split into; once a shot that splits is gone, its children are counted for a while longer
     * ({@link #reserve}), since they fly on by themselves. Not thread-safe: it lives on the server thread.
     */
    public static final class Load {

        private record Reservation(int count, int untilTick) {
        }

        private final int maxActive;
        private final int maxTotal;
        private final List<Reservation> reservations = new ArrayList<>();
        private int fired;

        /**
         * @param maxActive the most projectiles in flight at once (at least 1)
         * @param maxTotal  the most shots the cast looses (0 or more)
         */
        public Load(int maxActive, int maxTotal) {
            this.maxActive = Math.max(1, maxActive);
            this.maxTotal = Math.max(0, maxTotal);
        }

        /**
         * Whether one more shot of {@code weight} may go now. A shot heavier than the whole limit may still go
         * when nothing else is flying, so a tight limit slows the cast down but never stops it.
         *
         * @param tick       the cast's tick
         * @param liveWeight what the cast's live shots weigh together
         * @param weight     what the new shot weighs (1 plus its children)
         */
        public boolean mayFire(int tick, int liveWeight, int weight) {
            if (fired >= maxTotal) {
                return false;
            }
            int load = Math.max(0, liveWeight) + reserved(tick);
            return load + Math.min(Math.max(1, weight), maxActive) <= maxActive;
        }

        /** Counts a shot as loosed. */
        public void fired() {
            fired++;
        }

        /** Keeps {@code count} split children counted until {@code untilTick} (a split shot is gone). */
        public void reserve(int count, int untilTick) {
            if (count > 0) {
                reservations.add(new Reservation(count, untilTick));
            }
        }

        /** How many split children are still counted at a tick (and forgets the ones whose time is up). */
        public int reserved(int tick) {
            int total = 0;
            Iterator<Reservation> iterator = reservations.iterator();
            while (iterator.hasNext()) {
                Reservation reservation = iterator.next();
                if (reservation.untilTick() <= tick) {
                    iterator.remove();
                } else {
                    total += reservation.count();
                }
            }
            return total;
        }

        /** How many shots have been loosed. */
        public int firedCount() {
            return fired;
        }

        /** How many shots may still be loosed. */
        public int left() {
            return maxTotal - fired;
        }
    }
}
