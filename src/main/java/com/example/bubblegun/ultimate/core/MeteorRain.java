package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.SpecialGeometry;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Plans one wave of Heaven's Drop's meteors: how many of each size, where each lands, when it appears and when it
 * lands. Meteors are plain records, never entities: the server sends a wave's records to clients in one plan
 * payload and strikes at each impact tick itself.
 *
 * <p>Density is kept in hand: waves swell from {@link #FIRST_WAVE_SHARE} to {@link #LAST_WAVE_SHARE} of the
 * configured counts; their meteors appear evenly over {@link #SPAWN_SHARE} of the wave's window; no more than
 * {@link #MAX_IMPACTS_PER_TICK} land on one tick; and random landing points keep apart from one another. Large
 * meteors join from the second wave and special ones from the third (sooner if there are fewer waves). Part of each
 * size is aimed at foes' positions as the wave is planned, the rest falls anywhere in the area; a large meteor's
 * shadow shows at least the warning time before it lands, so it can be dodged. Every special meteor is followed by
 * {@link #MIN_FOLLOW_UPS} or more small strikes nearby (a chain reaction), aimed at foes near it when there are any.
 */
public final class MeteorRain {

    /** How far the first and the last wave go of the configured counts. */
    public static final double FIRST_WAVE_SHARE = 0.75;
    public static final double LAST_WAVE_SHARE = 1.25;
    /** A wave's meteors appear within this share of its window. */
    public static final double SPAWN_SHARE = 0.75;
    /** No more meteors land on one tick than this (more are held back a tick). */
    public static final int MAX_IMPACTS_PER_TICK = 3;
    /** How long each size takes from appearing to landing, ticks (a large one at least the warning time). */
    public static final int SMALL_FALL_TICKS = 14;
    public static final int MEDIUM_FALL_TICKS = 22;
    public static final int LARGE_FALL_TICKS = 34;
    public static final int SPECIAL_FALL_TICKS = 26;
    /** The share of each size aimed at foes (small, medium, large, special). */
    private static final double[] FOE_SHARE = {0.25, 0.4, 0.6, 0.5};
    /** How far a meteor aimed at a foe may land off it, blocks. */
    public static final double FOE_JITTER = 0.8;
    /** Random landing points try to keep this share of their radii's sum apart. */
    public static final double SPACING_SHARE = 0.8;
    private static final int SPACING_TRIES = 8;
    /** A special meteor's follow-ups: 2 or 3 small strikes, their radius share, how far they land. */
    public static final int MIN_FOLLOW_UPS = 2;
    public static final double FOLLOW_UP_RADIUS_SHARE = 0.6;
    public static final double FOLLOW_UP_MIN_REACH = 2.5;
    public static final double FOLLOW_UP_MAX_REACH = 4.5;
    /** Foes this close to a special meteor's landing draw its follow-ups, blocks. */
    public static final double CHAIN_RANGE = 6.0;
    /** A follow-up falls this long after its special meteor lands, plus a little more for each. */
    public static final int FOLLOW_UP_FALL_TICKS = 8;
    public static final int FOLLOW_UP_STAGGER_TICKS = 3;
    /** How many drawing variants a meteor may have. */
    public static final int VARIANTS = 4;

    /** A meteor's size class (its ordinal is the plan record's size field). */
    public enum Size {
        /** Fast and many; never breaks blocks. */
        SMALL,
        /** Slower; a local blast. */
        MEDIUM,
        /** Rare and strong: a shock wave and a push; dodgeable. */
        LARGE,
        /** A rainbow core: a chain reaction of follow-up strikes and a hazard zone. */
        SPECIAL
    }

    /**
     * One meteor.
     *
     * @param x          where it lands, east-west
     * @param z          where it lands, north-south
     * @param size       its size class
     * @param spawnTick  the cast tick its core and mark appear
     * @param impactTick the cast tick it lands
     * @param radius     how far its blast reaches, blocks
     * @param variant    which drawing variant, 0 to {@link #VARIANTS} − 1
     * @param followUp   whether it is a special meteor's follow-up strike
     * @param atFoe      whether it was aimed at a foe
     */
    public record Meteor(double x, double z, Size size, int spawnTick, int impactTick, double radius, int variant,
                         boolean followUp, boolean atFoe) {
    }

    /**
     * What a wave is made of.
     *
     * @param small              small meteors per wave (before the wave's swell)
     * @param medium             medium meteors per wave
     * @param large              large meteors per wave
     * @param special            special meteors per wave
     * @param smallRadius        their radii, blocks
     * @param mediumRadius       .
     * @param largeRadius        .
     * @param specialRadius      .
     * @param largeWarningTicks  the least time a large meteor's mark shows before it lands, ticks
     * @param areaRadius         the area's radius, blocks
     * @param maxMeteors         the most meteors one wave may hold (what fits in one plan payload)
     */
    public record Settings(int small, int medium, int large, int special, double smallRadius, double mediumRadius,
                           double largeRadius, double specialRadius, int largeWarningTicks, double areaRadius,
                           int maxMeteors) {
    }

    private MeteorRain() {
    }

    /** How many meteors of a configured count wave {@code wave} of {@code waves} holds. */
    public static int count(int base, int wave, int waves) {
        if (base <= 0) {
            return 0;
        }
        double share = waves <= 1 ? 1.0
                : FIRST_WAVE_SHARE + (LAST_WAVE_SHARE - FIRST_WAVE_SHARE) * Math.max(0, Math.min(waves - 1, wave))
                / (waves - 1);
        return Math.max(1, (int) Math.round(base * share));
    }

    /** The first wave large meteors fall in. */
    public static int firstLargeWave(int waves) {
        return Math.min(1, Math.max(0, waves - 1));
    }

    /** The first wave special meteors fall in. */
    public static int firstSpecialWave(int waves) {
        return Math.min(2, Math.max(0, waves - 1));
    }

    /** How long a size takes from appearing to landing, ticks. */
    public static int fallTicks(Size size, int largeWarningTicks) {
        return switch (size) {
            case SMALL -> SMALL_FALL_TICKS;
            case MEDIUM -> MEDIUM_FALL_TICKS;
            case LARGE -> Math.max(LARGE_FALL_TICKS, largeWarningTicks);
            case SPECIAL -> SPECIAL_FALL_TICKS;
        };
    }

    /**
     * Plans a wave.
     *
     * @param seed      the cast's seed
     * @param wave      the wave, from 0
     * @param waves     how many waves there are
     * @param startTick the cast tick the wave starts
     * @param window    ticks until the next wave
     * @param centre    the area's centre (only x and z count)
     * @param foes      where the foes in the area stand now (only x and z count)
     * @param settings  what the wave is made of
     * @return its meteors, in the order they land
     */
    public static List<Meteor> wave(long seed, int wave, int waves, int startTick, int window, Point centre,
                                    List<Point> foes, Settings settings) {
        Planner planner = new Planner(seed, wave, centre, foes, settings);
        int[] counts = {
                count(settings.small(), wave, waves),
                count(settings.medium(), wave, waves),
                wave >= firstLargeWave(waves) ? count(settings.large(), wave, waves) : 0,
                wave >= firstSpecialWave(waves) ? count(settings.special(), wave, waves) : 0,
        };
        double[] radii = {settings.smallRadius(), settings.mediumRadius(), settings.largeRadius(),
                settings.specialRadius()};
        List<Size> order = new ArrayList<>();
        for (Size size : Size.values()) {
            for (int index = 0; index < counts[size.ordinal()]; index++) {
                order.add(size);
            }
        }
        // Shuffle (steadily) so sizes mix through the wave; large ones then move to the front, so their long
        // fall still lands within reach of the wave.
        for (int index = order.size() - 1; index > 0; index--) {
            int swap = (int) Math.floor(planner.next() * (index + 1));
            Size held = order.get(index);
            order.set(index, order.get(swap));
            order.set(swap, held);
        }
        order.sort(Comparator.comparingInt(size -> size == Size.LARGE ? 0 : 1));

        int spawnWindow = Math.max(1, (int) Math.round(Math.max(1, window) * SPAWN_SHARE));
        int total = order.size();
        int[] aimedAtFoes = new int[Size.values().length];
        List<Meteor> meteors = new ArrayList<>();
        for (int index = 0; index < total && meteors.size() < settings.maxMeteors(); index++) {
            Size size = order.get(index);
            int ordinal = size.ordinal();
            int spawn = startTick + (int) ((long) index * spawnWindow / Math.max(1, total));
            int impact = planner.land(spawn + fallTicks(size, settings.largeWarningTicks()));
            boolean atFoe = !foes.isEmpty()
                    && aimedAtFoes[ordinal] < Math.round(counts[ordinal] * FOE_SHARE[ordinal]);
            Point spot = atFoe ? planner.nearFoe() : planner.anywhere(radii[ordinal]);
            if (atFoe) {
                aimedAtFoes[ordinal]++;
            }
            Meteor meteor = new Meteor(spot.x(), spot.z(), size, spawn, impact, radii[ordinal], planner.variant(),
                    false, atFoe);
            meteors.add(meteor);
            planner.taken(spot, radii[ordinal]);
            if (size == Size.SPECIAL) {
                planner.followUps(meteor, meteors);
            }
        }
        meteors.sort(Comparator.comparingInt(Meteor::impactTick));
        return meteors;
    }

    /** The wave's steady randomness, its landing spots and its landing ticks. */
    private static final class Planner {

        private record Spot(Point at, double radius) {
        }

        private final long seed;
        private final Point centre;
        private final List<Point> foes;
        private final Settings settings;
        private final List<Spot> spots = new ArrayList<>();
        private final Map<Integer, Integer> impactsAt = new HashMap<>();
        private int draw;
        /** The foe the next foe-aimed meteor goes to (counting on round the list); −1 until the first is drawn. */
        private int nextFoe = -1;

        Planner(long seed, int wave, Point centre, List<Point> foes, Settings settings) {
            this.seed = seed ^ (0x5DEECE66DL * (wave + 1));
            this.centre = centre;
            this.foes = foes;
            this.settings = settings;
        }

        double next() {
            return SpecialGeometry.noise(seed, draw++);
        }

        int variant() {
            return Math.min(VARIANTS - 1, (int) Math.floor(next() * VARIANTS));
        }

        /** The first tick from {@code wanted} on with room for one more landing; takes it. */
        int land(int wanted) {
            int tick = wanted;
            while (impactsAt.getOrDefault(tick, 0) >= MAX_IMPACTS_PER_TICK) {
                tick++;
            }
            impactsAt.merge(tick, 1, Integer::sum);
            return tick;
        }

        /** Next to one of the foes, taking them in turn from a steady starting one. */
        Point nearFoe() {
            if (nextFoe < 0) {
                nextFoe = (int) Math.floor(next() * foes.size());
            }
            Point foe = foes.get(Math.floorMod(nextFoe++, foes.size()));
            return jitter(foe, FOE_JITTER);
        }

        /** A point anywhere in the area, kept apart from the spots already taken as far as a few tries allow. */
        Point anywhere(double radius) {
            Point best = null;
            double bestGap = Double.NEGATIVE_INFINITY;
            for (int attempt = 0; attempt < SPACING_TRIES; attempt++) {
                double angle = next() * Math.PI * 2.0;
                double reach = Math.sqrt(next()) * settings.areaRadius();
                Point candidate = new Point(centre.x() + Math.cos(angle) * reach, centre.y(),
                        centre.z() + Math.sin(angle) * reach);
                double gap = gap(candidate, radius);
                if (gap >= 0.0) {
                    return candidate;
                }
                if (gap > bestGap) {
                    bestGap = gap;
                    best = candidate;
                }
            }
            return best == null ? centre : best;
        }

        /** How much room a spot leaves to the nearest taken one beyond the spacing wanted (below 0: too close). */
        private double gap(Point candidate, double radius) {
            double least = Double.POSITIVE_INFINITY;
            for (Spot spot : spots) {
                double distance = Math.hypot(candidate.x() - spot.at().x(), candidate.z() - spot.at().z());
                least = Math.min(least, distance - (radius + spot.radius()) * SPACING_SHARE);
            }
            return least;
        }

        void taken(Point spot, double radius) {
            spots.add(new Spot(spot, radius));
        }

        /** A special meteor's follow-up strikes: at foes near its landing first, then round it. */
        void followUps(Meteor special, List<Meteor> meteors) {
            int count = MIN_FOLLOW_UPS + (next() < 0.5 ? 1 : 0);
            Point landing = new Point(special.x(), centre.y(), special.z());
            List<Point> near = new ArrayList<>();
            for (Point foe : foes) {
                if (Math.hypot(foe.x() - landing.x(), foe.z() - landing.z()) <= CHAIN_RANGE) {
                    near.add(foe);
                }
            }
            double radius = settings.specialRadius() * FOLLOW_UP_RADIUS_SHARE;
            for (int index = 0; index < count && meteors.size() < settings.maxMeteors(); index++) {
                Point spot;
                boolean atFoe = index < near.size();
                if (atFoe) {
                    spot = jitter(near.get(index), FOE_JITTER * 0.5);
                } else {
                    double angle = next() * Math.PI * 2.0;
                    double reach = FOLLOW_UP_MIN_REACH + next() * (FOLLOW_UP_MAX_REACH - FOLLOW_UP_MIN_REACH);
                    spot = new Point(landing.x() + Math.cos(angle) * reach, centre.y(),
                            landing.z() + Math.sin(angle) * reach);
                }
                int impact = land(special.impactTick() + FOLLOW_UP_FALL_TICKS + index * FOLLOW_UP_STAGGER_TICKS);
                meteors.add(new Meteor(spot.x(), spot.z(), Size.SMALL, special.impactTick(), impact, radius,
                        variant(), true, atFoe));
            }
        }

        private Point jitter(Point at, double most) {
            double angle = next() * Math.PI * 2.0;
            double reach = next() * most;
            return new Point(at.x() + Math.cos(angle) * reach, centre.y(), at.z() + Math.sin(angle) * reach);
        }
    }
}
