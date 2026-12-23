package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;

/**
 * Ocean God's look, layer by layer: the awakening circle at the caster's feet (water rings and glyphs, orbiting
 * drops and ribbons, a thin bubbly film spreading over the ground, small columns of water and drops streaming in),
 * the Ocean Gate (an arch of held water in see-through layers, turning water rings, a great rainbow membrane with
 * glowing bubble cores, streams pouring down), the wave (a curling crest of water slices with foam along it,
 * whirlpools and big bubbles inside, streams breaking off its lip, a wake of foam and water behind it), its
 * collapse (it rears, curls over and crashes: walls of water spreading out, big bubbles flying, foam), the
 * secondary jets and the settling sheen.
 *
 * <p>Pure: every shape is a function of the timeline's numbers, a seed and a time. The tunable numbers of each
 * layer are in the {@code LayerSpec} table below.
 */
public final class OceanShapes {

    /** The awakening's water rings: radius 3.2 blocks at full size, turning 0.8 rad/s. */
    public static final LayerSpec AWAKEN_RINGS = new LayerSpec(1.6f, 1.0f, 0.8f, 0.75f, 1.2f, Colors.TURQUOISE,
            3.2f, 0.0f);
    /** The ribbons spiralling up round the caster: 2.8 blocks tall, 1.6 rad/s. */
    public static final LayerSpec AWAKEN_RIBBONS = new LayerSpec(1.6f, 2.8f, 1.6f, 0.6f, 1.0f, Colors.CYAN, 1.4f,
            0.0f);
    /** The small water columns round the circle: a pulse every 1.3 s, 1.6 blocks tall. */
    public static final LayerSpec AWAKEN_COLUMNS = new LayerSpec(1.3f, 1.6f, 0.0f, 0.6f, 1.0f, Colors.TURQUOISE,
            1.0f, 6.0f);
    /** The bubbly film spreading over the ground: to 1.6 times the circle. */
    public static final LayerSpec AWAKEN_FILM = new LayerSpec(1.6f, 1.0f, 0.2f, 0.35f, 1.0f, Colors.SKY, 1.6f,
            1.2f);
    /** Drops streaming in from 7 blocks out. */
    public static final LayerSpec AWAKEN_INFLOW = new LayerSpec(1.2f, 1.0f, 6.0f, 0.6f, 1.0f, Colors.SKY, 7.0f,
            10.0f);
    /** The gate's arch: a mass of water 0.45 wave heights thick, in up to three see-through layers. */
    public static final LayerSpec GATE_ARCH = new LayerSpec(1.8f, 2.4f, 0.0f, 0.6f, 1.0f, Colors.TURQUOISE, 0.45f,
            0.0f);
    /** The water rings turning in the gate: 0.35 rad/s. */
    public static final LayerSpec GATE_RINGS = new LayerSpec(1.8f, 1.0f, 0.35f, 0.5f, 1.0f, Colors.CYAN, 0.85f,
            0.0f);
    /** The rainbow membrane filling the gate's opening: three quarters of the arch's half-width. */
    public static final LayerSpec GATE_MEMBRANE = new LayerSpec(1.8f, 1.0f, 0.5f, 0.8f, 1.0f, Colors.SKY, 0.75f,
            0.0f);
    /** The glowing bubble cores drifting in the membrane. */
    public static final LayerSpec GATE_CORES = new LayerSpec(4.0f, 1.3f, 0.4f, 0.8f, 1.6f, Colors.SKY, 0.45f,
            7.0f);
    /** The streams pouring down from the arch: one per 2.5 blocks of width. */
    public static final LayerSpec GATE_STREAMS = new LayerSpec(1.0f, 0.8f, 1.4f, 0.55f, 1.0f, Colors.TURQUOISE,
            1.0f, 0.4f);
    /** The wave's body: slices across its width. */
    public static final LayerSpec WAVE_BODY = new LayerSpec(1.0f, 1.0f, 0.0f, 0.75f, 1.0f, Colors.TURQUOISE, 1.0f,
            1.1f);
    /** The foam along the crest: clumps per block of width. */
    public static final LayerSpec WAVE_FOAM = new LayerSpec(1.0f, 1.5f, 0.0f, 0.85f, 1.0f, Colors.PEARL, 1.0f,
            2.2f);
    /** The whirlpools inside the wave: 2.2 rad/s. */
    public static final LayerSpec WAVE_WHIRLS = new LayerSpec(1.0f, 1.0f, 2.2f, 0.55f, 1.2f, Colors.CYAN, 0.22f,
            0.0f);
    /** The big bubbles rising through the wave. */
    public static final LayerSpec WAVE_BUBBLES = new LayerSpec(2.5f, 1.3f, 0.4f, 0.8f, 1.0f, 0xFFFFFFFF, 1.0f,
            0.8f);
    /** The wake behind the wave: 16 blocks long. */
    public static final LayerSpec WAKE = new LayerSpec(3.0f, 1.0f, 0.0f, 0.45f, 1.0f, Colors.PEARL, 16.0f, 0.35f);
    /** The crash's walls of water: out to 1.2 times the collapse radius in 1.2 s. */
    public static final LayerSpec CRASH_WALLS = new LayerSpec(1.2f, 0.75f, 0.0f, 0.65f, 1.0f, Colors.TURQUOISE, 1.2f,
            1.0f);
    /** The big bubbles the crash throws out. */
    public static final LayerSpec CRASH_BUBBLES = new LayerSpec(3.0f, 1.4f, 9.0f, 0.85f, 1.0f, 0xFFFFFFFF, 1.0f,
            12.0f);
    /** A secondary jet: 1.4 s, 3 times its radius tall. */
    public static final LayerSpec JET = new LayerSpec(1.4f, 3.0f, 0.0f, 0.65f, 1.0f, Colors.TURQUOISE, 1.0f, 5.0f);

    /** The arch's apex, as a share of the wave's height. */
    public static final double ARCH_RISE = 1.55;
    /** Along each slice of the wave, the crest lies at this share of the profile; the lip follows it. */
    public static final double CREST_AT = 0.72;
    /** The wave's body reaches this many of its heights back from its front. */
    public static final double BACK_HEIGHTS = 2.2;
    private static final double TAU = Math.PI * 2.0;

    private OceanShapes() {
    }

    /**
     * Where the wave stands: its front's foot on the ground, its level heading (length 1), its width and its full
     * height. The side direction is the heading turned left.
     */
    public record WaveFrame(double fx, double fy, double fz, double hx, double hz, double width, double height) {

        /** The frame with its heading made level and of length 1 (+x if there is none). */
        public WaveFrame {
            double length = Math.sqrt(hx * hx + hz * hz);
            if (!(length > 1.0e-9) || !Double.isFinite(length)) {
                hx = 1.0;
                hz = 0.0;
            } else {
                hx /= length;
                hz /= length;
            }
            width = Double.isFinite(width) ? Math.max(1.0, width) : 14.0;
            height = Double.isFinite(height) ? Math.max(1.0, height) : 9.0;
        }

        /** The same wave with its front moved. */
        public WaveFrame at(double x, double y, double z) {
            return new WaveFrame(x, y, z, hx, hz, width, height);
        }

        /** The point {@code along} ahead of the front, {@code across} to its left and {@code up} high, into out. */
        public void place(double along, double across, double up, double[] out) {
            out[0] = fx + hx * along - hz * across;
            out[1] = fy + up;
            out[2] = fz + hz * along + hx * across;
        }
    }

    /**
     * The wave's cross-section: where the point {@code u} (0 at the back, 1 at the lip's end) of a slice
     * {@code height} tall lies, as along (ahead of the front) and up, into {@code out[0..1]}. The body rises from
     * the ground {@link #BACK_HEIGHTS} heights back to the crest at {@link #CREST_AT}; the lip curls over ahead of it
     * by {@code curl} (0 a standing crest, 1 curled half over, 2 crashing down to the ground).
     */
    public static void profile(double u, double height, double curl, double[] out) {
        double t = Double.isFinite(u) ? Math.max(0.0, Math.min(1.0, u)) : 0.0;
        double tall = Double.isFinite(height) ? Math.max(0.0, height) : 0.0;
        double back = tall * BACK_HEIGHTS;
        if (t <= CREST_AT) {
            double share = t / CREST_AT;
            double rise = share * share * (3.0 - 2.0 * share);
            out[0] = -back * (1.0 - share);
            out[1] = tall * Math.pow(rise, 1.25);
            return;
        }
        double lip = (t - CREST_AT) / (1.0 - CREST_AT);
        double turn = Double.isFinite(curl) ? Math.max(0.0, Math.min(2.0, curl)) : 0.0;
        double radius = tall * (0.22 + 0.12 * Math.min(1.0, turn) + 0.2 * Math.max(0.0, turn - 1.0));
        double sweep = Math.PI * (0.35 + 0.55 * turn) * lip;
        out[0] = radius * Math.sin(sweep);
        out[1] = Math.max(0.0, tall - radius + radius * Math.cos(sweep));
    }

    // ----------------------------------------------------------------------------------------- Awakening.

    /**
     * The awakening round the caster's feet, {@code share} of the way through it (it grows in intensity).
     *
     * @param time seconds since the cast
     */
    public static void awakening(FxGeometry.Writer writer, double x, double y, double z, double share, double time,
                                 ExpansionDetail detail, long seed, float fade) {
        if (!(fade > 0.0f)) {
            return;
        }
        double grow = ease(share);
        double radius = AWAKEN_RINGS.radius() * (0.35 + 0.65 * grow);
        float lit = (float) (0.35 + 0.65 * grow) * fade;
        // Water rings, opening one after another, turning against each other.
        double[] reaches = {1.0, 0.72, 0.45};
        for (int ring = 0; ring < reaches.length; ring++) {
            double arc = Math.max(0.0, Math.min(1.0, share * 1.6 - ring * 0.2));
            if (arc <= 0.0) {
                continue;
            }
            double reach = radius * reaches[ring];
            double turn = time * AWAKEN_RINGS.speed() * (ring % 2 == 0 ? 1.0 : -1.4) + ring;
            WaterShapes.band(writer, WaterShapes.ring(x, y + 0.06 + ring * 0.02, z, WaterShapes.Plane.GROUND, reach,
                            reach * 0.03, 5, time * 2.0 + ring, turn, arc), WaterShapes.ringSteps(reach),
                    (float) (0.22 + 0.1 * ring), ring == 1 ? Colors.CYAN : Colors.TURQUOISE, Colors.SKY,
                    detail.alpha(AWAKEN_RINGS.alpha() * lit), false);
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            UltimateShapes.glyphs(writer, x, y + 0.07, z, radius * 0.86, 10, -time * 0.5, radius * 0.07,
                    AWAKEN_RINGS.color(detail, 0.8f * lit));
        }
        WaterShapes.ripples(writer, x, y + 0.04, z, WaterShapes.Plane.GROUND, radius * 1.3, detail.count(3, 1),
                time, 1.8, 0.03, Colors.SKY, detail.alpha(0.5f * lit), seed);
        // The film spreading over the ground, with tiny bubbles on it.
        double film = AWAKEN_FILM.radius() * radius * grow;
        if (detail.has(FxQuality.MEDIUM) && film > 0.3) {
            WaterShapes.membrane(writer, x, y + 0.03, z, WaterShapes.Plane.GROUND, film, time * 0.6,
                    detail.alpha(AWAKEN_FILM.alpha() * fade), detail.count(5, 2), 0, seed + 1);
            WaterShapes.rising(writer, x, y + 0.05, z, film, 0.5, AWAKEN_FILM.children(film * film, detail),
                    time, 0.25, 0.25, 0xFFFFFFFF, detail.alpha(0.7f * fade), seed + 2);
        }
        // Small columns of water bursting up round the circle.
        int columns = detail.count((int) AWAKEN_COLUMNS.childRate(), 2);
        for (int column = 0; column < columns; column++) {
            double pulse = time / AWAKEN_COLUMNS.seconds() + column / (double) columns
                    + UltimateShapes.noise(seed, column) * 0.3;
            pulse -= Math.floor(pulse);
            if (pulse > 0.7) {
                continue;
            }
            double lift = AWAKEN_COLUMNS.scale() * Math.sin(Math.PI * pulse / 0.7) * (0.4 + 0.6 * grow);
            double angle = column * TAU / columns + time * 0.3;
            double cx = x + Math.cos(angle) * radius * 0.95;
            double cz = z + Math.sin(angle) * radius * 0.95;
            WaterShapes.band(writer, (t, out) -> {
                out[0] = cx + Math.sin(t * 3.0 + time * 6.0) * 0.05;
                out[1] = y + lift * t;
                out[2] = cz;
            }, 5, 0.28f, Colors.TURQUOISE, Colors.PEARL, detail.alpha(AWAKEN_COLUMNS.alpha() * fade), false);
            if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
                writer.glow(cx, y + lift + 0.1, cz, 0.35f, Colors.alpha(Colors.PEARL, detail.alpha(0.6f * fade)),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
        // Ribbons of water spiralling up round the caster.
        int ribbons = detail.count(3, 2);
        for (int ribbon = 0; ribbon < ribbons; ribbon++) {
            double turn = time * AWAKEN_RIBBONS.speed() + ribbon * TAU / ribbons;
            WaterShapes.band(writer, WaterShapes.helix(x, y + 0.2, z, AWAKEN_RIBBONS.radius(),
                            AWAKEN_RIBBONS.scale() * (0.3 + 0.7 * grow), 1.1, turn), 18, 0.4f, Colors.TURQUOISE,
                    Colors.SKY, detail.alpha(AWAKEN_RIBBONS.alpha() * lit), true, 0.5f);
        }
        // Drops and bubbles circling, and drops streaming in from all round.
        UltimateShapes.orbiters(writer, x, y + 1.2, z, 1.9, detail.count(10, 4), time * 1.3, 0.32, seed + 3,
                detail.alpha(fade * (float) (0.4 + 0.6 * grow)));
        inflow(writer, x, y + 1.0, z, AWAKEN_INFLOW.radius(), detail.count(
                (int) (AWAKEN_INFLOW.childRate() * (0.3 + 0.7 * grow)), 3), time, detail.alpha(lit), seed + 4);
    }

    /** Drops streaming in on a point from {@code radius} out, each a short streak speeding up as it nears. */
    public static void inflow(FxGeometry.Writer writer, double x, double y, double z, double radius, int count,
                              double time, float alpha, long seed) {
        boolean body = writer.accepts(FxEffect.Material.TRANSLUCENT);
        boolean light = writer.accepts(FxEffect.Material.EMISSIVE);
        if (count <= 0 || !(alpha > 0.0f) || (!body && !light)) {
            return;
        }
        for (int drop = 0; drop < count; drop++) {
            double phase = time / AWAKEN_INFLOW.seconds() + UltimateShapes.noise(seed, drop * 3);
            phase -= Math.floor(phase);
            double near = 1.0 - phase * phase;
            double angle = UltimateShapes.noise(seed, drop * 3 + 1) * TAU + phase * 0.8;
            double lift = (UltimateShapes.noise(seed, drop * 3 + 2) - 0.3) * 2.5 * near;
            double reach = radius * near;
            double tail = Math.min(reach, 0.4 + phase * 1.2);
            double hx = x + Math.cos(angle) * reach;
            double hz = z + Math.sin(angle) * reach;
            double tx = x + Math.cos(angle - 0.08) * (reach + tail);
            double tz = z + Math.sin(angle - 0.08) * (reach + tail);
            float fadeIn = (float) Math.min(1.0, phase * 5.0) * (float) Math.min(1.0, (1.0 - phase) * 8.0);
            if (body) {
                writer.segment(tx, y + lift * 1.05, tz, 0.05f, Colors.alpha(Colors.TURQUOISE, 0.0f), hx, y + lift,
                        hz, 0.16f, Colors.alpha(Colors.SKY, alpha * 0.6f * fadeIn), FxEffect.Material.TRANSLUCENT,
                        0.0f);
            }
            if (light) {
                writer.segment(tx, y + lift * 1.05, tz, 0.02f, Colors.alpha(Colors.SKY, 0.0f), hx, y + lift, hz,
                        0.05f, Colors.alpha(Colors.SKY, alpha * 0.35f * fadeIn), FxEffect.Material.EMISSIVE,
                        WaterShapes.HIGHLIGHT_GLOW);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- Gate.

    /**
     * The Ocean Gate over the wave's start ({@code frame}'s front), {@code form} of the way formed (0..1); once the
     * wave breaks out of it, {@code release} (0..1) dissolves it.
     */
    public static void gate(FxGeometry.Writer writer, WaveFrame frame, double form, double release, double time,
                            ExpansionDetail detail, long seed, float fade) {
        double grow = ease(form);
        float left = fade * (float) (1.0 - ease(release));
        if (!(grow > 0.0) || !(left > 0.0f)) {
            return;
        }
        double half = frame.width() * 0.5 * 0.95;
        double apex = frame.height() * ARCH_RISE;
        double[] centre = new double[3];
        frame.place(0.0, 0.0, apex * 0.45, centre);
        // The arch: a thick mass of held water in see-through layers (deep blue outside, turquoise inside, a second
        // and third layer behind and before it at Medium and up), rising from both feet to meet at the top. Only
        // its outer skin catches the light.
        double thickness = frame.height() * GATE_ARCH.radius();
        int bands = detail.count(5, 3);
        double[] depths = detail.has(FxQuality.MEDIUM) ? new double[] {-1.4, 0.0, 1.4} : new double[] {0.0};
        double sweep = Math.PI * 0.5 * grow;
        for (double layerDepth : depths) {
            boolean middle = layerDepth == 0.0;
            for (int band = 0; band < bands; band++) {
                double across = (band + 0.5) / bands - 0.5;
                double offset = across * thickness * (middle ? 1.0 : 0.7);
                float deep = (float) (band / (double) Math.max(1, bands - 1));
                int outer = Colors.mix(Colors.TURQUOISE, Colors.DEEP, deep);
                int inner = Colors.mix(Colors.CYAN, Colors.DEEP, deep * 0.6f);
                float shine = band == bands - 1 && middle ? 0.5f : 0.0f;
                double depth = layerDepth + Math.sin(time * 0.9 + band + layerDepth) * 0.15;
                for (int side = 0; side < 2; side++) {
                    double from = side == 0 ? 0.0 : Math.PI;
                    double to = side == 0 ? sweep : Math.PI - sweep;
                    int bandIndex = band;
                    WaterShapes.band(writer, (t, out) -> {
                        double angle = from + (to - from) * t;
                        double sway = Math.sin(angle * 3.0 + time * 1.4 + bandIndex) * 0.2;
                        frame.place(depth + sway, Math.cos(angle) * (half + offset),
                                Math.sin(angle) * (apex + offset), out);
                    }, 14, (float) (thickness / bands * 1.5), inner, outer,
                            detail.alpha(GATE_ARCH.alpha() * left * (middle ? 1.0f : 0.5f)), false, shine);
                }
            }
        }
        // Water rings turning inside the arch, square to the heading.
        WaterShapes.Plane facing = WaterShapes.Plane.across(frame.hx(), 0.0, frame.hz());
        int rings = detail.count(3, 1);
        for (int ring = 0; ring < rings; ring++) {
            double reach = half * GATE_RINGS.radius() * (0.62 + 0.19 * ring) * (0.5 + 0.5 * grow)
                    * (1.0 + 0.4 * release);
            double turn = time * GATE_RINGS.speed() * (ring % 2 == 0 ? 1.0 : -1.3) + ring * 2.0;
            WaterShapes.band(writer, WaterShapes.ring(centre[0], centre[1], centre[2], facing, reach, reach * 0.04,
                            4, time * 1.5 + ring, turn, 0.62 + 0.12 * ring), 30, GATE_RINGS.scale(), Colors.TURQUOISE,
                    Colors.DEEP, detail.alpha(GATE_RINGS.alpha() * left), false, 0.3f);
        }
        // The rainbow membrane, with glowing bubble cores drifting in it.
        double membrane = half * GATE_MEMBRANE.radius() * grow;
        float sheet = left * (float) Math.max(0.0, grow * 1.4 - 0.4);
        WaterShapes.membrane(writer, centre[0], centre[1], centre[2], facing, membrane, time * GATE_MEMBRANE.speed(),
                detail.alpha(GATE_MEMBRANE.alpha() * sheet), detail.count(6, 3), detail.has(FxQuality.HIGH) ? 2 : 1,
                seed + 5);
        int cores = detail.count((int) GATE_CORES.childRate(), 3);
        for (int core = 0; core < cores; core++) {
            double a = time * GATE_CORES.speed() * (0.6 + UltimateShapes.noise(seed, core)) + core * 1.7;
            double across = Math.cos(a) * membrane * 0.65 * UltimateShapes.noise(seed, core + 20);
            double up = Math.sin(a * 1.3) * membrane * 0.65 * UltimateShapes.noise(seed, core + 40);
            double size = GATE_CORES.scale() * (0.6 + 0.6 * UltimateShapes.noise(seed, core + 60));
            double px = centre[0] + facing.ux() * across + facing.vx() * up;
            double py = centre[1] + facing.uy() * across + facing.vy() * up;
            double pz = centre[2] + facing.uz() * across + facing.vz() * up;
            if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                writer.bubble(px, py, pz, (float) size, Colors.alpha(0xFFFFFFFF, detail.alpha(0.9f * sheet)), core);
            }
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                float pulse = 0.75f + 0.25f * (float) Math.sin(time * 4.0 + core);
                writer.glow(px, py, pz, (float) (size * 0.4), GATE_CORES.color(detail, sheet * pulse),
                        FxEffect.Material.EMISSIVE, GATE_CORES.intensity());
            }
        }
        // Streams pouring down from under the arch.
        int streams = detail.count(Math.max(2, (int) Math.round(frame.width() * GATE_STREAMS.childRate())), 2);
        for (int stream = 0; stream < streams; stream++) {
            double angle = Math.PI * (0.18 + 0.64 * (stream + 0.5) / streams);
            double[] top = new double[3];
            frame.place(0.3, Math.cos(angle) * half * 0.92, Math.sin(angle) * apex * 0.9 * grow, top);
            double[] foot = new double[3];
            frame.place(0.9 + UltimateShapes.noise(seed, stream + 80), Math.cos(angle) * half * 0.8, 0.0, foot);
            WaterShapes.Path pour = WaterShapes.pour(top[0], top[1], top[2], foot[0], foot[1], foot[2],
                    frame.hx() * 0.5, frame.hz() * 0.5, time, seed + stream);
            WaterShapes.band(writer, pour, 12, GATE_STREAMS.scale(), Colors.TURQUOISE, Colors.SKY,
                    detail.alpha(GATE_STREAMS.alpha() * left * (float) grow), true, 0.3f);
            drops(writer, pour, detail.count(4, 1), time * GATE_STREAMS.speed(), 0.22f,
                    detail.alpha(0.7f * left), seed + stream * 7L);
            WaterShapes.foam(writer, WaterShapes.ring(foot[0], foot[1] + 0.1, foot[2], WaterShapes.Plane.GROUND, 0.6,
                            0.0, 0, 0.0, 0.0, 1.0), detail.count(4, 1), 0.7, 0.4, detail.alpha(0.6f * left), time,
                    seed + stream * 11L);
        }
        // Foam at the arch's feet.
        for (int side = -1; side <= 1; side += 2) {
            double[] foot = new double[3];
            frame.place(0.0, side * half, 0.1, foot);
            WaterShapes.foam(writer, WaterShapes.ring(foot[0], foot[1], foot[2], WaterShapes.Plane.GROUND, 1.2, 0.0,
                    0, 0.0, 0.0, 1.0), detail.count(8, 3), 1.0, 0.6, detail.alpha(0.7f * left), time, seed + side);
        }
    }

    /** Drops running down a stream: small see-through beads sliding along it and speeding up. */
    public static void drops(FxGeometry.Writer writer, WaterShapes.Path path, int count, double travel, float size,
                             float alpha, long seed) {
        if (count <= 0 || !(alpha > 0.0f) || !writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            return;
        }
        double[] at = new double[3];
        for (int drop = 0; drop < count; drop++) {
            double phase = travel + drop / (double) count + UltimateShapes.noise(seed, drop) * 0.2;
            phase -= Math.floor(phase);
            path.point(phase * phase, at);
            writer.glow(at[0], at[1], at[2], size, Colors.alpha(Colors.PEARL, alpha), FxEffect.Material.TRANSLUCENT,
                    0.0f);
        }
    }

    // ---------------------------------------------------------------------------------------------- Wave.

    /**
     * The wave, its front at {@code frame}'s point.
     *
     * @param standing how tall it stands, 0..1 of its height (it rises out of the gate)
     * @param curl     how far its lip curls over (0 standing, 1 half over, 2 crashing down)
     * @param rear     how far it has reared up before crashing, 0..1 (up to a third taller)
     * @param drop     how far it has fallen in the crash, 0..1 (flat at 1)
     */
    public static void wave(FxGeometry.Writer writer, WaveFrame frame, double standing, double curl, double rear,
                            double drop, double time, ExpansionDetail detail, long seed, float fade) {
        double fall = Math.max(0.0, Math.min(1.0, drop));
        double height = frame.height() * Math.max(0.0, Math.min(1.0, standing)) * (1.0 + 0.5 * rear)
                * Math.pow(1.0 - fall, 1.1);
        if (!(height > 0.15) || !(fade > 0.0f)) {
            return;
        }
        double push = frame.height() * 1.1 * fall;
        int slices = detail.count((int) Math.ceil(frame.width() * WAVE_BODY.childRate()), 7);
        double spacing = frame.width() / Math.max(1, slices - 1);
        float body = detail.alpha(WAVE_BODY.alpha() * fade);
        for (int slice = 0; slice < slices; slice++) {
            double across = (slice / (double) Math.max(1, slices - 1) - 0.5) * frame.width();
            double sliceHeight = height * edge(across, frame.width());
            double lag = lag(across, frame.width(), frame.height());
            double wobble = Math.sin(time * 1.3 + slice * 0.9) * 0.2;
            // Every third slice catches the light; the others are the see-through body between them.
            float shine = slice % 3 == 1 ? 0.25f : 0.0f;
            WaterShapes.band(writer, (t, out) -> {
                double[] cut = new double[2];
                profile(t, sliceHeight, curl, cut);
                frame.place(cut[0] + push - lag + wobble * t, across, cut[1], out);
            }, 14, (float) (spacing * 1.35), Colors.DEEP, Colors.mix(Colors.TURQUOISE, Colors.PEARL, 0.35f), body,
                    false, shine);
        }
        // The face filled across its width: see-through bands of water from the foot to the lip, one bright crest.
        int fills = detail.count(9, 4);
        for (int fill = 0; fill < fills; fill++) {
            double mark = 0.12 + 0.84 * fill / Math.max(1, fills - 1);
            float depth = (float) Math.min(1.0, mark / CREST_AT);
            WaterShapes.line(writer, acrossPath(frame, height, curl, push, mark, time), Math.max(6, slices),
                    (float) (height * 0.22), Colors.alpha(Colors.water(depth * 0.7f), body * 0.45f),
                    Colors.alpha(Colors.water(depth * 0.7f), body * 0.45f), FxEffect.Material.TRANSLUCENT, 0.0f);
        }
        WaterShapes.line(writer, acrossPath(frame, height, curl, push, CREST_AT, time), Math.max(6, slices), 0.12f,
                Colors.alpha(Colors.SKY, body * 0.5f), Colors.alpha(Colors.SKY, body * 0.5f),
                FxEffect.Material.EMISSIVE, WaterShapes.HIGHLIGHT_GLOW);
        // Foam riding the crest and the lip.
        WaterShapes.foam(writer, acrossPath(frame, height, curl, push, CREST_AT + 0.05, time),
                WAVE_FOAM.children(frame.width(), detail), WAVE_FOAM.scale() * (0.6 + 0.4 * height / frame.height()),
                0.9, detail.alpha(WAVE_FOAM.alpha() * fade), time, seed + 9);
        if (detail.has(FxQuality.MEDIUM)) {
            WaterShapes.foam(writer, acrossPath(frame, height, curl, push, 0.97, time),
                    WAVE_FOAM.children(frame.width() * 0.6, detail), WAVE_FOAM.scale() * 0.7, 0.6,
                    detail.alpha(0.6f * fade), time * 1.3, seed + 10);
        }
        lipStreams(writer, frame, height, curl, push, time, detail, seed, fade);
        whirlpools(writer, frame, height, curl, push, time, detail, seed, fade);
        waveBubbles(writer, frame, height, curl, push, time, detail, seed, fade);
    }

    /** Streams of water breaking off the lip and falling ahead of the wave. */
    private static void lipStreams(FxGeometry.Writer writer, WaveFrame frame, double height, double curl,
                                   double push, double time, ExpansionDetail detail, long seed, float fade) {
        int streams = detail.count(8, 3);
        double[] lip = new double[2];
        for (int stream = 0; stream < streams; stream++) {
            double cycle = time / 0.9 + UltimateShapes.noise(seed, stream * 2 + 300);
            double phase = cycle - Math.floor(cycle);
            long round = (long) Math.floor(cycle);
            double across = (UltimateShapes.noise(seed + round, stream) - 0.5) * frame.width() * 0.85;
            double sliceHeight = height * edge(across, frame.width());
            profile(1.0, sliceHeight, curl, lip);
            double startAlong = lip[0] + push - lag(across, frame.width(), frame.height());
            double startUp = lip[1];
            double reach = 1.0 + 1.5 * UltimateShapes.noise(seed + round, stream + 50);
            WaterShapes.band(writer, (t, out) -> {
                double s = phase * t;
                frame.place(startAlong + reach * s * 2.0, across, Math.max(0.0, startUp - 9.0 * s * s), out);
            }, 6, 0.4f, Colors.TURQUOISE, Colors.PEARL, detail.alpha(0.6f * fade * (float) (1.0 - phase)), true,
                    0.4f);
        }
    }

    /** Whirlpools turning in the wave's face. */
    private static void whirlpools(FxGeometry.Writer writer, WaveFrame frame, double height, double curl,
                                   double push, double time, ExpansionDetail detail, long seed, float fade) {
        int whirls = detail.has(FxQuality.MEDIUM) ? detail.count(3, 2) : 1;
        double[] cut = new double[2];
        double[] centre = new double[3];
        for (int whirl = 0; whirl < whirls; whirl++) {
            double across = (whirls == 1 ? 0.0 : (whirl / (double) (whirls - 1) - 0.5) * 0.55) * frame.width();
            double sliceHeight = height * edge(across, frame.width());
            profile(0.48, sliceHeight, curl, cut);
            frame.place(cut[0] + push - lag(across, frame.width(), frame.height()) - 0.4, across, cut[1], centre);
            double radius = frame.height() * WAVE_WHIRLS.radius() * (0.8 + 0.4 * UltimateShapes.noise(seed,
                    whirl + 400)) * Math.min(1.0, height / frame.height());
            // The face leans back: the whirl's plane faces forward and up.
            WaterShapes.Plane plane = WaterShapes.Plane.across(frame.hx(), 0.7, frame.hz());
            double turn = time * WAVE_WHIRLS.speed() * (whirl % 2 == 0 ? 1.0 : -1.0);
            for (int arm = 0; arm < 3; arm++) {
                WaterShapes.line(writer, WaterShapes.spiral(centre[0], centre[1], centre[2], plane, radius * 0.1,
                                radius, 1.2, turn + arm * TAU / 3.0), 16, 0.09f,
                        WAVE_WHIRLS.color(detail, 0.45f * fade), Colors.alpha(Colors.TURQUOISE, 0.0f),
                        FxEffect.Material.EMISSIVE, WAVE_WHIRLS.intensity());
                WaterShapes.line(writer, WaterShapes.spiral(centre[0], centre[1], centre[2], plane, radius * 0.15,
                                radius * 1.1, 1.1, turn + arm * TAU / 3.0 + 0.3), 12, (float) (radius * 0.35),
                        Colors.alpha(Colors.DEEP, detail.alpha(0.45f * fade)), Colors.alpha(Colors.TURQUOISE, 0.0f),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
    }

    /** Big bubbles rising up the wave's face and bursting at its crest. */
    private static void waveBubbles(FxGeometry.Writer writer, WaveFrame frame, double height, double curl,
                                    double push, double time, ExpansionDetail detail, long seed, float fade) {
        int count = WAVE_BUBBLES.children(frame.width(), detail);
        double[] cut = new double[2];
        double[] at = new double[3];
        for (int bubble = 0; bubble < count; bubble++) {
            double cycle = time / WAVE_BUBBLES.seconds() + UltimateShapes.noise(seed, bubble + 500);
            double phase = cycle - Math.floor(cycle);
            long round = (long) Math.floor(cycle);
            double across = (UltimateShapes.noise(seed + round, bubble + 600) - 0.5) * frame.width() * 0.8;
            double sliceHeight = height * edge(across, frame.width());
            profile(0.15 + 0.55 * phase, sliceHeight, curl, cut);
            frame.place(cut[0] + push - lag(across, frame.width(), frame.height()) - 0.7, across, cut[1], at);
            double size = WAVE_BUBBLES.scale() * (0.5 + 0.5 * UltimateShapes.noise(seed + round, bubble + 700))
                    * (0.6 + 0.4 * phase);
            if (phase < 0.92) {
                if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                    writer.bubble(at[0], at[1], at[2], (float) size, Colors.alpha(0xFFFFFFFF,
                            detail.alpha(WAVE_BUBBLES.alpha() * fade)), bubble);
                }
            } else if (writer.accepts(FxEffect.Material.ADDITIVE)) {
                float pop = (float) ((1.0 - phase) / 0.08);
                writer.glow(at[0], at[1], at[2], (float) (size * 1.5), Colors.alpha(Colors.soap(bubble * 0.17),
                        detail.alpha(0.5f * pop * fade)), FxEffect.Material.ADDITIVE, 1.0f);
            }
        }
    }

    /**
     * The wake: foam lines and a see-through sheet of water on the ground behind the wave's front, from where the
     * wave started ({@code travelled} blocks back at most) and fading over {@link #WAKE}'s length.
     */
    public static void wake(FxGeometry.Writer writer, WaveFrame frame, double travelled, double time,
                            ExpansionDetail detail, long seed, float fade) {
        double back = frame.height() * BACK_HEIGHTS;
        double length = Math.min(Math.max(0.0, travelled), WAKE.radius());
        if (!(length > 0.5) || !(fade > 0.0f)) {
            return;
        }
        int lines = Math.max(1, WAKE.children(length, detail));
        for (int line = 0; line < lines; line++) {
            double behind = back * 0.5 + length * (line + 0.5) / lines;
            float left = (float) (1.0 - (behind - back * 0.5) / length) * fade;
            WaterShapes.foam(writer, (t, out) -> frame.place(-behind + Math.sin(t * 9.0 + behind) * 0.6,
                            (t - 0.5) * frame.width() * 0.9, 0.08, out), detail.count(10, 3), 0.8, 0.5,
                    detail.alpha(WAKE.alpha() * left), time, seed + line * 13L);
        }
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            int strips = detail.count(7, 3);
            for (int strip = 0; strip < strips; strip++) {
                double across = (strip / (double) Math.max(1, strips - 1) - 0.5) * frame.width() * 0.9;
                double[] near = new double[3];
                double[] far = new double[3];
                frame.place(-back * 0.4, across, 0.05, near);
                frame.place(-back * 0.4 - length, across, 0.05, far);
                writer.segment(near[0], near[1], near[2], (float) (frame.width() / strips * 1.3),
                        Colors.alpha(Colors.TURQUOISE, detail.alpha(0.12f * fade)), far[0], far[1], far[2],
                        (float) (frame.width() / strips), Colors.alpha(Colors.TURQUOISE, 0.0f),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
    }

    // --------------------------------------------------------------------------------------------- Crash.

    /**
     * The crash, {@code age} seconds after the crest hit the ground at a point: walls of water spreading out to
     * 1.2 times {@code radius}, a second smaller one behind, foam spreading, big bubbles flying out and splitting,
     * a sheen of water left on the ground.
     */
    public static void crash(FxGeometry.Writer writer, double x, double y, double z, double radius, double height,
                             double age, double time, ExpansionDetail detail, long seed, float fade) {
        if (!(age >= 0.0) || !(fade > 0.0f)) {
            return;
        }
        for (int wall = 0; wall < 2; wall++) {
            double since = age - wall * 0.3;
            double share = since / CRASH_WALLS.seconds();
            if (share <= 0.0 || share >= 1.0) {
                continue;
            }
            double reach = radius * CRASH_WALLS.radius() * (1.0 - (1.0 - share) * (1.0 - share)) * (1.0 - wall * 0.3);
            double rise = height * CRASH_WALLS.scale() * (1.0 - share) * (1.0 - wall * 0.4);
            WaterShapes.wall(writer, x, y, z, Math.max(0.5, reach), rise,
                    detail.count((int) Math.ceil(reach * TAU * CRASH_WALLS.childRate() / 2.0), 12), Colors.DEEP,
                    detail.alpha(CRASH_WALLS.alpha() * fade * (float) (1.0 - share * 0.5)), time, seed + wall);
        }
        // The plume where the crest hit: jets of water and spray thrown up and out.
        WaterShapes.crown(writer, x, y, z, radius * 0.35, height * 1.2, Math.min(0.99, age / 1.1),
                detail.count(14, 6), Colors.TURQUOISE, detail.alpha(0.75f * fade), seed + 19);
        double foamShare = Math.min(1.0, age / 2.5);
        float foamLeft = (float) Math.max(0.0, 1.0 - age / 4.5) * fade;
        if (foamLeft > 0.0f) {
            double reach = radius * 1.3 * Math.sqrt(foamShare);
            WaterShapes.foam(writer, WaterShapes.ring(x, y + 0.1, z, WaterShapes.Plane.GROUND, Math.max(0.5, reach),
                            0.0, 0, 0.0, 0.0, 1.0), detail.count((int) Math.ceil(reach * 2.5), 8), 1.3, 1.2,
                    detail.alpha(0.75f * foamLeft), time, seed + 20);
            WaterShapes.pool(writer, x, y + 0.04, z, Math.max(0.5, reach * 0.9), Colors.TURQUOISE,
                    detail.alpha(0.35f * foamLeft), detail.count(5, 2));
        }
        WaterShapes.burst(writer, x, y + height * 0.3, z, detail.count((int) CRASH_BUBBLES.childRate(), 4), age,
                CRASH_BUBBLES.speed(), CRASH_BUBBLES.scale(), 0.9, CRASH_BUBBLES.seconds(), 0xFFFFFFFF,
                detail.alpha(CRASH_BUBBLES.alpha() * fade), seed + 21);
    }

    /** A secondary jet, {@code age} seconds after it burst out of the ground. */
    public static void jet(FxGeometry.Writer writer, double x, double y, double z, double radius, double age,
                           double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / JET.seconds();
        if (!(share > 0.0) || share >= 1.0 || !(fade > 0.0f)) {
            return;
        }
        double peak = Math.max(1.0, radius) * JET.scale();
        double lift = peak * Math.sin(Math.PI * Math.min(1.0, share * 1.25));
        float left = (float) (1.0 - share * share) * fade;
        double width = Math.max(0.4, radius * 0.45);
        if (lift > 0.1) {
            for (int strand = 0; strand < 3; strand++) {
                double offset = (strand - 1) * width * 0.3;
                int strandIndex = strand;
                WaterShapes.band(writer, (t, out) -> {
                    out[0] = x + offset * (1.0 - t) + Math.sin(t * 4.0 + time * 7.0 + strandIndex) * 0.12;
                    out[1] = y + lift * t;
                    out[2] = z + Math.cos(t * 3.0 + time * 6.0 + strandIndex) * 0.12;
                }, 8, (float) (width * (strand == 1 ? 1.0 : 0.6)), Colors.TURQUOISE, Colors.PEARL,
                        detail.alpha(JET.alpha() * left), false);
            }
            WaterShapes.foam(writer, WaterShapes.ring(x, y + lift, z, WaterShapes.Plane.GROUND, width * 0.6, 0.0, 0,
                    0.0, 0.0, 1.0), detail.count(6, 2), width * 1.2, width * 0.5, detail.alpha(0.8f * left), time,
                    seed + 1);
        }
        WaterShapes.crown(writer, x, y, z, width, peak * 0.35, Math.min(0.99, share * 1.4), detail.count(8, 4),
                Colors.TURQUOISE, detail.alpha(0.7f * left), seed + 2);
        WaterShapes.ripples(writer, x, y + 0.05, z, WaterShapes.Plane.GROUND, radius * 2.0, detail.count(2, 1),
                age, 0.8, 0.02, Colors.SKY, detail.alpha(0.6f * left), seed + 3);
        WaterShapes.rising(writer, x, y + 0.2, z, width * 0.5, Math.max(0.5, lift), JET.children(JET.seconds(),
                detail), time, 3.0, 0.5, 0xFFFFFFFF, detail.alpha(0.8f * left), seed + 4);
    }

    /** What is left as the area settles: a fading sheen of water, a ring of foam and a few bubbles rising. */
    public static void settle(FxGeometry.Writer writer, double x, double y, double z, double radius, double share,
                              double time, ExpansionDetail detail, long seed, float fade) {
        float left = (float) (1.0 - Math.max(0.0, Math.min(1.0, share))) * fade;
        if (!(left > 0.0f) || !(radius > 0.5)) {
            return;
        }
        WaterShapes.membrane(writer, x, y + 0.04, z, WaterShapes.Plane.GROUND, radius, time * 0.3,
                detail.alpha(0.35f * left), detail.count(5, 2), detail.has(FxQuality.HIGH) ? 2 : 0, seed);
        WaterShapes.foam(writer, WaterShapes.ring(x, y + 0.08, z, WaterShapes.Plane.GROUND, radius * 0.9, radius * 0.05,
                        5, time * 0.3, 0.0, 1.0), detail.count((int) Math.ceil(radius * 2.0), 6), 0.9, 0.8,
                detail.alpha(0.5f * left), time, seed + 1);
        WaterShapes.rising(writer, x, y + 0.1, z, radius * 0.8, 2.5, detail.count(12, 3), time, 0.8, 0.45,
                0xFFFFFFFF, detail.alpha(0.6f * left), seed + 2);
    }

    // ------------------------------------------------------------------------------------------- Helpers.

    /** A slice's height at {@code across} from the middle, as a share of the middle's: lower towards the edges. */
    public static double edge(double across, double width) {
        double share = Math.min(1.0, Math.abs(2.0 * across / Math.max(1.0e-6, width)));
        return Math.max(0.12, 1.0 - share * share * share * share);
    }

    /** How far behind the middle's front the front is at {@code across}: the wave's front is a crescent. */
    private static double lag(double across, double width, double height) {
        double share = 2.0 * across / Math.max(1.0e-6, width);
        return share * share * height * 0.6;
    }

    /** The path across the wave's width at profile point {@code u}. */
    private static WaterShapes.Path acrossPath(WaveFrame frame, double height, double curl, double push, double u,
                                               double time) {
        return (t, out) -> {
            double across = (t - 0.5) * frame.width();
            double[] cut = new double[2];
            profile(u, height * edge(across, frame.width()), curl, cut);
            double wobble = Math.sin(time * 1.3 + t * 8.0) * 0.2 * u;
            frame.place(cut[0] + push - lag(across, frame.width(), frame.height()) + wobble, across, cut[1], out);
        };
    }

    private static double ease(double share) {
        double clamped = Double.isFinite(share) ? Math.max(0.0, Math.min(1.0, share)) : 0.0;
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
