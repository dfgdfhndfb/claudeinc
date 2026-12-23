package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.GateMode;
import com.example.bubblegun.ranger.core.SpecialGeometry;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Where Gate of a Thousand Bubbles opens its portals, when each one opens, and the order of its attack patterns:
 * the big version of the handcannon's Gate of Bubbles ({@code GateFormation}), with the same modes ({@link GateMode}).
 * Pure and deterministic: the server and every client build the same plan from the numbers of the cast's
 * {@link UltimateStage#CAST} stage (at = caster's eye, direction = target − eye, index = seed, a = pattern ticks,
 * b = charge ticks, c = large portals, d = small portals), so the portals' positions are never sent.
 *
 * <p>Portal manifestation: the large portals open first, one after another ({@link #LARGE_OPEN_GAP} apart), then the
 * small ones ({@link #SMALL_OPEN_GAP} apart), never all at once. Large portals alternate between an arc over the
 * caster and a ring high over the target area; two small ones in three join the caster's arcs, the third the area's
 * ring. Every portal faces the target. A portal is drawn opening from its {@link Portal#openTick()} and takes part
 * from its {@link Portal#readyTick()}.
 *
 * <p>Patterns follow once the large portals are ready: {@link Part#SINGLE} → {@link Part#BARRAGE} →
 * {@link Part#SPIRAL} → {@link Part#RAIN}, each {@code patternTicks} long, then {@link Part#CHARGE} (every portal
 * glows and the final volley's shots gather into formations in front of the large portals) and
 * {@link Part#JUDGMENT}, which starts with the synchronized release and lasts {@link #JUDGMENT_TICKS}.
 */
public final class ThousandGatePlan {

    /** The tick the first large portal starts to open. */
    public static final int FIRST_OPEN_TICK = 4;
    /** Ticks between two large portals starting to open. */
    public static final int LARGE_OPEN_GAP = 7;
    /** Ticks between two small portals starting to open. */
    public static final int SMALL_OPEN_GAP = 3;
    /** How long a portal's opening animation lasts, ticks; it fires only once open. */
    public static final int OPENING_TICKS = 12;
    /** How long the Judgment lasts from the release: the volley's flight and landing, ticks. */
    public static final int JUDGMENT_TICKS = 40;
    /** The most large portals a plan holds. */
    public static final int MAX_LARGE = 12;
    /** The most small portals a plan holds. */
    public static final int MAX_SMALL = 32;
    /** Large portals' radius: at least this, blocks, plus up to {@link #LARGE_RADIUS_SPREAD}. */
    public static final double LARGE_RADIUS = 2.3;
    public static final double LARGE_RADIUS_SPREAD = 0.6;
    /** Small portals' radius: at least this, blocks, plus up to {@link #SMALL_RADIUS_SPREAD}. */
    public static final double SMALL_RADIUS = 0.95;
    public static final double SMALL_RADIUS_SPREAD = 0.4;
    /** Portals aim at this height over the target point (a body's middle), blocks. */
    public static final double AIM_LIFT = 1.0;
    /** A formation's centre lies this far in front of its portal's membrane, beyond the portal's radius, blocks. */
    public static final double FORMATION_AHEAD = 1.6;
    /** Distance between neighbouring rings (and shots) of a formation, blocks. */
    public static final double FORMATION_SPACING = 0.9;
    /** How many differently drawn portal styles there are ({@link Portal#variant()}). */
    public static final int VARIANTS = 4;

    /** The caster's arc of large portals: behind the eyes, this wide and high (blocks). */
    private static final double CASTER_LARGE_BEHIND = 1.8;
    private static final double CASTER_LARGE_WIDTH = 4.4;
    private static final double CASTER_LARGE_HEIGHT = 3.2;
    private static final double CASTER_LARGE_LIFT = 1.4;
    /** The caster's arcs of small portals: further back, wider, two interleaved arcs. */
    private static final double CASTER_SMALL_BEHIND = 2.6;
    private static final double CASTER_SMALL_INNER = 5.4;
    private static final double CASTER_SMALL_OUTER = 6.4;
    private static final double CASTER_SMALL_LIFT = 1.0;
    private static final double CASTER_JITTER = 0.3;
    /** The area's rings: radius and height over the target of the large and small portals, blocks. */
    private static final double AREA_LARGE_RING = 6.5;
    private static final double AREA_LARGE_HEIGHT = 11.0;
    private static final double AREA_SMALL_RING = 9.5;
    private static final double AREA_SMALL_HEIGHT = 8.5;
    private static final double AREA_HEIGHT_SPREAD = 2.5;
    /** The golden angle, radians: spreads spiral shots evenly round their axis. */
    private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

    /** Where a portal hangs. */
    public enum Anchor {
        /** In the arcs over and behind the caster. */
        CASTER,
        /** In the rings high over the target area. */
        AREA
    }

    /** A part of the cast after the portals have manifested. */
    public enum Part {
        SINGLE(GateMode.SINGLE),
        BARRAGE(GateMode.BARRAGE),
        SPIRAL(GateMode.SPIRAL),
        RAIN(GateMode.RAIN),
        /** Every portal glows; the final volley gathers. */
        CHARGE(null),
        JUDGMENT(GateMode.JUDGMENT);

        @Nullable
        private final GateMode mode;

        Part(@Nullable GateMode mode) {
            this.mode = mode;
        }

        /** The gate mode this part plays ({@code GATE_PATTERN}'s index), or null for the charge. */
        @Nullable
        public GateMode mode() {
            return mode;
        }
    }

    /**
     * One portal.
     *
     * @param index    its place in {@link #portals()} (the order they open in)
     * @param centre   the middle of its membrane
     * @param facing   the way it fires, length 1
     * @param radius   its radius, blocks
     * @param large    whether it is one of the large ones
     * @param anchor   where it hangs
     * @param openTick cast tick it starts to open
     * @param variant  which of the {@link #VARIANTS} portal styles it is drawn in
     * @param spin     the way its rings turn: 1 or −1
     */
    public record Portal(int index, Point centre, Point facing, double radius, boolean large, Anchor anchor,
                         int openTick, int variant, int spin) {

        /** The tick it is fully open and may fire. */
        public int readyTick() {
            return openTick + OPENING_TICKS;
        }

        /** Whether it is open (or opening) at a tick. */
        public boolean visible(int tick) {
            return tick >= openTick;
        }

        /** Whether it is fully open at a tick. */
        public boolean ready(int tick) {
            return tick >= readyTick();
        }

        /** How far its opening has come at a (fractional) tick: 0 closed, 1 open, eased. */
        public double openShare(double tick) {
            double share = Math.max(0.0, Math.min(1.0, (tick - openTick) / OPENING_TICKS));
            return share * share * (3.0 - 2.0 * share);
        }
    }

    /**
     * One part of the timeline.
     *
     * @param part      which part
     * @param startTick the cast tick it starts
     * @param ticks     how long it lasts
     */
    public record Phase(Part part, int startTick, int ticks) {

        /** The first tick after it. */
        public int endTick() {
            return startTick + ticks;
        }

        /** Whether a tick falls in it. */
        public boolean contains(int tick) {
            return tick >= startTick && tick < endTick();
        }
    }

    private final Point eye;
    private final Point target;
    private final List<Portal> portals;
    private final List<Portal> largePortals;
    private final List<Phase> phases;

    private ThousandGatePlan(Point eye, Point target, List<Portal> portals, List<Phase> phases) {
        this.eye = eye;
        this.target = target;
        this.portals = Collections.unmodifiableList(portals);
        List<Portal> large = new ArrayList<>();
        for (Portal portal : portals) {
            if (portal.large()) {
                large.add(portal);
            }
        }
        this.largePortals = Collections.unmodifiableList(large);
        this.phases = Collections.unmodifiableList(phases);
    }

    /**
     * Plans a cast.
     *
     * @param seed         the cast's seed (the {@code CAST} stage's index)
     * @param eye          the caster's eyes when casting
     * @param yaw          the heading the caster's arcs face, degrees, the game's convention (use
     *                     {@link #yawToward} on eye and target so clients get the same)
     * @param target       the target point on the ground
     * @param patternTicks how long each of the four patterns lasts, ticks (at least 1)
     * @param chargeTicks  how long the charge lasts, ticks (at least 1)
     * @param large        large portals, 1 to {@link #MAX_LARGE}
     * @param small        small portals, 0 to {@link #MAX_SMALL}
     */
    public static ThousandGatePlan plan(int seed, Point eye, float yaw, Point target, int patternTicks,
                                        int chargeTicks, int large, int small) {
        Point safeEye = eye != null && eye.finite() ? eye : Point.ZERO;
        Point safeTarget = target != null && target.finite() ? target : safeEye;
        int patterns = Math.max(1, patternTicks);
        int charge = Math.max(1, chargeTicks);
        int largeCount = Math.max(1, Math.min(MAX_LARGE, large));
        int smallCount = Math.max(0, Math.min(MAX_SMALL, small));
        SpecialGeometry.Frame frame = SpecialGeometry.Frame.of(Float.isFinite(yaw) ? yaw : 0.0f, 0.0f);
        Point aim = safeTarget.add(new Point(0.0, AIM_LIFT, 0.0));
        double ringPhase = SpecialGeometry.noise(seed, 7) * Math.PI * 2.0;

        List<Portal> portals = new ArrayList<>(largeCount + smallCount);
        int casterLarge = (largeCount + 1) / 2;
        int areaLarge = largeCount - casterLarge;
        int casterLargePlaced = 0;
        int areaLargePlaced = 0;
        for (int index = 0; index < largeCount; index++) {
            boolean overCaster = index % 2 == 0;
            Point centre;
            if (overCaster) {
                double share = casterLarge == 1 ? 0.5 : (double) casterLargePlaced / (casterLarge - 1);
                double angle = Math.PI * (0.18 + 0.64 * share);
                centre = frame.at(safeEye, -CASTER_LARGE_BEHIND, Math.cos(angle) * CASTER_LARGE_WIDTH,
                        Math.sin(angle) * CASTER_LARGE_HEIGHT + CASTER_LARGE_LIFT);
                casterLargePlaced++;
            } else {
                double angle = ringPhase + Math.PI * 2.0 * areaLargePlaced / Math.max(1, areaLarge);
                double height = AREA_LARGE_HEIGHT + SpecialGeometry.noise(seed, 100 + index) * AREA_HEIGHT_SPREAD;
                centre = safeTarget.add(new Point(Math.cos(angle) * AREA_LARGE_RING, height,
                        Math.sin(angle) * AREA_LARGE_RING));
                areaLargePlaced++;
            }
            double radius = LARGE_RADIUS + SpecialGeometry.noise(seed, 200 + index) * LARGE_RADIUS_SPREAD;
            int open = FIRST_OPEN_TICK + index * LARGE_OPEN_GAP;
            portals.add(portal(seed, portals.size(), centre, aim, frame, radius, true,
                    overCaster ? Anchor.CASTER : Anchor.AREA, open));
        }

        int areaSmall = smallCount / 3;
        int casterSmall = smallCount - areaSmall;
        int casterSmallPlaced = 0;
        int areaSmallPlaced = 0;
        int firstSmallOpen = FIRST_OPEN_TICK + largeCount * LARGE_OPEN_GAP;
        for (int index = 0; index < smallCount; index++) {
            boolean overArea = index % 3 == 2;
            Point centre;
            if (!overArea) {
                double share = (casterSmallPlaced + 0.5) / casterSmall;
                double angle = Math.PI * (0.06 + 0.88 * share);
                boolean outer = casterSmallPlaced % 2 == 1;
                double reach = outer ? CASTER_SMALL_OUTER : CASTER_SMALL_INNER;
                double jitter = (SpecialGeometry.noise(seed, 300 + index) - 0.5) * 2.0 * CASTER_JITTER;
                centre = frame.at(safeEye, -CASTER_SMALL_BEHIND - (outer ? 0.4 : 0.0),
                        Math.cos(angle) * reach + jitter, Math.sin(angle) * reach * 0.7 + CASTER_SMALL_LIFT + jitter);
                casterSmallPlaced++;
            } else {
                double angle = ringPhase + Math.PI * 2.0 * (areaSmallPlaced + 0.5) / Math.max(1, areaSmall);
                double height = AREA_SMALL_HEIGHT + SpecialGeometry.noise(seed, 400 + index) * AREA_HEIGHT_SPREAD;
                centre = safeTarget.add(new Point(Math.cos(angle) * AREA_SMALL_RING, height,
                        Math.sin(angle) * AREA_SMALL_RING));
                areaSmallPlaced++;
            }
            double radius = SMALL_RADIUS + SpecialGeometry.noise(seed, 500 + index) * SMALL_RADIUS_SPREAD;
            int open = firstSmallOpen + index * SMALL_OPEN_GAP;
            portals.add(portal(seed, portals.size(), centre, aim, frame, radius, false,
                    overArea ? Anchor.AREA : Anchor.CASTER, open));
        }

        List<Phase> phases = new ArrayList<>(Part.values().length);
        int start = FIRST_OPEN_TICK + (largeCount - 1) * LARGE_OPEN_GAP + OPENING_TICKS;
        for (Part part : Part.values()) {
            int ticks = switch (part) {
                case CHARGE -> charge;
                case JUDGMENT -> JUDGMENT_TICKS;
                default -> patterns;
            };
            phases.add(new Phase(part, start, ticks));
            start += ticks;
        }
        return new ThousandGatePlan(safeEye, safeTarget, portals, phases);
    }

    private static Portal portal(int seed, int index, Point centre, Point aim, SpecialGeometry.Frame frame,
                                 double radius, boolean large, Anchor anchor, int openTick) {
        Point facing = aim.subtract(centre).normalized(frame.forward());
        int variant = Math.min(VARIANTS - 1, (int) Math.floor(SpecialGeometry.noise(seed, 600 + index) * VARIANTS));
        int spin = SpecialGeometry.noise(seed, 700 + index) < 0.5 ? -1 : 1;
        return new Portal(index, centre, facing, radius, large, anchor, openTick, variant, spin);
    }

    /**
     * The heading from the caster's eye to the target, degrees in the game's yaw convention (0 faces +z, 90 faces
     * −x); 0 if the target is straight above or below.
     */
    public static float yawToward(Point eye, Point target) {
        double dx = target.x() - eye.x();
        double dz = target.z() - eye.z();
        if (dx * dx + dz * dz < 1.0e-12 || !Double.isFinite(dx + dz)) {
            return 0.0f;
        }
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** The caster's eyes the plan was made from. */
    public Point eye() {
        return eye;
    }

    /** The target point. */
    public Point target() {
        return target;
    }

    /** The point portals aim at: the target, lifted to a body's middle. */
    public Point aim() {
        return target.add(new Point(0.0, AIM_LIFT, 0.0));
    }

    /** Every portal, in the order they open: the large ones first. */
    public List<Portal> portals() {
        return portals;
    }

    /** The large portals, in the order they open; each holds one formation of the final volley. */
    public List<Portal> largePortals() {
        return largePortals;
    }

    /** The parts of the timeline, in order. */
    public List<Phase> phases() {
        return phases;
    }

    /** The phase of a part. */
    public Phase phase(Part part) {
        return phases.get(part.ordinal());
    }

    /** The phase a tick falls in, or null before the first pattern and after the Judgment. */
    @Nullable
    public Phase phaseAt(int tick) {
        for (Phase phase : phases) {
            if (phase.contains(tick)) {
                return phase;
            }
        }
        return null;
    }

    /** The tick the first pattern begins (the portals' manifestation is over; nothing can be called off after). */
    public int firstPatternTick() {
        return phases.get(0).startTick();
    }

    /** The tick the charge begins. */
    public int chargeTick() {
        return phase(Part.CHARGE).startTick();
    }

    /** The tick of the synchronized release. */
    public int judgmentTick() {
        return phase(Part.JUDGMENT).startTick();
    }

    /** The tick the Judgment's window closes. */
    public int endTick() {
        return phase(Part.JUDGMENT).endTick();
    }

    /** The tick the last portal starts to open. */
    public int lastOpenTick() {
        int last = 0;
        for (Portal portal : portals) {
            last = Math.max(last, portal.openTick());
        }
        return last;
    }

    /** The portals fully open at a tick, optionally only those of one anchor (null: all). */
    public List<Portal> readyPortals(int tick, @Nullable Anchor anchor) {
        List<Portal> ready = new ArrayList<>();
        for (Portal portal : portals) {
            if (portal.ready(tick) && (anchor == null || portal.anchor() == anchor)) {
                ready.add(portal);
            }
        }
        return ready;
    }

    /** How many formations the final volley gathers into: one per large portal. */
    public int formations() {
        return largePortals.size();
    }

    /** The middle of a formation: in front of its large portal. */
    public Point formationCentre(int formation) {
        Portal portal = largePortals.get(Math.floorMod(formation, largePortals.size()));
        return portal.centre().add(portal.facing().scale(portal.radius() + FORMATION_AHEAD));
    }

    /**
     * Where one shot of a formation is held: slot 0 in the middle, then hexagonal rings ({@code 6k} slots on ring
     * {@code k}) round it, in the plane the portal faces.
     */
    public Point formationSlot(int formation, int slot) {
        Portal portal = largePortals.get(Math.floorMod(formation, largePortals.size()));
        Point centre = formationCentre(formation);
        int index = Math.max(0, slot);
        if (index == 0) {
            return centre;
        }
        int ring = ringOf(index);
        int first = 1 + 3 * ring * (ring - 1);
        int place = index - first;
        double angle = Math.PI * 2.0 * place / (6.0 * ring) + ring * 0.5;
        Point[] plane = plane(portal.facing());
        double reach = ring * FORMATION_SPACING;
        return centre.add(plane[0].scale(Math.cos(angle) * reach)).add(plane[1].scale(Math.sin(angle) * reach));
    }

    /** How many slots a formation has within {@code rings} rings round its middle. */
    public static int slotsWithin(int rings) {
        int clamped = Math.max(0, rings);
        return 1 + 3 * clamped * (clamped + 1);
    }

    /** The ring a slot (above 0) lies on. */
    private static int ringOf(int slot) {
        int ring = 1;
        while (slotsWithin(ring) <= slot) {
            ring++;
        }
        return ring;
    }

    /**
     * The starting direction of one shot of the spiral pattern: tipped {@code offsetDegrees} off {@code forward},
     * round it by the golden angle per shot, so successive shots leave on a turning cone and curl back in.
     *
     * @param forward       the direction at the target, need not be normalised
     * @param shot          the shot's number in the pattern
     * @param offsetDegrees how far off the axis it starts, degrees
     * @param turn          the way the spiral turns: 1 or −1
     * @return a direction of length 1
     */
    public static Point spiralDirection(Point forward, int shot, double offsetDegrees, int turn) {
        Point axis = forward.normalized(new Point(0.0, 0.0, 1.0));
        Point[] plane = plane(axis);
        double phase = shot * GOLDEN_ANGLE * (turn < 0 ? -1.0 : 1.0);
        double tip = Math.toRadians(offsetDegrees);
        Point side = plane[0].scale(Math.cos(phase)).add(plane[1].scale(Math.sin(phase)));
        return axis.scale(Math.cos(tip)).add(side.scale(Math.sin(tip))).normalized(axis);
    }

    /** Two directions of length 1 across {@code axis}, at right angles to it and to each other. */
    private static Point[] plane(Point axis) {
        Point up = Math.abs(axis.y()) > 0.95 ? new Point(1.0, 0.0, 0.0) : new Point(0.0, 1.0, 0.0);
        Point side = cross(axis, up).normalized(new Point(1.0, 0.0, 0.0));
        Point lift = cross(side, axis).normalized(new Point(0.0, 1.0, 0.0));
        return new Point[]{side, lift};
    }

    private static Point cross(Point a, Point b) {
        return new Point(a.y() * b.z() - a.z() * b.y(), a.z() * b.x() - a.x() * b.z(), a.x() * b.y() - a.y() * b.x());
    }
}
