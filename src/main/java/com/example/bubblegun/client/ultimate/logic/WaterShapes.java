package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.render.FxGeometry;

/**
 * The liquid pieces the expansion's ultimates are built of, drawn with the effects engine's ribbons, glows and soap
 * film balls: water ribbons (a see-through body, a sheen and a thin highlight), rings that ripple and wobble, soap
 * membranes with a rainbow sheen, pouring streams with drops running down them, foam, walls of water spreading
 * out, splash crowns, rising and bursting bubbles, flat pools and spirals. Nothing here is solid: every layer is
 * see-through, and light comes from thin highlights, not from glowing masses.
 *
 * <p>Pure: every shape is a function of its numbers, a seed and a time, the same on every client and testable
 * without the game. Counts come from the caller (thinned by {@link ExpansionDetail}); alphas are already scaled.
 */
public final class WaterShapes {

    /** Bloom strength of the thin highlights. */
    public static final float HIGHLIGHT_GLOW = 1.2f;
    /**
     * A water ribbon's layers, as shares of its alpha: the see-through body carries it (water reads as a filled,
     * tinted surface), the sheen and the thin highlight only touch it up (bright linework must not dominate).
     */
    static final float BODY = 0.75f;
    static final float SHEEN = 0.14f;
    static final float HIGHLIGHT = 0.22f;
    /** The most segments one curve is drawn with. */
    public static final int MAX_STEPS = 48;
    /** The fewest segments a closed ring is drawn with. */
    public static final int MIN_RING_STEPS = 20;
    /** Ring segments per block of radius. */
    private static final double STEPS_PER_BLOCK = 8.0;
    private static final double TAU = Math.PI * 2.0;

    private WaterShapes() {
    }

    /** A curve through space, {@code t} from 0 to 1, written into {@code out} as x, y, z. */
    @FunctionalInterface
    public interface Path {
        /** Writes the point at {@code t} into {@code out[0..2]}. */
        void point(double t, double[] out);
    }

    /**
     * Two directions of length 1 across an axis, at right angles to it and to each other: the plane a ring or a
     * membrane lies in.
     */
    public record Plane(double ux, double uy, double uz, double vx, double vy, double vz) {

        /** The flat ground plane (square to up). */
        public static final Plane GROUND = new Plane(1.0, 0.0, 0.0, 0.0, 0.0, 1.0);

        /** The plane square to an axis (need not be of length 1); the ground plane for a zero axis. */
        public static Plane across(double ax, double ay, double az) {
            double length = Math.sqrt(ax * ax + ay * ay + az * az);
            if (!(length > 1.0e-9) || !Double.isFinite(length)) {
                return GROUND;
            }
            double nx = ax / length;
            double ny = ay / length;
            double nz = az / length;
            // A helper not parallel to the axis.
            double hx = Math.abs(ny) > 0.95 ? 1.0 : 0.0;
            double hy = Math.abs(ny) > 0.95 ? 0.0 : 1.0;
            double ux = hy * nz - 0.0 * ny;
            double uy = 0.0 * nx - hx * nz;
            double uz = hx * ny - hy * nx;
            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul;
            uy /= ul;
            uz /= ul;
            double vx = ny * uz - nz * uy;
            double vy = nz * ux - nx * uz;
            double vz = nx * uy - ny * ux;
            return new Plane(ux, uy, uz, vx, vy, vz);
        }

        /** The point {@code across} along u and {@code along} along v from a centre, into {@code out}. */
        public void at(double cx, double cy, double cz, double across, double along, double[] out) {
            out[0] = cx + ux * across + vx * along;
            out[1] = cy + uy * across + vy * along;
            out[2] = cz + uz * across + vz * along;
        }
    }

    /**
     * A path through recorded positions (x, y, z back to back, oldest first): {@code t} 0 at the oldest, 1 at the
     * newest, straight between them. At least two positions are needed (fewer read as the first two).
     */
    public static Path through(double[] points, int count) {
        int usable = Math.max(2, Math.min(count, points.length / 3));
        return (t, out) -> {
            double place = (Double.isFinite(t) ? Math.max(0.0, Math.min(1.0, t)) : 0.0) * (usable - 1);
            int index = Math.min(usable - 2, (int) Math.floor(place));
            double within = place - index;
            for (int axis = 0; axis < 3; axis++) {
                out[axis] = points[index * 3 + axis] + (points[(index + 1) * 3 + axis] - points[index * 3 + axis])
                        * within;
            }
        };
    }

    /** How many segments a ring of this radius is drawn with. */
    public static int ringSteps(double radius) {
        if (!(radius > 0.0) || !Double.isFinite(radius)) {
            return MIN_RING_STEPS;
        }
        return Math.max(MIN_RING_STEPS, Math.min(MAX_STEPS, (int) Math.ceil(radius * STEPS_PER_BLOCK)));
    }

    // ------------------------------------------------------------------------------------------ Ribbons.

    /**
     * A ribbon of water along a path: a see-through body {@code width} wide, a lighter sheen down its middle and a
     * thin bright highlight, all coloured from {@code start} to {@code end} along it. With {@code taper} it thins
     * and fades at both ends (a ribbon in the air); without it, it keeps its width (a band on a shape).
     *
     * @param steps segments, at most {@link #MAX_STEPS}
     * @param alpha the body's opacity at its fullest, 0..1
     */
    public static void band(FxGeometry.Writer writer, Path path, int steps, float width, int start, int end,
                            float alpha, boolean taper) {
        band(writer, path, steps, width, start, end, alpha, taper, 1.0f);
    }

    /**
     * A ribbon of water like {@link #band(FxGeometry.Writer, Path, int, float, int, int, float, boolean)}, its sheen
     * and highlight at {@code shine} of their usual strength (0 for a plain see-through body: for ribbons laid
     * side by side into a sheet, where a highlight on each would stripe it).
     */
    public static void band(FxGeometry.Writer writer, Path path, int steps, float width, int start, int end,
                            float alpha, boolean taper, float shine) {
        if (!(width > 0.0f) || !(alpha > 0.0f)) {
            return;
        }
        boolean body = writer.accepts(FxEffect.Material.TRANSLUCENT);
        float lit = Float.isFinite(shine) ? Math.max(0.0f, Math.min(1.0f, shine)) : 1.0f;
        boolean sheen = lit > 0.0f && writer.accepts(FxEffect.Material.ADDITIVE);
        boolean highlight = lit > 0.0f && writer.accepts(FxEffect.Material.EMISSIVE);
        if (!body && !sheen && !highlight) {
            return;
        }
        int count = Math.max(1, Math.min(MAX_STEPS, steps));
        double[] previous = new double[3];
        double[] point = new double[3];
        path.point(0.0, previous);
        float previousShape = taper ? 0.0f : 1.0f;
        for (int index = 1; index <= count; index++) {
            double t = index / (double) count;
            path.point(t, point);
            float shape = taper ? (float) Math.sqrt(Math.max(0.0, Math.sin(Math.PI * t))) : 1.0f;
            double tPrevious = (index - 1) / (double) count;
            int colorA = Colors.mix(start, end, (float) tPrevious);
            int colorB = Colors.mix(start, end, (float) t);
            if (body) {
                writer.segment(previous[0], previous[1], previous[2], width * Math.max(0.15f, previousShape),
                        Colors.alpha(colorA, alpha * BODY * previousShape), point[0], point[1], point[2],
                        width * Math.max(0.15f, shape), Colors.alpha(colorB, alpha * BODY * shape),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
            if (sheen) {
                writer.segment(previous[0], previous[1], previous[2], width * 0.55f * previousShape,
                        Colors.alpha(Colors.mix(colorA, Colors.PEARL, 0.35f), alpha * SHEEN * lit * previousShape),
                        point[0], point[1], point[2], width * 0.55f * shape,
                        Colors.alpha(Colors.mix(colorB, Colors.PEARL, 0.35f), alpha * SHEEN * lit * shape),
                        FxEffect.Material.ADDITIVE, 1.0f);
            }
            if (highlight) {
                float thin = Math.max(0.03f, width * 0.06f);
                writer.segment(previous[0], previous[1], previous[2], thin * previousShape,
                        Colors.alpha(Colors.mix(colorA, Colors.PEARL, 0.3f), alpha * HIGHLIGHT * lit * previousShape),
                        point[0], point[1], point[2], thin * shape,
                        Colors.alpha(Colors.mix(colorB, Colors.PEARL, 0.3f), alpha * HIGHLIGHT * lit * shape),
                        FxEffect.Material.EMISSIVE, HIGHLIGHT_GLOW);
            }
            double[] swap = previous;
            previous = point;
            point = swap;
            previousShape = shape;
        }
    }

    /**
     * A thin line along a path in one material, coloured from {@code start} to {@code end} (alphas included).
     */
    public static void line(FxGeometry.Writer writer, Path path, int steps, float width, int start, int end,
                            FxEffect.Material material, float glow) {
        if (!(width > 0.0f) || !writer.accepts(material) || ((start >>> 24) == 0 && (end >>> 24) == 0)) {
            return;
        }
        int count = Math.max(1, Math.min(MAX_STEPS, steps));
        double[] previous = new double[3];
        double[] point = new double[3];
        path.point(0.0, previous);
        for (int index = 1; index <= count; index++) {
            double t = index / (double) count;
            path.point(t, point);
            writer.segment(previous[0], previous[1], previous[2], width,
                    Colors.mix(start, end, (float) ((index - 1) / (double) count)), point[0], point[1], point[2],
                    width, Colors.mix(start, end, (float) t), material, glow);
            double[] swap = previous;
            previous = point;
            point = swap;
        }
    }

    /**
     * A ring that wobbles like a liquid surface: {@code radius} out from a centre in a plane, pushed in and out by
     * {@code wobble} blocks in {@code waves} waves that travel round it with {@code phase}; only {@code arc} of it
     * (0..1) is drawn, starting at {@code turn} radians.
     */
    public static Path ring(double cx, double cy, double cz, Plane plane, double radius, double wobble, int waves,
                            double phase, double turn, double arc) {
        double sweep = TAU * Math.max(0.0, Math.min(1.0, arc));
        return (t, out) -> {
            double angle = turn + sweep * t;
            double reach = radius + wobble * Math.sin(angle * waves + phase);
            plane.at(cx, cy, cz, Math.cos(angle) * reach, Math.sin(angle) * reach, out);
        };
    }

    /** A spiral in a plane from {@code inner} to {@code outer} blocks over {@code turns} turns, starting at turn. */
    public static Path spiral(double cx, double cy, double cz, Plane plane, double inner, double outer, double turns,
                              double turn) {
        return (t, out) -> {
            double angle = turn + TAU * turns * t;
            double reach = inner + (outer - inner) * t;
            plane.at(cx, cy, cz, Math.cos(angle) * reach, Math.sin(angle) * reach, out);
        };
    }

    /**
     * A helix of water climbing round a vertical axis: {@code turns} turns over {@code height}, narrowing by a
     * quarter towards its top, turned by {@code turn} radians.
     */
    public static Path helix(double cx, double cy, double cz, double radius, double height, double turns,
                             double turn) {
        return (t, out) -> {
            double angle = turn + TAU * turns * t;
            double reach = radius * (1.0 - 0.25 * t);
            out[0] = cx + Math.cos(angle) * reach;
            out[1] = cy + height * t;
            out[2] = cz + Math.sin(angle) * reach;
        };
    }

    /**
     * A stream pouring from a top point to a bottom point: it leaves the top along {@code (sx, 0, sz)} (blocks),
     * falls ever more steeply and sways a little with time.
     */
    public static Path pour(double ax, double ay, double az, double bx, double by, double bz, double sx, double sz,
                            double time, long seed) {
        double phase = UltimateShapes.noise(seed, 1) * TAU;
        return (t, out) -> {
            // Out first, then down: the horizontal part leads, like water leaving a lip.
            double flat = Math.sqrt(t);
            double sway = Math.sin(time * 2.3 + t * 5.0 + phase) * 0.12 * t;
            out[0] = ax + (bx - ax) * flat + sx * Math.sin(Math.PI * t) + sway;
            out[1] = ay + (by - ay) * t * t;
            out[2] = az + (bz - az) * flat + sz * Math.sin(Math.PI * t) - sway;
        };
    }

    // --------------------------------------------------------------------------------------- Membranes.

    /**
     * A soap membrane stretched in a plane: a faint see-through film, a rainbow sheen in flowing rings, spiral
     * swirls running over it and a bright rim. {@code rings} is how many sheen rings it has (2 to 8).
     *
     * @param time  seconds, for the sheen's flow and the swirl's turning
     * @param alpha its opacity at the rim, 0..1 (the film itself stays far fainter)
     */
    public static void membrane(FxGeometry.Writer writer, double cx, double cy, double cz, Plane plane,
                                double radius, double time, float alpha, int rings, int swirls, long seed) {
        if (!(radius > 0.05) || !(alpha > 0.0f)) {
            return;
        }
        int count = Math.max(2, Math.min(8, rings));
        double spacing = radius / count;
        // The film itself: a filled, faintly tinted surface whose colours drift with the sheen.
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            writer.glow(cx, cy, cz, (float) (spacing * 1.8), Colors.alpha(Colors.mix(Colors.SKY, Colors.soap(time
                    * 0.1), 0.4f), alpha * 0.3f), FxEffect.Material.TRANSLUCENT, 0.0f);
            for (int ring = 1; ring <= count; ring++) {
                double reach = spacing * (ring - 0.5);
                int tint = Colors.mix(Colors.SKY, Colors.soap(time * 0.1 + ring * 0.19 + UltimateShapes.noise(seed,
                        ring) * 0.3), 0.55f);
                line(writer, ring(cx, cy, cz, plane, reach, spacing * 0.1, 3, time * 0.9 + ring, 0.0, 1.0),
                        ringSteps(reach), (float) (spacing * 1.2), Colors.alpha(tint, alpha * 0.28f),
                        Colors.alpha(Colors.mix(tint, Colors.soap(time * 0.1 + ring * 0.19 + 0.4), 0.5f),
                                alpha * 0.28f), FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
        if (writer.accepts(FxEffect.Material.ADDITIVE)) {
            for (int ring = 1; ring <= count; ring++) {
                double reach = spacing * (ring - 0.25);
                double flow = time * 0.12 + ring * 0.17 + UltimateShapes.noise(seed, ring) * 0.3;
                int color = Colors.alpha(Colors.soap(flow), alpha * 0.14f);
                int next = Colors.alpha(Colors.soap(flow + 0.35), alpha * 0.14f);
                line(writer, ring(cx, cy, cz, plane, reach, spacing * 0.18, 3, time * 0.9 + ring, time * 0.2, 1.0),
                        ringSteps(reach), (float) (spacing * 0.7), color, next, FxEffect.Material.ADDITIVE, 1.0f);
            }
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            for (int swirl = 0; swirl < Math.max(0, swirls); swirl++) {
                double turn = time * 0.6 + swirl * TAU / Math.max(1, swirls);
                line(writer, spiral(cx, cy, cz, plane, radius * 0.08, radius * 0.92, 0.85, turn), 20,
                        (float) Math.max(0.03, radius * 0.01), Colors.alpha(Colors.soap(time * 0.1 + swirl * 0.3),
                                0.0f), Colors.alpha(Colors.soap(time * 0.1 + swirl * 0.3 + 0.5), alpha * 0.18f),
                        FxEffect.Material.EMISSIVE, HIGHLIGHT_GLOW);
            }
            line(writer, ring(cx, cy, cz, plane, radius, radius * 0.015, 5, time * 1.3, time * 0.4, 1.0),
                    ringSteps(radius), (float) Math.max(0.04, radius * 0.015), Colors.alpha(Colors.soap(time * 0.15),
                            alpha * 0.45f), Colors.alpha(Colors.soap(time * 0.15 + 0.5), alpha * 0.45f),
                    FxEffect.Material.EMISSIVE, HIGHLIGHT_GLOW);
        }
    }

    /**
     * A flat see-through pool: concentric bands of {@code color} from the centre out to {@code radius}, a little
     * fainter towards the edge, with a thin wet rim.
     */
    public static void pool(FxGeometry.Writer writer, double cx, double cy, double cz, double radius, int color,
                            float alpha, int bands) {
        if (!(radius > 0.05) || !(alpha > 0.0f)) {
            return;
        }
        int count = Math.max(1, Math.min(8, bands));
        double spacing = radius / count;
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            writer.glow(cx, cy, cz, (float) (spacing * 1.6), Colors.alpha(color, alpha * 0.6f),
                    FxEffect.Material.TRANSLUCENT, 0.0f);
            for (int band = 1; band <= count; band++) {
                double reach = spacing * (band - 0.4);
                float fade = 1.0f - 0.45f * band / count;
                line(writer, ring(cx, cy, cz, Plane.GROUND, reach, 0.0, 0, 0.0, 0.0, 1.0), ringSteps(reach),
                        (float) (spacing * 1.2), Colors.alpha(color, alpha * 0.55f * fade),
                        Colors.alpha(color, alpha * 0.55f * fade), FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
        if (writer.accepts(FxEffect.Material.ADDITIVE)) {
            line(writer, ring(cx, cy + 0.01, cz, Plane.GROUND, radius, radius * 0.02, 6, cx + cz, 0.0, 1.0),
                    ringSteps(radius), 0.12f, Colors.alpha(Colors.mix(color, Colors.PEARL, 0.5f), alpha * 0.35f),
                    Colors.alpha(Colors.mix(color, Colors.PEARL, 0.5f), alpha * 0.35f), FxEffect.Material.ADDITIVE,
                    1.0f);
        }
    }

    /**
     * Ripples spreading over a surface: {@code count} rings travelling from the centre to {@code radius} every
     * {@code period} seconds, fading as they go, each wobbling by {@code wobble} of its radius.
     */
    public static void ripples(FxGeometry.Writer writer, double cx, double cy, double cz, Plane plane, double radius,
                               int count, double time, double period, double wobble, int color, float alpha,
                               long seed) {
        if (!(radius > 0.05) || !(alpha > 0.0f) || count <= 0 || !(period > 0.0)) {
            return;
        }
        for (int ripple = 0; ripple < count; ripple++) {
            double share = time / period + ripple / (double) count;
            share -= Math.floor(share);
            double reach = radius * share;
            if (reach < 0.1) {
                continue;
            }
            float life = (float) (Math.sin(Math.PI * share));
            Path path = ring(cx, cy, cz, plane, reach, reach * wobble, 4 + ripple % 3,
                    time * 1.7 + UltimateShapes.noise(seed, ripple) * TAU, 0.0, 1.0);
            line(writer, path, ringSteps(reach), (float) Math.max(0.04, radius * 0.012),
                    Colors.alpha(color, alpha * 0.7f * life), Colors.alpha(color, alpha * 0.7f * life),
                    FxEffect.Material.EMISSIVE, HIGHLIGHT_GLOW);
            line(writer, path, ringSteps(reach), (float) Math.max(0.15, radius * 0.05),
                    Colors.alpha(Colors.mix(color, Colors.PEARL, 0.3f), alpha * 0.25f * life),
                    Colors.alpha(Colors.mix(color, Colors.PEARL, 0.3f), alpha * 0.25f * life),
                    FxEffect.Material.TRANSLUCENT, 0.0f);
        }
    }

    // ----------------------------------------------------------------------------------------- Foam.

    /**
     * Foam along a path: {@code count} soft white clumps of mixed sizes up to {@code size} blocks, jittered
     * {@code spread} blocks off the path and bubbling (their sizes breathe with time).
     */
    public static void foam(FxGeometry.Writer writer, Path path, int count, double size, double spread,
                            float alpha, double time, long seed) {
        foamTinted(writer, path, count, size, spread, Colors.PEARL, alpha, time, seed);
    }

    /** Foam like {@link #foam} in another colour (the abyss's pale violet foam). */
    public static void foamTinted(FxGeometry.Writer writer, Path path, int count, double size, double spread,
                                  int tint, float alpha, double time, long seed) {
        if (count <= 0 || !(size > 0.0) || !(alpha > 0.0f)) {
            return;
        }
        boolean body = writer.accepts(FxEffect.Material.TRANSLUCENT);
        boolean light = writer.accepts(FxEffect.Material.ADDITIVE);
        if (!body && !light) {
            return;
        }
        double[] point = new double[3];
        for (int clump = 0; clump < count; clump++) {
            double t = (clump + UltimateShapes.noise(seed, clump * 4)) / count;
            path.point(Math.min(1.0, t), point);
            double x = point[0] + (UltimateShapes.noise(seed, clump * 4 + 1) - 0.5) * spread;
            double y = point[1] + UltimateShapes.noise(seed, clump * 4 + 2) * spread * 0.3;
            double z = point[2] + (UltimateShapes.noise(seed, clump * 4 + 3) - 0.5) * spread;
            float breathe = 0.85f + 0.15f * (float) Math.sin(time * 3.0 + clump * 1.7);
            float clumpSize = (float) (size * (0.45 + 0.55 * UltimateShapes.noise(seed, clump * 4 + 5)) * breathe);
            if (body) {
                writer.glow(x, y, z, clumpSize, Colors.alpha(tint, alpha * 0.55f), FxEffect.Material.TRANSLUCENT,
                        0.0f);
            }
            if (light) {
                writer.glow(x, y + clumpSize * 0.15, z, clumpSize * 0.45f, Colors.alpha(tint, alpha * 0.25f),
                        FxEffect.Material.ADDITIVE, 1.0f);
            }
        }
    }

    // ------------------------------------------------------------------------------------- Splashes.

    /**
     * A wall of water spreading out: a ring {@code radius} out, {@code height} tall, its foot deep blue, its crest
     * pearl foam, built of {@code count} upright strips with a bright crest line and foam along the top. It grows
     * ragged towards its crest.
     */
    public static void wall(FxGeometry.Writer writer, double cx, double cy, double cz, double radius, double height,
                            int count, int body, float alpha, double time, long seed) {
        wall(writer, cx, cy, cz, radius, height, count, body, Colors.PEARL, alpha, time, seed);
    }

    /** A wall of water like {@link #wall} with its crest and foam in {@code crest} (the abyss's violet foam). */
    public static void wall(FxGeometry.Writer writer, double cx, double cy, double cz, double radius, double height,
                            int count, int body, int crest, float alpha, double time, long seed) {
        if (!(radius > 0.1) || !(height > 0.02) || count <= 0 || !(alpha > 0.0f)) {
            return;
        }
        double strip = TAU * radius / count;
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            for (int index = 0; index < count; index++) {
                double angle = index * TAU / count;
                double rise = height * (0.7 + 0.3 * Math.sin(angle * 5.0 + time * 4.0 + seed));
                double lean = 1.0 + 0.06 * rise / Math.max(0.1, radius);
                writer.segment(cx + Math.cos(angle) * radius, cy, cz + Math.sin(angle) * radius,
                        (float) (strip * 1.3), Colors.alpha(body, alpha * 0.45f),
                        cx + Math.cos(angle) * radius * lean, cy + rise, cz + Math.sin(angle) * radius * lean,
                        (float) (strip * 0.9), Colors.alpha(crest, alpha * 0.3f),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
        line(writer, ring(cx, cy + height * 0.85, cz, Plane.GROUND, radius * 1.01, height * 0.08, 5, time * 4.0,
                        0.0, 1.0), ringSteps(radius), (float) Math.max(0.05, height * 0.05),
                Colors.alpha(crest, alpha * 0.7f), Colors.alpha(Colors.mix(crest, body, 0.3f), alpha * 0.7f),
                FxEffect.Material.EMISSIVE, HIGHLIGHT_GLOW);
        foamTinted(writer, ring(cx, cy + height * 0.9, cz, Plane.GROUND, radius, 0.0, 0, 0.0, 0.0, 1.0), count,
                Math.max(0.3, height * 0.35), height * 0.3, crest, alpha * 0.8f, time, seed + 3);
    }

    /**
     * A splash crown: {@code count} jets leaping out and up from a ring of {@code radius}, {@code share} of the way
     * through their flight (they rise, arc over and fall back to the ground), each with a drop at its tip.
     */
    public static void crown(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                             double height, double share, int count, int body, float alpha, long seed) {
        crown(writer, cx, cy, cz, radius, height, share, count, body, Colors.PEARL, alpha, seed);
    }

    /** A splash crown like {@link #crown} with its tips and drops in {@code tip}. */
    public static void crown(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                             double height, double share, int count, int body, int tip, float alpha, long seed) {
        if (count <= 0 || !(height > 0.0) || !(share > 0.0) || share >= 1.0 || !(alpha > 0.0f)) {
            return;
        }
        float life = (float) (1.0 - share * share);
        for (int jet = 0; jet < count; jet++) {
            double angle = jet * TAU / count + UltimateShapes.noise(seed, jet) * 0.5;
            double reach = radius * (0.25 + 0.35 * UltimateShapes.noise(seed, jet + 50));
            double lift = height * (0.6 + 0.4 * UltimateShapes.noise(seed, jet + 100));
            double ca = Math.cos(angle);
            double sa = Math.sin(angle);
            Path arc = (t, out) -> {
                double s = share * t;
                out[0] = cx + ca * (radius + reach * s);
                out[1] = cy + lift * 4.0 * s * (1.0 - s);
                out[2] = cz + sa * (radius + reach * s);
            };
            band(writer, arc, 8, (float) Math.max(0.25, radius * 0.12), body, tip, alpha * life, false);
            if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
                double[] end = new double[3];
                arc.point(1.0, end);
                writer.glow(end[0], end[1], end[2], (float) Math.max(0.2, radius * 0.1),
                        Colors.alpha(tip, alpha * 0.6f * life), FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
    }

    // -------------------------------------------------------------------------------------- Bubbles.

    /**
     * Bubbles rising through a column {@code radius} wide and {@code height} tall, over and over: each starts small
     * at the bottom, swells as it rises, wobbles and fades out at the top.
     *
     * @param speed blocks per second
     * @param size  the largest bubble's size, blocks
     * @param tint  the film's tint (white leaves it as soap)
     */
    public static void rising(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                              double height, int count, double time, double speed, double size, int tint,
                              float alpha, long seed) {
        if (count <= 0 || !(height > 0.0) || !(alpha > 0.0f) || !writer.accepts(FxEffect.Material.IRIDESCENT)) {
            return;
        }
        for (int bubble = 0; bubble < count; bubble++) {
            double own = 0.7 + 0.6 * UltimateShapes.noise(seed, bubble * 3);
            double climb = time * speed * own / height + UltimateShapes.noise(seed, bubble * 3 + 1);
            double share = climb - Math.floor(climb);
            double angle = UltimateShapes.noise(seed, bubble * 3 + 2) * TAU + share * 2.0;
            double reach = radius * Math.sqrt(UltimateShapes.noise(seed, bubble * 3 + 7));
            double wobble = Math.sin(time * 3.0 + bubble) * radius * 0.08;
            float fade = (float) Math.min(1.0, Math.min(share * 6.0, (1.0 - share) * 4.0));
            float bubbleSize = (float) (size * (0.35 + 0.65 * share) * (0.5 + 0.5 * UltimateShapes.noise(seed,
                    bubble * 3 + 11)));
            writer.bubble(cx + Math.cos(angle) * reach + wobble, cy + height * share, cz + Math.sin(angle) * reach,
                    bubbleSize, Colors.alpha(tint, alpha * fade), bubble);
        }
    }

    /**
     * Big bubbles bursting out of a point: {@code count} fly out on floating arcs at about {@code speed} blocks per
     * second; after {@code splitAge} seconds each splits into three small ones that fly apart with a pop of light.
     * Everything fades out by {@code life} seconds.
     */
    public static void burst(FxGeometry.Writer writer, double cx, double cy, double cz, int count, double age,
                             double speed, double size, double splitAge, double life, int tint, float alpha,
                             long seed) {
        if (count <= 0 || !(age >= 0.0) || age >= life || !(alpha > 0.0f)) {
            return;
        }
        float fade = (float) Math.min(1.0, (life - age) / (life * 0.35));
        double[] at = new double[3];
        for (int bubble = 0; bubble < count; bubble++) {
            double theta = UltimateShapes.noise(seed, bubble * 5) * TAU;
            double up = 0.2 + 0.8 * UltimateShapes.noise(seed, bubble * 5 + 1);
            double out = Math.sqrt(Math.max(0.0, 1.0 - up * up));
            double v = speed * (0.6 + 0.4 * UltimateShapes.noise(seed, bubble * 5 + 2));
            float bubbleSize = (float) (size * (0.6 + 0.4 * UltimateShapes.noise(seed, bubble * 5 + 3)));
            boolean splits = UltimateShapes.noise(seed, bubble * 5 + 4) < 0.6;
            if (!splits || age < splitAge) {
                drift(cx, cy, cz, theta, up, out, v, age, at);
                if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                    writer.bubble(at[0], at[1], at[2], bubbleSize, Colors.alpha(tint, alpha * fade), bubble);
                }
                continue;
            }
            drift(cx, cy, cz, theta, up, out, v, splitAge, at);
            double since = age - splitAge;
            if (since < 0.15 && writer.accepts(FxEffect.Material.ADDITIVE)) {
                writer.glow(at[0], at[1], at[2], bubbleSize * 1.4f,
                        Colors.alpha(Colors.soap(bubble * 0.21), alpha * (float) (1.0 - since / 0.15) * 0.6f),
                        FxEffect.Material.ADDITIVE, 1.0f);
            }
            if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                for (int piece = 0; piece < 3; piece++) {
                    double spread = theta + (piece - 1) * 1.1;
                    double px = at[0] + Math.cos(spread) * v * 0.45 * since;
                    double py = at[1] + (0.6 + 0.4 * piece) * since * 1.2;
                    double pz = at[2] + Math.sin(spread) * v * 0.45 * since;
                    writer.bubble(px, py, pz, bubbleSize * 0.38f, Colors.alpha(tint, alpha * fade),
                            bubble * 3 + piece);
                }
            }
        }
    }

    /** Where a floating bubble is after {@code age} seconds: it slows as it goes and drifts up. */
    private static void drift(double cx, double cy, double cz, double theta, double up, double out, double speed,
                              double age, double[] into) {
        // Drag: distance = v (1 - e^{-k t}) / k, with k = 1.6 per second.
        double travel = speed * (1.0 - Math.exp(-1.6 * age)) / 1.6;
        into[0] = cx + Math.cos(theta) * out * travel;
        into[1] = cy + up * travel + 0.6 * age;
        into[2] = cz + Math.sin(theta) * out * travel;
    }
}
