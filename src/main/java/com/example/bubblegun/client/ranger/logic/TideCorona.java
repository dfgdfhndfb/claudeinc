package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.client.vfx.SpecialShapes;
import org.jetbrains.annotations.Nullable;

/**
 * The Divine Tidebreaker's water flame: while its string is drawn, tongues of water lick out of the nocked spear in
 * every direction and curl upwards like fire, drops and spray arc away and fall, streams of water spiral round the
 * shaft, foam and small bubbles boil at its head. It grows with the draw from a few wisps to a roaring corona, bursts
 * in a splash ring and a shock of drops when the draw is full, rages on while it is held, is swept forward with the
 * spear on release and collapses dripping on a cancel.
 *
 * <p>Pure: a holder's {@link State} is advanced with its draw, and {@link #draw} writes the corona of one frame into
 * an effects {@link FxGeometry.Writer} as a function of the state, the spear's place, the camera, the quality and a
 * clock. Nothing is kept between frames but the state, so a draw held for minutes costs the same every frame, and
 * the number of pieces is bounded by the quality's {@link Budget}.
 */
public final class TideCorona {

    /** A draw at or above this counts as full. */
    public static final float FULL_DRAW = 0.999f;
    /** How long the full-draw splash ring and shock of drops last, seconds. */
    public static final float FLARE_SECONDS = 0.55f;
    /** How long the corona takes to be swept away with the spear after the release, seconds. */
    public static final float RELEASE_SECONDS = 0.22f;
    /** How long the corona takes to collapse and drip after a cancelled draw, seconds. */
    public static final float CANCEL_SECONDS = 0.6f;
    /** The corona's strength the moment a draw starts (so the first wisps show at once). */
    public static final float START_INTENSITY = 0.08f;
    /** The longest a tongue reaches from the spear at full draw, blocks (before the flare's surge). */
    public static final float MAX_TONGUE = 1.35f;
    /** How much longer tongues reach while the full-draw flare surges. */
    public static final float FLARE_SURGE = 0.35f;
    /**
     * Gravity on drops, blocks per second squared: stronger than the world's, so every drop's short arc turns and
     * falls within its flight (they are spray, not thrown stones).
     */
    public static final float GRAVITY = 14.0f;
    /**
     * How fast the corona is carried forward with a loosed spear, blocks per second: a short splash streaking after
     * it (about a block over the release), not a cloud following it out.
     */
    public static final float SWEEP_SPEED = 5.0f;
    /** In the holder's own view the full-draw flare is this much of its size, so aiming stays possible. */
    public static final float FIRST_PERSON_FLARE = 0.4f;
    /** The brightest the white heart at the spear's head may be (alpha), so the corona reads as water. */
    public static final float MAX_HEART = 0.35f;
    /** Glow strength of the bright parts (bloom). */
    public static final float GLOW = 1.8f;
    /** In the holder's own first-person view, how much shorter a tongue licking straight at the lens is. */
    public static final float FACING_SHRINK = 0.85f;

    private static final double TURN = Math.PI * 2.0;
    /** Curvature that bends a tongue upwards towards its tip, like a flame (share of its length). */
    private static final double CURL = 0.4;
    /** How much every tongue leans upwards from straight out, like a flame (the curl bends its tip further). */
    private static final double TONGUE_LIFT = 0.15;
    /** How far a tongue sways sideways at its tip, share of its length. */
    private static final double SWAY = 0.14;
    /** A drop's streak covers this much of its flight, seconds (its motion blur). */
    private static final float STREAK = 0.035f;
    /** Where along the spear (0 nock, 1 head) the corona is rooted, and how far past the head it reaches. */
    private static final double ROOT_FROM = 0.3;
    private static final double ROOT_TO = 1.12;
    /** Where along the spear the spiral streams start in the holder's own view (0 nock, 1 head). */
    private static final double FIRST_PERSON_SPIRAL_FROM = 0.45;
    /** Turns of a spiral stream round the shaft over its length. */
    private static final double SPIRAL_TURNS = 1.6;
    /** How fast the spiral streams turn, radians per second. */
    private static final double SPIRAL_SPEED = 9.0;
    /** Drops flung by the full-draw flare (scaled by the budget's share of drops). */
    private static final int FLARE_DROPS = 24;

    private TideCorona() {
    }

    /** Where a holder's corona is in its life. */
    public enum Phase {
        /** Nothing drawn. */
        IDLE,
        /** The string is being drawn. */
        DRAWING,
        /** The draw is full and held. */
        FULL,
        /** The spear was loosed: the corona is swept away. */
        RELEASED,
        /** The draw was given up: the corona collapses and drips. */
        CANCELLED
    }

    /**
     * How many pieces the corona may use at a quality.
     *
     * @param tongues     water tongues at full strength
     * @param points      points along each tongue (at least 2)
     * @param drops       flung drops at full strength
     * @param arms        spiral streams round the shaft
     * @param armPoints   points along each spiral (at least 2)
     * @param bubbles     small soap bubbles boiling at the head
     * @param puffs       foam puffs at the head
     * @param sheen       whether tongues get a rainbow soap edge
     */
    public record Budget(int tongues, int points, int drops, int arms, int armPoints, int bubbles, int puffs,
                         boolean sheen) {

        /** The budget of a quality setting. */
        public static Budget of(FxQuality quality) {
            return switch (quality) {
                case LOW -> new Budget(8, 4, 10, 2, 14, 0, 2, false);
                case MEDIUM -> new Budget(14, 5, 20, 2, 18, 3, 4, false);
                case HIGH -> new Budget(22, 5, 34, 3, 22, 6, 6, true);
                case ULTRA -> new Budget(30, 6, 48, 3, 26, 9, 8, true);
            };
        }

        /**
         * This budget cut to a share (a far-away holder), never below what keeps the corona readable.
         *
         * @param share 0..1
         */
        public Budget scaled(float share) {
            float keep = Float.isFinite(share) ? Math.max(0.0f, Math.min(1.0f, share)) : 1.0f;
            return new Budget(Math.max(4, Math.round(tongues * keep)), Math.max(3, Math.round(points * keep)),
                    Math.max(4, Math.round(drops * keep)), Math.max(1, Math.round(arms * keep)),
                    Math.max(6, Math.round(armPoints * keep)), Math.round(bubbles * keep),
                    Math.max(1, Math.round(puffs * keep)), sheen && keep >= 1.0f);
        }

        /** The most ribbon segments a frame of the corona can write with this budget. */
        public int maxSegments() {
            int perTongue = (points - 1) * (sheen ? 3 : 2);
            int flare = SpecialShapes.RING_SEGMENTS * 2 + FLARE_DROPS * 2;
            return tongues * perTongue + drops * 2 + arms * (armPoints - 1) + flare;
        }
    }

    /**
     * One holder's corona between frames. Advance it with the holder's draw every frame.
     */
    public static final class State {
        private Phase phase = Phase.IDLE;
        private float draw;
        private float sinceFull = -1.0f;
        private float sinceEnd;
        private float endIntensity;
        private int round;

        /** Where the corona is in its life. */
        public Phase phase() {
            return phase;
        }

        /** The last draw it was given, 0..1. */
        public float draw() {
            return draw;
        }

        /** Seconds since the draw became full, or -1 if it is not (or no longer) full. */
        public float sinceFull() {
            return sinceFull;
        }

        /** Seconds since the draw ended (a release or a cancel), 0 while drawing. */
        public float sinceEnd() {
            return sinceEnd;
        }

        /** Which draw this is: a new draw changes the pattern of tongues and drops. */
        public int round() {
            return round;
        }

        /** Whether there is anything to draw. */
        public boolean active() {
            return phase != Phase.IDLE;
        }

        /**
         * Moves the corona on.
         *
         * @param newDraw  the holder's draw now, 0..1 (0: not drawing)
         * @param released whether the draw just ended with a shot (else an end is a cancel)
         * @param seconds  time since the last advance, seconds
         */
        public void advance(float newDraw, boolean released, float seconds) {
            float step = Float.isFinite(seconds) ? Math.max(0.0f, Math.min(0.25f, seconds)) : 0.0f;
            float drawn = Float.isFinite(newDraw) ? Math.max(0.0f, Math.min(1.0f, newDraw)) : 0.0f;
            boolean drawing = drawn > 0.0f;
            switch (phase) {
                case IDLE, RELEASED, CANCELLED -> {
                    if (drawing) {
                        phase = drawn >= FULL_DRAW ? Phase.FULL : Phase.DRAWING;
                        sinceFull = phase == Phase.FULL ? 0.0f : -1.0f;
                        sinceEnd = 0.0f;
                        round++;
                    } else if (phase != Phase.IDLE) {
                        sinceEnd += step;
                        float length = phase == Phase.RELEASED ? RELEASE_SECONDS : CANCEL_SECONDS;
                        if (sinceEnd >= length) {
                            phase = Phase.IDLE;
                            sinceFull = -1.0f;
                        }
                    }
                }
                case DRAWING, FULL -> {
                    if (!drawing) {
                        endIntensity = intensity();
                        phase = released ? Phase.RELEASED : Phase.CANCELLED;
                        sinceEnd = 0.0f;
                    } else if (phase == Phase.DRAWING && drawn >= FULL_DRAW) {
                        phase = Phase.FULL;
                        sinceFull = 0.0f;
                    } else if (phase == Phase.FULL) {
                        if (drawn < FULL_DRAW) {
                            phase = Phase.DRAWING;
                            sinceFull = -1.0f;
                        } else {
                            sinceFull += step;
                        }
                    }
                }
            }
            draw = drawn;
        }

        /** How strong the corona is now, 0..1 (a little more while the full-draw flare surges). */
        public float intensity() {
            return switch (phase) {
                case IDLE -> 0.0f;
                case DRAWING -> strength(draw);
                case FULL -> 1.0f + FLARE_SURGE * flareSurge(sinceFull);
                case RELEASED -> endIntensity * squareFade(sinceEnd / RELEASE_SECONDS);
                case CANCELLED -> endIntensity * Math.max(0.0f, 1.0f - sinceEnd / CANCEL_SECONDS);
            };
        }

        /** How far the full-draw flare is, 0..1, or -1 when it is not showing (it shows only while held full). */
        public float flare() {
            if (phase != Phase.FULL || sinceFull < 0.0f || sinceFull >= FLARE_SECONDS) {
                return -1.0f;
            }
            return sinceFull / FLARE_SECONDS;
        }

        /** Forgets everything (the holder is gone). */
        public void reset() {
            phase = Phase.IDLE;
            draw = 0.0f;
            sinceFull = -1.0f;
            sinceEnd = 0.0f;
            endIntensity = 0.0f;
        }
    }

    /**
     * How strong the corona is for a draw: a few wisps at the start, swelling faster towards a full draw.
     *
     * @param draw 0..1
     * @return 0 for no draw, else {@link #START_INTENSITY} up to 1
     */
    public static float strength(float draw) {
        if (!(draw > 0.0f)) {
            return 0.0f;
        }
        float drawn = Math.min(1.0f, draw);
        return START_INTENSITY + (1.0f - START_INTENSITY) * (float) Math.pow(drawn, 1.6);
    }

    private static float flareSurge(float sinceFull) {
        if (sinceFull < 0.0f || sinceFull >= FLARE_SECONDS) {
            return 0.0f;
        }
        return 1.0f - sinceFull / FLARE_SECONDS;
    }

    private static float squareFade(float share) {
        float left = Math.max(0.0f, 1.0f - share);
        return left * left;
    }

    /**
     * Where the corona is drawn this frame.
     *
     * @param tailX       the nock (the drawn string), world x
     * @param headX       the spear's head, world x
     * @param cameraX     the camera, world x
     * @param firstPerson whether this is the holder's own first-person view (the corona keeps out of the lens)
     */
    public record Place(double tailX, double tailY, double tailZ, double headX, double headY, double headZ,
                        double cameraX, double cameraY, double cameraZ, boolean firstPerson) {
    }

    /** An orthonormal frame along the spear: its axis, an up across it and a side. */
    private static final class Basis {
        private final double[] axis = new double[3];
        private final double[] up = new double[3];
        private final double[] side = new double[3];
        private final double[] toCamera = new double[3];
        private double length;

        Basis(Place place) {
            double ax = place.headX - place.tailX;
            double ay = place.headY - place.tailY;
            double az = place.headZ - place.tailZ;
            length = Math.sqrt(ax * ax + ay * ay + az * az);
            if (!(length > 1.0e-4) || !Double.isFinite(length)) {
                axis[0] = 0.0;
                axis[1] = 0.0;
                axis[2] = 1.0;
                length = 1.0;
            } else {
                axis[0] = ax / length;
                axis[1] = ay / length;
                axis[2] = az / length;
            }
            // Up: the world's up made square to the axis (the world's x if the spear points straight up or down).
            double[] world = Math.abs(axis[1]) > 0.95 ? new double[] {1.0, 0.0, 0.0} : new double[] {0.0, 1.0, 0.0};
            double along = dot(world, axis);
            for (int index = 0; index < 3; index++) {
                up[index] = world[index] - axis[index] * along;
            }
            normalize(up);
            side[0] = axis[1] * up[2] - axis[2] * up[1];
            side[1] = axis[2] * up[0] - axis[0] * up[2];
            side[2] = axis[0] * up[1] - axis[1] * up[0];
            normalize(side);
            double cx = place.cameraX - place.headX;
            double cy = place.cameraY - place.headY;
            double cz = place.cameraZ - place.headZ;
            double distance = Math.sqrt(cx * cx + cy * cy + cz * cz);
            if (distance > 1.0e-4 && Double.isFinite(distance)) {
                toCamera[0] = cx / distance;
                toCamera[1] = cy / distance;
                toCamera[2] = cz / distance;
            }
        }
    }

    /**
     * The points of one water tongue this frame, rooted on the spear, reaching out and curling upwards, swaying and
     * flickering; each tongue grows and dies in its own short cycle and comes back somewhere else.
     *
     * @param index which tongue
     * @param out   receives {@code points} points as x, y, z (at least {@code points * 3} long)
     * @return the tongue's reach this frame, blocks (0: it is between cycles and draws nothing)
     */
    public static double tongue(State state, Place place, int index, int points, float time, double[] out) {
        return tongue(state, new Basis(place), place, index, points, time, out);
    }

    private static double tongue(State state, Basis basis, Place place, int index, int points, float time,
                                 double[] out) {
        long seed = state.round * 7919L + index;
        double period = 0.32 + 0.36 * UltimateShapes.noise(seed, 1);
        double phase = time / period + UltimateShapes.noise(seed, 2);
        long cycle = (long) Math.floor(phase);
        double life = phase - cycle;
        double grow = Math.pow(Math.sin(Math.PI * life), 0.7);
        long cycleSeed = seed * 31L + cycle;
        double around = TURN * UltimateShapes.noise(cycleSeed, 3);
        double root = ROOT_FROM + (ROOT_TO - ROOT_FROM) * Math.pow(UltimateShapes.noise(cycleSeed, 4), 0.6);
        double flicker = 0.85 + 0.15 * Math.sin(time * 23.0 + index * 1.7);
        double reach = MAX_TONGUE * (0.45 + 0.55 * UltimateShapes.noise(cycleSeed, 5))
                * Math.min(1.0 + FLARE_SURGE, state.intensity()) * grow * flicker;
        double[] direction = new double[3];
        double radialUp = Math.sin(around);
        double radialSide = Math.cos(around);
        double lift = TONGUE_LIFT;
        double forward = 0.25 * (UltimateShapes.noise(cycleSeed, 6) - 0.4);
        double droop = 0.0;
        double thin = 1.0;
        if (state.phase == Phase.RELEASED) {
            double share = state.sinceEnd / RELEASE_SECONDS;
            forward += 4.0 * share;
            thin = 1.0 - 0.8 * share;
        } else if (state.phase == Phase.CANCELLED) {
            droop = state.sinceEnd / CANCEL_SECONDS;
            lift -= 0.95 * droop;
        }
        for (int axis = 0; axis < 3; axis++) {
            direction[axis] = (basis.side[axis] * radialSide * 0.85 + basis.up[axis] * (radialUp * 0.85 + lift))
                    * thin + basis.axis[axis] * forward;
        }
        normalize(direction);
        if (place.firstPerson) {
            // Keep out of the lens: a tongue licking at the camera is bent away from it and cut short.
            double facing = dot(direction, basis.toCamera);
            if (facing > 0.0) {
                for (int axis = 0; axis < 3; axis++) {
                    direction[axis] -= basis.toCamera[axis] * facing * 0.9;
                }
                normalize(direction);
                reach *= 1.0 - FACING_SHRINK * facing;
            }
        }
        double carried = state.phase == Phase.RELEASED ? SWEEP_SPEED * state.sinceEnd : 0.0;
        double baseX = place.tailX + basis.axis[0] * (basis.length * root + carried);
        double baseY = place.tailY + basis.axis[1] * (basis.length * root + carried);
        double baseZ = place.tailZ + basis.axis[2] * (basis.length * root + carried);
        // Sway across the tongue's own direction.
        double[] across = cross(direction, basis.axis);
        if (!normalize(across)) {
            System.arraycopy(basis.side, 0, across, 0, 3);
        }
        int count = Math.max(2, points);
        for (int point = 0; point < count; point++) {
            double s = point / (double) (count - 1);
            double length = reach * s;
            double curl = reach * CURL * s * s * (1.0 - 2.0 * droop);
            double sway = reach * SWAY * s * Math.sin(time * 7.0 + index * 1.3 + s * 4.0);
            out[point * 3] = baseX + direction[0] * length + basis.up[0] * curl + across[0] * sway;
            out[point * 3 + 1] = baseY + direction[1] * length + basis.up[1] * curl + across[1] * sway;
            out[point * 3 + 2] = baseZ + direction[2] * length + basis.up[2] * curl + across[2] * sway;
        }
        return reach;
    }

    /**
     * Where one flung drop is this frame: thrown from the spear on its own short cycle, arcing away and falling.
     *
     * @param index which drop
     * @param at    how far into its flight, seconds (the streak's tail uses an earlier time)
     * @param out   receives x, y, z and, at {@code out[3]}, how far through its flight it is (0..1; a drop is
     *              thrown again as soon as its flight ends, so a smaller share than an earlier time's means a new
     *              flight began in between)
     */
    public static void drop(State state, Place place, int index, float time, float at, double[] out) {
        drop(state, new Basis(place), place, index, time, at, out);
    }

    private static void drop(State state, Basis basis, Place place, int index, float time, float at, double[] out) {
        long seed = state.round * 104729L + index * 13L + 5L;
        double period = 0.38 + 0.3 * UltimateShapes.noise(seed, 1);
        double clock = time + period * UltimateShapes.noise(seed, 2) - at;
        long cycle = (long) Math.floor(clock / period);
        double flight = clock - cycle * period;
        long cycleSeed = seed * 31L + cycle;
        double around = TURN * UltimateShapes.noise(cycleSeed, 3);
        double root = ROOT_FROM + (ROOT_TO - ROOT_FROM) * UltimateShapes.noise(cycleSeed, 4);
        double speed = (1.8 + 2.2 * UltimateShapes.noise(cycleSeed, 5)) * (0.5 + 0.5 * Math.min(1.0,
                state.intensity()));
        double[] direction = new double[3];
        double lift = 0.65;
        if (state.phase == Phase.CANCELLED) {
            // A collapsing corona only drips.
            speed *= 0.2;
            lift = -1.0;
        }
        for (int axis = 0; axis < 3; axis++) {
            direction[axis] = basis.side[axis] * Math.cos(around) + basis.up[axis] * (Math.sin(around) + lift)
                    + basis.axis[axis] * 0.3 * (UltimateShapes.noise(cycleSeed, 6) - 0.3);
        }
        normalize(direction);
        if (place.firstPerson) {
            double facing = dot(direction, basis.toCamera);
            if (facing > 0.0) {
                for (int axis = 0; axis < 3; axis++) {
                    direction[axis] -= basis.toCamera[axis] * facing * 1.8;
                }
                normalize(direction);
            }
        }
        double carried = state.phase == Phase.RELEASED ? SWEEP_SPEED * state.sinceEnd : 0.0;
        double t = Math.max(0.0, flight);
        out[0] = place.tailX + basis.axis[0] * (basis.length * root + carried) + direction[0] * speed * t;
        out[1] = place.tailY + basis.axis[1] * (basis.length * root + carried) + direction[1] * speed * t
                - 0.5 * GRAVITY * t * t;
        out[2] = place.tailZ + basis.axis[2] * (basis.length * root + carried) + direction[2] * speed * t;
        out[3] = flight / period;
    }

    /**
     * Writes one frame of a holder's corona.
     *
     * @param palette shell, rim, glow, accent, foam, core and deep colours (ARGB), as the spear's profile names them
     * @param time    a clock, seconds (the animation of the tongues, drops and spirals)
     */
    public static void draw(FxGeometry.Writer writer, State state, Place place, Budget budget, int[] palette,
                            float time) {
        if (!state.active() || palette.length < 7) {
            return;
        }
        float intensity = Math.min(1.0f + FLARE_SURGE, state.intensity());
        if (!(intensity > 0.0f)) {
            return;
        }
        Basis basis = new Basis(place);
        float strength = Math.min(1.0f, intensity);
        int shell = palette[0];
        int rim = palette[1];
        int glow = palette[2];
        int foam = palette[4];
        int core = palette[5];
        int deep = palette[6];
        double carried = state.phase == Phase.RELEASED ? SWEEP_SPEED * state.sinceEnd : 0.0;
        double headX = place.headX + basis.axis[0] * carried;
        double headY = place.headY + basis.axis[1] * carried;
        double headZ = place.headZ + basis.axis[2] * carried;
        tongues(writer, state, basis, place, budget, strength, time, rim, shell, deep);
        drops(writer, state, basis, place, budget, strength, time, rim, glow);
        spirals(writer, state, basis, place, budget, strength, time, glow, shell, carried);
        boil(writer, state, budget, strength, time, headX, headY, headZ, shell, foam, core, deep);
        flare(writer, state, basis, place, budget, headX, headY, headZ, shell, rim, deep);
    }

    private static void tongues(FxGeometry.Writer writer, State state, Basis basis, Place place, Budget budget,
                                float strength, float time, int rim, int shell, int deep) {
        boolean body = writer.accepts(FxEffect.Material.TRANSLUCENT);
        boolean light = writer.accepts(FxEffect.Material.EMISSIVE);
        if (!body && !light) {
            return;
        }
        int count = Math.max(1, Math.round(budget.tongues() * (0.25f + 0.75f * strength)));
        int points = Math.max(2, budget.points());
        double[] path = new double[points * 3];
        float width = 0.14f + 0.16f * strength;
        for (int index = 0; index < count; index++) {
            double reach = tongue(state, basis, place, index, points, time, path);
            if (!(reach > 0.02)) {
                continue;
            }
            float tongueWidth = (float) (width * Math.min(1.0, 0.45 + reach / MAX_TONGUE));
            for (int point = 0; point + 1 < points; point++) {
                float s0 = point / (float) (points - 1);
                float s1 = (point + 1) / (float) (points - 1);
                float w0 = tongueWidth * taper(s0);
                float w1 = tongueWidth * taper(s1);
                int a = point * 3;
                int b = a + 3;
                if (light && budget.sheen()) {
                    // The soap edge: a faint rainbow a little wider than the water.
                    double hue = index * 0.13 + time * 0.5 + s0;
                    int sheen = SpecialShapes.fade(SpecialShapes.rainbow(hue), 0.16f * (1.0f - s0) * strength);
                    int sheenTip = SpecialShapes.fade(SpecialShapes.rainbow(hue + 0.1), 0.16f * (1.0f - s1)
                            * strength);
                    writer.segment(path[a], path[a + 1], path[a + 2], w0 * 1.2f, sheen, path[b], path[b + 1],
                            path[b + 2], w1 * 1.2f, sheenTip, FxEffect.Material.EMISSIVE, GLOW * 0.4f);
                }
                if (body) {
                    int from = SpecialShapes.fade(water(rim, shell, deep, s0), 0.8f * (1.0f - s0 * s0));
                    int to = SpecialShapes.fade(water(rim, shell, deep, s1), 0.8f * (1.0f - s1 * s1));
                    writer.segment(path[a], path[a + 1], path[a + 2], w0, from, path[b], path[b + 1], path[b + 2],
                            w1, to, FxEffect.Material.TRANSLUCENT, 0.0f);
                }
                if (light) {
                    // Only a thin bright thread runs inside the water, so the tongue stays water-coloured.
                    int from = SpecialShapes.fade(SpecialShapes.mix(shell, rim, s0), 0.4f * (1.0f - s0));
                    int to = SpecialShapes.fade(SpecialShapes.mix(shell, rim, s1), 0.4f * (1.0f - s1));
                    writer.segment(path[a], path[a + 1], path[a + 2], w0 * 0.18f, from, path[b], path[b + 1],
                            path[b + 2], w1 * 0.18f, to, FxEffect.Material.EMISSIVE, GLOW * 0.7f);
                }
            }
        }
    }

    private static void drops(FxGeometry.Writer writer, State state, Basis basis, Place place, Budget budget,
                              float strength, float time, int rim, int glow) {
        boolean body = writer.accepts(FxEffect.Material.TRANSLUCENT);
        boolean light = writer.accepts(FxEffect.Material.EMISSIVE);
        if (!body && !light) {
            return;
        }
        int count = Math.round(budget.drops() * strength);
        double[] tip = new double[4];
        double[] tail = new double[4];
        for (int index = 0; index < count; index++) {
            drop(state, basis, place, index, time, 0.0f, tip);
            drop(state, basis, place, index, time, STREAK, tail);
            if (tail[3] > tip[3]) {
                // Between cycles: the streak's tail belongs to the drop's previous flight.
                continue;
            }
            float left = (float) (1.0 - Math.pow(tip[3], 3.0));
            if (body) {
                writer.segment(tail[0], tail[1], tail[2], 0.02f, SpecialShapes.fade(rim, 0.2f * left), tip[0],
                        tip[1], tip[2], 0.06f, SpecialShapes.fade(rim, 0.75f * left), FxEffect.Material.TRANSLUCENT,
                        0.0f);
            }
            if (light) {
                writer.segment(tail[0], tail[1], tail[2], 0.01f, SpecialShapes.fade(glow, 0.0f), tip[0], tip[1],
                        tip[2], 0.02f, SpecialShapes.fade(glow, 0.5f * left), FxEffect.Material.EMISSIVE,
                        GLOW * 0.7f);
            }
        }
    }

    private static void spirals(FxGeometry.Writer writer, State state, Basis basis, Place place, Budget budget,
                                float strength, float time, int glow, int shell, double carried) {
        if (!writer.accepts(FxEffect.Material.EMISSIVE) || strength < 0.15f) {
            return;
        }
        float appear = Math.min(1.0f, (strength - 0.15f) / 0.35f);
        int points = Math.max(2, budget.armPoints());
        double radius = 0.12 + 0.08 * strength;
        // In the holder's own view the streams start well clear of the nock, which is next to the lens.
        double from = place.firstPerson ? FIRST_PERSON_SPIRAL_FROM : 0.05;
        double start = basis.length * from + carried;
        double span = basis.length * (ROOT_TO - from);
        for (int arm = 0; arm < budget.arms(); arm++) {
            double offset = arm * TURN / budget.arms() - time * SPIRAL_SPEED;
            double previousX = 0.0;
            double previousY = 0.0;
            double previousZ = 0.0;
            for (int point = 0; point < points; point++) {
                double s = point / (double) (points - 1);
                double angle = offset + s * SPIRAL_TURNS * TURN;
                double wobble = radius * (1.0 + 0.25 * Math.sin(time * 5.0 + s * 6.0 + arm));
                double along = start + span * s;
                double x = place.tailX + basis.axis[0] * along + (basis.side[0] * Math.cos(angle)
                        + basis.up[0] * Math.sin(angle)) * wobble;
                double y = place.tailY + basis.axis[1] * along + (basis.side[1] * Math.cos(angle)
                        + basis.up[1] * Math.sin(angle)) * wobble;
                double z = place.tailZ + basis.axis[2] * along + (basis.side[2] * Math.cos(angle)
                        + basis.up[2] * Math.sin(angle)) * wobble;
                if (point > 0) {
                    float fade = appear * (float) Math.sin(Math.PI * s) * 0.8f;
                    int color = SpecialShapes.fade(SpecialShapes.mix(glow, shell, (float) s), fade);
                    writer.segment(previousX, previousY, previousZ, 0.045f, color, x, y, z, 0.045f, color,
                            FxEffect.Material.EMISSIVE, GLOW);
                }
                previousX = x;
                previousY = y;
                previousZ = z;
            }
        }
    }

    private static void boil(FxGeometry.Writer writer, State state, Budget budget, float strength, float time,
                             double headX, double headY, double headZ, int shell, int foam, int core, int deep) {
        boolean loosed = state.phase == Phase.RELEASED;
        if (writer.accepts(FxEffect.Material.EMISSIVE) && !loosed) {
            float pulse = 0.9f + 0.1f * (float) Math.sin(time * 11.0);
            writer.glow(headX, headY, headZ, (0.3f + 0.3f * strength) * pulse, SpecialShapes.fade(shell,
                    0.3f * strength), FxEffect.Material.EMISSIVE, GLOW);
            writer.glow(headX, headY, headZ, 0.12f + 0.08f * strength, SpecialShapes.fade(core,
                    MAX_HEART * strength), FxEffect.Material.EMISSIVE, GLOW);
        }
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            // The held ocean: a deep-blue mass of water round the head, under the foam.
            writer.glow(headX, headY, headZ, 0.5f + 0.5f * strength, SpecialShapes.fade(deep, 0.35f * strength),
                    FxEffect.Material.TRANSLUCENT, 0.0f);
            int puffs = Math.max(1, Math.round(budget.puffs() * strength));
            for (int index = 0; index < puffs; index++) {
                long seed = state.round * 4099L + index;
                double angle = TURN * UltimateShapes.noise(seed, 1) + time * (0.8 + UltimateShapes.noise(seed, 2));
                double reach = 0.12 + 0.18 * UltimateShapes.noise(seed, 3);
                double bob = Math.sin(time * 6.0 + index) * 0.05;
                float size = (float) ((0.2 + 0.18 * strength) * (0.85 + 0.15 * Math.sin(time * 9.0 + index * 2.0)));
                writer.glow(headX + Math.cos(angle) * reach, headY + bob + 0.05, headZ + Math.sin(angle) * reach,
                        size, SpecialShapes.fade(foam, 0.5f * strength), FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            int bubbles = Math.round(budget.bubbles() * strength);
            for (int index = 0; index < bubbles; index++) {
                long seed = state.round * 6151L + index;
                double rise = (time * (0.4 + 0.3 * UltimateShapes.noise(seed, 1)) + UltimateShapes.noise(seed, 2))
                        % 1.0;
                double angle = TURN * UltimateShapes.noise(seed, 3) + time * 2.0;
                double reach = 0.25 + 0.3 * rise;
                float size = (float) (0.08 + 0.07 * UltimateShapes.noise(seed, 4)) * (float) (1.0 - rise * 0.5);
                writer.bubble(headX + Math.cos(angle) * reach, headY + rise * 0.7, headZ + Math.sin(angle) * reach,
                        size, SpecialShapes.fade(shell, (float) (1.0 - rise)), (float) (seed % 997));
            }
        }
    }

    private static void flare(FxGeometry.Writer writer, State state, Basis basis, Place place, Budget budget,
                              double headX, double headY, double headZ, int shell, int rim, int deep) {
        float flare = state.flare();
        if (flare < 0.0f || !writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        float left = 1.0f - flare;
        double ease = 1.0 - left * left;
        double size = place.firstPerson ? FIRST_PERSON_FLARE : 1.0;
        // A turquoise burst, its white heart capped: a splash of water, not a glare.
        writer.glow(headX, headY, headZ, (float) (1.6 * size) * left, SpecialShapes.fade(shell, 0.45f * left),
                FxEffect.Material.EMISSIVE, GLOW);
        writer.glow(headX, headY, headZ, (float) (0.4 * size) * left, SpecialShapes.fade(0xFFFFFFFF,
                MAX_HEART * left), FxEffect.Material.EMISSIVE, GLOW);
        // The splash ring round the spear, and a rainbow one just behind it.
        SpecialShapes.ring(writer, headX, headY, headZ, basis.axis[0], basis.axis[1], basis.axis[2],
                (0.2 + 2.0 * ease) * size, (float) ((0.16f * left + 0.03f) * size),
                SpecialShapes.fade(SpecialShapes.mix(shell, deep, flare), 0.8f * left), flare * 2.0, 1.0);
        double late = Math.max(0.0, flare - 0.12) / 0.88;
        if (late > 0.0) {
            double later = 1.0 - (1.0 - late) * (1.0 - late);
            SpecialShapes.ring(writer, headX, headY, headZ, basis.axis[0], basis.axis[1], basis.axis[2],
                    (0.2 + 1.5 * later) * size, (float) ((0.06f * left + 0.02f) * size),
                    SpecialShapes.fade(SpecialShapes.rainbow(flare), 0.5f * left), -flare * 3.0, 1.0);
        }
        // The shock of drops thrown out all round (in the holder's own view only those flying away from the middle
        // of the screen, and not as far).
        double[] outward = place.firstPerson ? outwardOnScreen(basis, place) : null;
        int drops = Math.max(4, Math.round(FLARE_DROPS * Math.min(1.0f, budget.drops() / 34.0f)));
        double t = state.sinceFull;
        double earlier = Math.max(0.0, t - STREAK);
        for (int index = 0; index < drops; index++) {
            long seed = state.round * 15485863L + index;
            double around = TURN * index / drops + 0.4 * UltimateShapes.noise(seed, 1);
            double speed = (5.0 + 3.0 * UltimateShapes.noise(seed, 2)) * size;
            double dx = basis.side[0] * Math.cos(around) + basis.up[0] * Math.sin(around);
            double dy = basis.side[1] * Math.cos(around) + basis.up[1] * Math.sin(around);
            double dz = basis.side[2] * Math.cos(around) + basis.up[2] * Math.sin(around);
            if (outward != null && dx * outward[0] + dy * outward[1] + dz * outward[2] < 0.0) {
                continue;
            }
            double ax = headX + dx * speed * earlier;
            double ay = headY + dy * speed * earlier - 0.5 * GRAVITY * earlier * earlier;
            double az = headZ + dz * speed * earlier;
            double bx = headX + dx * speed * t;
            double by = headY + dy * speed * t - 0.5 * GRAVITY * t * t;
            double bz = headZ + dz * speed * t;
            writer.segment(ax, ay, az, 0.015f, SpecialShapes.fade(deep, 0.3f * left), bx, by, bz, 0.05f,
                    SpecialShapes.fade(rim, 0.8f * left), FxEffect.Material.EMISSIVE, GLOW);
        }
    }

    /**
     * Across the view, the way from the middle of the screen out to the spear's head (square to the spear), or
     * null if the head is right in the middle.
     */
    @Nullable
    private static double[] outwardOnScreen(Basis basis, Place place) {
        double[] out = {place.headX - place.cameraX, place.headY - place.cameraY, place.headZ - place.cameraZ};
        double along = dot(out, basis.axis);
        for (int axis = 0; axis < 3; axis++) {
            out[axis] -= basis.axis[axis] * along;
        }
        return normalize(out) ? out : null;
    }

    /** Water along a tongue: pale at the root, turquoise in the body, deep blue at the tip. */
    private static int water(int rim, int shell, int deep, float s) {
        return s < 0.5f ? SpecialShapes.mix(rim, shell, s * 2.0f) : SpecialShapes.mix(shell, deep, (s - 0.5f) * 2.0f);
    }

    /** A tongue's width along it: full at the root, a thin tip. */
    private static float taper(float s) {
        return (float) Math.pow(Math.max(0.0f, 1.0f - s), 0.8) + 0.06f;
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    /** Scales a vector to length 1; false (and left as it was) if it has no length. */
    private static boolean normalize(double[] vector) {
        double length = Math.sqrt(dot(vector, vector));
        if (!(length > 1.0e-9) || !Double.isFinite(length)) {
            return false;
        }
        vector[0] /= length;
        vector[1] /= length;
        vector[2] /= length;
        return true;
    }
}
