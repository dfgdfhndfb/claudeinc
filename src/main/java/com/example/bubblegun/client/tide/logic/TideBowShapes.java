package com.example.bubblegun.client.tide.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.Colors;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.LayerSpec;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.client.ultimate.logic.WaterShapes;

/**
 * The Divine Tidebreaker's arrow, drawn on the nocked arrow and on its flights: the five charge stages, each adding
 * its layer to the ones before (condensation beading on the shaft; a soap sheath and small bubbles; the arrow
 * swelling, water flowing inside it and rings round it; a dense core, water swirling round the shaft and big rainbow
 * membranes; the divine awakening's halo and rays), the three arrows' trails (the tide arrow's thin rainbow
 * ribbon, the prismatic tide's rainbow shell, the abyssal pierce's narrow energy line) and the full-charge spear's
 * long layered trail with orbiting bubbles, water rings along its path and a glow growing at its head.
 *
 * <p>The draw's water flame round the bow ({@code TideCorona}) stays as it is; these layers sit on the arrow. Pure:
 * every shape is a function of its numbers and a time.
 */
public final class TideBowShapes {

    /** The five charge stages (docs/TIDE_WEAPONS.md), in order. */
    public static final int CONDENSATION = 0;
    public static final int BUBBLE_FORMATION = 1;
    public static final int TIDAL_COMPRESSION = 2;
    public static final int ABYSSAL_PRESSURE = 3;
    public static final int DIVINE_AWAKENING = 4;
    /** How many charge stages there are. */
    public static final int STAGES = 5;

    /** Condensation: drops drawn in from 0.6 blocks, beads along the shaft. */
    public static final LayerSpec CONDENSE = new LayerSpec(0.8f, 0.06f, 0.0f, 0.75f, 1.0f, Colors.SKY, 0.6f, 10.0f);
    /** The soap sheath: bubbles along the shaft. */
    public static final LayerSpec SHEATH = new LayerSpec(1.0f, 0.09f, 0.0f, 0.75f, 1.0f, 0xFFFFFFFF, 1.0f, 9.0f);
    /** The swelling arrow: its body up to 0.16 blocks thick, water flowing in it, rings round it. */
    public static final LayerSpec SWELL = new LayerSpec(0.6f, 0.16f, 2.4f, 0.7f, 1.3f, Colors.TURQUOISE, 0.12f,
            3.0f);
    /** The dense core and swirling water; the rainbow membranes 0.45 blocks across. */
    public static final LayerSpec CORE = new LayerSpec(1.0f, 0.22f, 7.0f, 0.75f, 1.8f, Colors.SKY, 0.45f, 2.0f);
    /** The divine awakening's halo and rays. */
    public static final LayerSpec DIVINE = new LayerSpec(1.0f, 0.7f, 1.2f, 0.7f, 1.8f, Colors.PEARL, 0.7f, 8.0f);
    /** The arrows' trails: tide (thin rainbow), prismatic (rainbow shell), abyssal (narrow energy). */
    public static final LayerSpec TRAIL = new LayerSpec(1.0f, 0.12f, 0.0f, 0.7f, 1.4f, Colors.CYAN, 1.0f, 0.0f);
    /** The full-charge spear's trail: 0.9 blocks wide, rings every 3 blocks, a glow growing to 1.4 blocks. */
    public static final LayerSpec SPEAR = new LayerSpec(1.0f, 0.9f, 6.0f, 0.75f, 1.6f, Colors.TURQUOISE, 1.4f,
            3.0f);

    /** The arrows' looks, by the stage at release. */
    public enum Arrow {
        /** Up to 40 %: a thin rainbow trail. */
        TIDE,
        /** 40–80 %: a rainbow-shelled trail. */
        PRISMATIC,
        /** 80–99 %: a narrow dark energy trail. */
        ABYSSAL
    }

    private static final double TAU = Math.PI * 2.0;

    private TideBowShapes() {
    }

    /**
     * The nocked arrow's charge, from its tail (the nock) to its head.
     *
     * @param stage  the charge stage, {@link #CONDENSATION} to {@link #DIVINE_AWAKENING}
     * @param within how far through that stage the charge is, 0..1
     * @param full   whether the charge is full and held (the last stage pulses)
     */
    public static void charge(FxGeometry.Writer writer, double tx, double ty, double tz, double hx, double hy,
                              double hz, int stage, double within, boolean full, double time, ExpansionDetail detail,
                              long seed, float fade) {
        int reached = Math.max(CONDENSATION, Math.min(DIVINE_AWAKENING, stage));
        double share = Math.max(0.0, Math.min(1.0, within));
        double dx = hx - tx;
        double dy = hy - ty;
        double dz = hz - tz;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(length > 1.0e-4) || !(fade > 0.0f)) {
            return;
        }
        WaterShapes.Path shaft = (t, out) -> {
            out[0] = tx + dx * t;
            out[1] = ty + dy * t;
            out[2] = tz + dz * t;
        };
        WaterShapes.Plane across = WaterShapes.Plane.across(dx, dy, dz);
        // Condensation: always under the rest, drops beading on the shaft and drops drawn in.
        condensation(writer, shaft, across, length, reached == CONDENSATION ? share : 1.0, time, detail, seed, fade);
        if (reached >= BUBBLE_FORMATION) {
            sheath(writer, shaft, across, reached == BUBBLE_FORMATION ? share : 1.0, time, detail, seed, fade);
        }
        if (reached >= TIDAL_COMPRESSION) {
            swell(writer, shaft, across, length, reached == TIDAL_COMPRESSION ? share : 1.0, time, detail, fade);
        }
        if (reached >= ABYSSAL_PRESSURE) {
            core(writer, hx, hy, hz, shaft, across, reached == ABYSSAL_PRESSURE ? share : 1.0, time, detail, seed,
                    fade);
        }
        if (reached == DIVINE_AWAKENING) {
            double pulse = full ? 0.85 + 0.15 * Math.sin(time * 8.0) : 1.0;
            divine(writer, hx, hy, hz, across, share * pulse, time, detail, seed, fade);
        }
    }

    private static void condensation(FxGeometry.Writer writer, WaterShapes.Path shaft, WaterShapes.Plane across,
                                     double length, double share, double time, ExpansionDetail detail, long seed,
                                     float fade) {
        if (!writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            return;
        }
        int drops = detail.count((int) CONDENSE.childRate(), 3);
        double[] at = new double[3];
        for (int drop = 0; drop < drops; drop++) {
            double along = (drop + 0.5) / drops;
            shaft.point(along, at);
            double phase = (time / CONDENSE.seconds() + UltimateShapes.noise(seed, drop)) % 1.0;
            double reach = CONDENSE.radius() * (1.0 - phase) * (1.0 - 0.6 * share);
            double angle = UltimateShapes.noise(seed, drop + 40) * TAU + phase;
            double ox = (across.ux() * Math.cos(angle) + across.vx() * Math.sin(angle)) * reach;
            double oy = (across.uy() * Math.cos(angle) + across.vy() * Math.sin(angle)) * reach;
            double oz = (across.uz() * Math.cos(angle) + across.vz() * Math.sin(angle)) * reach;
            writer.glow(at[0] + ox, at[1] + oy, at[2] + oz, CONDENSE.scale() * (1.0f + (float) share),
                    Colors.alpha(Colors.SKY, detail.alpha(CONDENSE.alpha() * fade * (float) Math.min(1.0,
                            phase * 4.0))), FxEffect.Material.TRANSLUCENT, 0.0f);
            if (UltimateShapes.noise(seed, drop + 80) < share) {
                writer.glow(at[0], at[1], at[2], (float) (0.05 + 0.03 * length), Colors.alpha(Colors.PEARL,
                        detail.alpha(0.7f * fade)), FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
    }

    private static void sheath(FxGeometry.Writer writer, WaterShapes.Path shaft, WaterShapes.Plane across,
                               double share, double time, ExpansionDetail detail, long seed, float fade) {
        WaterShapes.band(writer, shaft, 6, SHEATH.scale() * 2.0f, Colors.SKY, Colors.TURQUOISE,
                detail.alpha(0.5f * fade * (float) share), false, 0.3f);
        if (!writer.accepts(FxEffect.Material.IRIDESCENT)) {
            return;
        }
        int bubbles = detail.count((int) SHEATH.childRate(), 3);
        double[] at = new double[3];
        for (int bubble = 0; bubble < bubbles; bubble++) {
            if ((bubble + 0.5) / bubbles > share * 1.2) {
                continue;
            }
            shaft.point((bubble + 0.5) / bubbles, at);
            double drift = (time * 0.7 + UltimateShapes.noise(seed, bubble + 120)) % 1.0;
            double angle = bubble * 2.3 + time;
            double off = 0.05 + 0.25 * drift;
            writer.bubble(at[0] + across.ux() * Math.cos(angle) * off, at[1] + 0.3 * drift
                            + across.uy() * Math.cos(angle) * off, at[2] + across.uz() * Math.cos(angle) * off,
                    SHEATH.scale() * (1.0f - 0.5f * (float) drift), Colors.alpha(0xFFFFFFFF,
                            detail.alpha(SHEATH.alpha() * fade * (float) (1.0 - drift))), bubble);
        }
    }

    private static void swell(FxGeometry.Writer writer, WaterShapes.Path shaft, WaterShapes.Plane across,
                              double length, double share, double time, ExpansionDetail detail, float fade) {
        float width = (float) (SWELL.scale() * (0.5 + 0.5 * share));
        WaterShapes.band(writer, shaft, 8, width, Colors.DEEP, Colors.CYAN, detail.alpha(SWELL.alpha() * fade),
                false, 0.2f);
        // Water flowing inside it: bright dashes running from the nock to the head.
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            double[] a = new double[3];
            double[] b = new double[3];
            int dashes = 3;
            for (int dash = 0; dash < dashes; dash++) {
                double at = (time * SWELL.speed() / Math.max(0.2, length) + dash / (double) dashes) % 1.0;
                shaft.point(at, a);
                shaft.point(Math.min(1.0, at + 0.12), b);
                writer.segment(a[0], a[1], a[2], width * 0.25f, Colors.alpha(Colors.SKY, 0.0f), b[0], b[1], b[2],
                        width * 0.35f, Colors.alpha(Colors.SKY, detail.alpha(0.6f * fade)), FxEffect.Material.EMISSIVE,
                        SWELL.intensity());
            }
        }
        int rings = detail.count((int) SWELL.childRate(), 1);
        double[] at = new double[3];
        for (int ring = 0; ring < rings; ring++) {
            double place = ((ring + 0.5) / rings + time * 0.3) % 1.0;
            shaft.point(place, at);
            double reach = SWELL.radius() * (0.6 + 0.8 * share) * Math.sin(Math.PI * place);
            WaterShapes.line(writer, WaterShapes.ring(at[0], at[1], at[2], across, Math.max(0.02, reach), 0.0, 0,
                            0.0, time * 3.0, 1.0), WaterShapes.MIN_RING_STEPS, 0.025f,
                    Colors.alpha(Colors.TURQUOISE, detail.alpha(0.7f * fade)), Colors.alpha(Colors.SKY,
                            detail.alpha(0.7f * fade)), FxEffect.Material.EMISSIVE, SWELL.intensity());
        }
    }

    private static void core(FxGeometry.Writer writer, double hx, double hy, double hz, WaterShapes.Path shaft,
                             WaterShapes.Plane across, double share, double time, ExpansionDetail detail, long seed,
                             float fade) {
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            float beat = 0.85f + 0.15f * (float) Math.sin(time * 6.0);
            writer.glow(hx, hy, hz, (float) (CORE.scale() * (0.6 + 0.6 * share) * beat), CORE.color(detail, fade),
                    FxEffect.Material.EMISSIVE, CORE.intensity());
        }
        // Water swirling round the shaft.
        int strands = detail.count((int) CORE.childRate(), 1);
        for (int strand = 0; strand < strands; strand++) {
            double phase = time * CORE.speed() + strand * Math.PI;
            WaterShapes.band(writer, (t, out) -> {
                double[] on = new double[3];
                shaft.point(t, on);
                double angle = phase + t * TAU * 2.0;
                double reach = 0.08 + 0.06 * share;
                out[0] = on[0] + (across.ux() * Math.cos(angle) + across.vx() * Math.sin(angle)) * reach;
                out[1] = on[1] + (across.uy() * Math.cos(angle) + across.vy() * Math.sin(angle)) * reach;
                out[2] = on[2] + (across.uz() * Math.cos(angle) + across.vz() * Math.sin(angle)) * reach;
            }, 16, 0.05f, Colors.TURQUOISE, Colors.SKY, detail.alpha(0.75f * fade), true, 0.5f);
        }
        // Big rainbow membranes round the head.
        if (detail.has(FxQuality.MEDIUM) || share > 0.5) {
            double[] at = new double[3];
            for (int membrane = 0; membrane < 2; membrane++) {
                shaft.point(0.72 + 0.18 * membrane, at);
                WaterShapes.membrane(writer, at[0], at[1], at[2], across, CORE.radius() * (0.6 + 0.4 * share)
                                * (1.0 - 0.25 * membrane), time * (membrane == 0 ? 1.0 : -1.0),
                        detail.alpha(CORE.alpha() * fade * (float) share), 3, 0, seed + membrane);
            }
        }
    }

    private static void divine(FxGeometry.Writer writer, double hx, double hy, double hz, WaterShapes.Plane across,
                               double share, double time, ExpansionDetail detail, long seed, float fade) {
        float lit = (float) Math.max(0.0, Math.min(1.0, share)) * fade;
        if (!(lit > 0.0f)) {
            return;
        }
        double reach = DIVINE.radius() * (0.5 + 0.5 * share);
        WaterShapes.line(writer, WaterShapes.ring(hx, hy, hz, across, reach, reach * 0.03, 6, time * 2.0,
                        time * DIVINE.speed(), 1.0), WaterShapes.ringSteps(reach), 0.05f,
                Colors.alpha(Colors.soap(time * 0.2), detail.alpha(0.7f * lit)),
                Colors.alpha(Colors.soap(time * 0.2 + 0.5), detail.alpha(0.7f * lit)), FxEffect.Material.EMISSIVE,
                DIVINE.intensity());
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            int rays = detail.count((int) DIVINE.childRate(), 4);
            for (int ray = 0; ray < rays; ray++) {
                double angle = ray * TAU / rays + time * 0.5;
                double inner = reach * 0.4;
                double outer = reach * (1.2 + 0.3 * Math.sin(time * 5.0 + ray));
                double cx = across.ux() * Math.cos(angle) + across.vx() * Math.sin(angle);
                double cy = across.uy() * Math.cos(angle) + across.vy() * Math.sin(angle);
                double cz = across.uz() * Math.cos(angle) + across.vz() * Math.sin(angle);
                writer.segment(hx + cx * inner, hy + cy * inner, hz + cz * inner, 0.04f,
                        Colors.alpha(Colors.PEARL, detail.alpha(0.6f * lit)), hx + cx * outer, hy + cy * outer,
                        hz + cz * outer, 0.01f, Colors.alpha(Colors.SKY, 0.0f), FxEffect.Material.EMISSIVE,
                        DIVINE.intensity());
            }
        }
        if (writer.accepts(FxEffect.Material.ADDITIVE)) {
            writer.glow(hx, hy, hz, (float) (reach * 1.6), Colors.alpha(Colors.SKY, detail.alpha(0.25f * lit)),
                    FxEffect.Material.ADDITIVE, 1.0f);
        }
        UltimateShapes.orbiters(writer, hx, hy, hz, reach * 0.9, detail.count(6, 3), time * 1.5, 0.12, seed + 5,
                detail.alpha(lit));
    }

    // ------------------------------------------------------------------------------------------- Flights.

    /**
     * An arrow's trail through its recent positions (x, y, z back to back, oldest first): the tide arrow's thin
     * rainbow ribbon with a bubble sheath at its head, the prismatic tide's wider rainbow shell with bubbles shed
     * along it, or the abyssal pierce's narrow dark band round a bright energy line.
     */
    public static void arrowTrail(FxGeometry.Writer writer, double[] path, int points, Arrow arrow, double time,
                                  ExpansionDetail detail, long seed, float fade) {
        int count = Math.min(points, path.length / 3);
        if (count < 2 || !(fade > 0.0f)) {
            return;
        }
        WaterShapes.Path trail = WaterShapes.through(path, count);
        int steps = Math.min(WaterShapes.MAX_STEPS, count * 2);
        float alpha = detail.alpha(TRAIL.alpha() * fade);
        double[] head = new double[3];
        trail.point(1.0, head);
        switch (arrow) {
            case TIDE -> {
                WaterShapes.line(writer, trail, steps, TRAIL.scale() * 0.6f, Colors.alpha(Colors.soap(time * 0.3),
                        0.0f), Colors.alpha(Colors.soap(time * 0.3 + 0.5), alpha * 0.8f), FxEffect.Material.EMISSIVE,
                        TRAIL.intensity());
                WaterShapes.band(writer, trail, steps, TRAIL.scale(), Colors.SKY, Colors.TURQUOISE, alpha * 0.6f,
                        true, 0.0f);
                if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                    writer.bubble(head[0], head[1], head[2], 0.3f, Colors.alpha(0xFFFFFFFF, alpha), (float) seed);
                }
            }
            case PRISMATIC -> {
                for (int band = 0; band < 3; band++) {
                    int color = Colors.soap(time * 0.3 + band * 0.3);
                    WaterShapes.line(writer, trail, steps, TRAIL.scale() * (2.4f - band * 0.6f),
                            Colors.alpha(color, 0.0f), Colors.alpha(color, alpha * (0.35f + 0.15f * band)),
                            band == 2 ? FxEffect.Material.EMISSIVE : FxEffect.Material.TRANSLUCENT,
                            TRAIL.intensity());
                }
                if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                    int bubbles = detail.count(5, 2);
                    double[] at = new double[3];
                    for (int bubble = 0; bubble < bubbles; bubble++) {
                        double t = (bubble + 0.5) / bubbles;
                        trail.point(t, at);
                        writer.bubble(at[0], at[1] + (1.0 - t) * 0.3, at[2], (float) (0.1 + 0.15 * t),
                                Colors.alpha(0xFFFFFFFF, alpha * (float) t), bubble);
                    }
                    writer.bubble(head[0], head[1], head[2], 0.45f, Colors.alpha(0xFFFFFFFF, alpha), (float) seed);
                }
            }
            case ABYSSAL -> {
                WaterShapes.line(writer, trail, steps, TRAIL.scale() * 1.4f, Colors.alpha(Colors.ABYSSAL_BLUE, 0.0f),
                        Colors.alpha(Colors.ABYSSAL_BLUE, alpha * 0.7f), FxEffect.Material.TRANSLUCENT, 0.0f);
                WaterShapes.line(writer, trail, steps, TRAIL.scale() * 0.25f, Colors.alpha(Colors.CYAN, 0.0f),
                        Colors.alpha(Colors.CYAN, alpha), FxEffect.Material.EMISSIVE, TRAIL.intensity() * 1.2f);
                if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                    writer.glow(head[0], head[1], head[2], 0.35f, Colors.alpha(Colors.CYAN, alpha * 0.8f),
                            FxEffect.Material.EMISSIVE, TRAIL.intensity());
                }
            }
        }
    }

    /**
     * The full-charge spear's trail through its recent positions (oldest first): a wide see-through band of water
     * with a lighter core and a thin highlight, bubbles orbiting its path near the head, rings of water standing
     * along it, and a glow at the head that grows with {@code glow} (0..1, how far it has flown).
     */
    public static void spearTrail(FxGeometry.Writer writer, double[] path, int points, double glow, double time,
                                  ExpansionDetail detail, long seed, float fade) {
        int count = Math.min(points, path.length / 3);
        if (count < 2 || !(fade > 0.0f)) {
            return;
        }
        WaterShapes.Path trail = WaterShapes.through(path, count);
        int steps = Math.min(WaterShapes.MAX_STEPS, count * 2);
        float alpha = detail.alpha(SPEAR.alpha() * fade);
        WaterShapes.band(writer, trail, steps, SPEAR.scale(), Colors.DEEP, Colors.TURQUOISE, alpha, true, 0.4f);
        WaterShapes.band(writer, trail, steps, SPEAR.scale() * 0.4f, Colors.SKY, Colors.PEARL, alpha * 0.7f, true,
                0.6f);
        double[] a = new double[3];
        double[] b = new double[3];
        double length = 0.0;
        for (int index = 1; index < count; index++) {
            double ddx = path[index * 3] - path[(index - 1) * 3];
            double ddy = path[index * 3 + 1] - path[(index - 1) * 3 + 1];
            double ddz = path[index * 3 + 2] - path[(index - 1) * 3 + 2];
            length += Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
        }
        // Rings standing along the path, one every few blocks, fading towards the tail.
        int rings = Math.min(detail.count(8, 2), (int) Math.max(1.0, length / SPEAR.childRate()));
        for (int ring = 0; ring < rings; ring++) {
            double t = 1.0 - (ring + 0.5) / rings;
            trail.point(t, a);
            trail.point(Math.min(1.0, t + 0.02), b);
            WaterShapes.Plane plane = WaterShapes.Plane.across(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
            double reach = 0.5 + 0.4 * (1.0 - t);
            WaterShapes.band(writer, WaterShapes.ring(a[0], a[1], a[2], plane, reach, reach * 0.05, 4, time * 4.0,
                            time * 2.0, 1.0), 20, 0.12f, Colors.TURQUOISE, Colors.SKY, alpha * (float) t, false,
                    0.5f);
        }
        // Bubbles orbiting the path near the head.
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            int bubbles = detail.count(10, 3);
            for (int bubble = 0; bubble < bubbles; bubble++) {
                double t = 1.0 - 0.35 * bubble / (double) bubbles;
                trail.point(t, a);
                trail.point(Math.max(0.0, t - 0.02), b);
                WaterShapes.Plane plane = WaterShapes.Plane.across(a[0] - b[0], a[1] - b[1], a[2] - b[2]);
                double angle = time * SPEAR.speed() + bubble * 1.9;
                double reach = 0.5 + 0.3 * UltimateShapes.noise(seed, bubble);
                writer.bubble(a[0] + (plane.ux() * Math.cos(angle) + plane.vx() * Math.sin(angle)) * reach,
                        a[1] + (plane.uy() * Math.cos(angle) + plane.vy() * Math.sin(angle)) * reach,
                        a[2] + (plane.uz() * Math.cos(angle) + plane.vz() * Math.sin(angle)) * reach,
                        (float) (0.15 + 0.15 * UltimateShapes.noise(seed, bubble + 20)),
                        Colors.alpha(0xFFFFFFFF, alpha), bubble);
            }
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            trail.point(1.0, a);
            double grow = Math.max(0.0, Math.min(1.0, glow));
            writer.glow(a[0], a[1], a[2], (float) (SPEAR.radius() * (0.4 + 0.6 * grow)),
                    Colors.alpha(Colors.SKY, alpha * (float) (0.5 + 0.5 * grow)), FxEffect.Material.EMISSIVE,
                    SPEAR.intensity());
        }
    }

    // ------------------------------------------------------------------------------------------- Moments.

    /** How long an arrow's hit is drawn, seconds: the tide arrow's splash, the abyssal pierce's heavy hit. */
    public static final double HIT_SECONDS = 0.9;
    /** How long the prismatic tide's local blast is drawn, seconds (its foam film lingers). */
    public static final double PRISMATIC_SECONDS = 2.2;
    /** How long the equip splash and the spill are drawn, seconds. */
    public static final double SPLASH_SECONDS = 0.8;
    /** The prismatic tide's blast reaches this far, blocks (the server's blast radius is 2). */
    private static final double PRISMATIC_REACH = 2.0;
    /** The server's three small bubbles of a prismatic tide. */
    private static final int PRISMATIC_BUBBLES = 3;

    /**
     * An arrow's hit, {@code age} seconds after it, along the arrow's flight (dx, dy, dz): the tide arrow's small
     * splash of water and a soap ring, or the abyssal pierce's heavy hit (a dark water burst thrown on along the
     * flight, a bright line through it and a deep ring). The prismatic tide's hit is its {@link #prismaticBlast}.
     */
    public static void hit(FxGeometry.Writer writer, Arrow arrow, double x, double y, double z, double dx, double dy,
                           double dz, double age, double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / HIT_SECONDS;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f)) {
            return;
        }
        double ux = length > 1.0e-6 ? dx / length : 0.0;
        double uy = length > 1.0e-6 ? dy / length : 1.0;
        double uz = length > 1.0e-6 ? dz / length : 0.0;
        float left = (float) (1.0 - share);
        float alpha = detail.alpha(TRAIL.alpha() * fade);
        WaterShapes.Plane across = WaterShapes.Plane.across(ux, uy, uz);
        switch (arrow) {
            case TIDE, PRISMATIC -> {
                spray(writer, x, y, z, 0.15, 0.7, Math.min(0.99, share * 1.3), detail.count(8, 4), 0.06f, alpha,
                        seed);
                WaterShapes.line(writer, WaterShapes.ring(x, y, z, across, 0.2 + 0.7 * share, 0.0, 0, 0.0,
                                time, 1.0), WaterShapes.MIN_RING_STEPS, 0.04f,
                        Colors.alpha(Colors.soap(time * 0.3), alpha * left),
                        Colors.alpha(Colors.soap(time * 0.3 + 0.5), alpha * left), FxEffect.Material.EMISSIVE,
                        TRAIL.intensity());
            }
            case ABYSSAL -> {
                double reach = 2.4 * Math.sqrt(share);
                for (int strand = 0; strand < detail.count(6, 3); strand++) {
                    double angle = strand * TAU / 6.0 + UltimateShapes.noise(seed, strand);
                    double ox = across.ux() * Math.cos(angle) + across.vx() * Math.sin(angle);
                    double oy = across.uy() * Math.cos(angle) + across.vy() * Math.sin(angle);
                    double oz = across.uz() * Math.cos(angle) + across.vz() * Math.sin(angle);
                    WaterShapes.band(writer, (t, out) -> {
                        double s = reach * t;
                        out[0] = x + ux * s + ox * s * 0.45;
                        out[1] = y + uy * s + oy * s * 0.45 - 0.5 * t * t * share;
                        out[2] = z + uz * s + oz * s * 0.45;
                    }, 8, 0.22f, Colors.ABYSSAL_BLUE, Colors.TURQUOISE, alpha * left, true, 0.3f);
                }
                WaterShapes.line(writer, (t, out) -> {
                    out[0] = x + ux * (t - 0.3) * 2.0;
                    out[1] = y + uy * (t - 0.3) * 2.0;
                    out[2] = z + uz * (t - 0.3) * 2.0;
                }, 6, 0.06f, Colors.alpha(Colors.CYAN, 0.0f), Colors.alpha(Colors.CYAN, alpha * left),
                        FxEffect.Material.EMISSIVE, TRAIL.intensity() * 1.4f);
                WaterShapes.band(writer, WaterShapes.ring(x, y, z, across, 0.3 + 1.2 * share, 0.0, 0, 0.0, time,
                        1.0), WaterShapes.MIN_RING_STEPS, 0.12f, Colors.DEEP, Colors.ABYSSAL_BLUE, alpha * left,
                        false, 0.3f);
                if (share < 0.25 && writer.accepts(FxEffect.Material.EMISSIVE)) {
                    writer.glow(x, y, z, 0.8f, Colors.alpha(Colors.CYAN, alpha * (float) (1.0 - share * 4.0)),
                            FxEffect.Material.EMISSIVE, TRAIL.intensity());
                }
            }
        }
    }

    /**
     * The prismatic tide's local blast, {@code age} seconds after it: a rainbow-sheened sphere of water bursting,
     * a ring of water over the ground, the server's three small bubbles flying out and popping, and a short film of
     * foam and soap left where it hit.
     */
    public static void prismaticBlast(FxGeometry.Writer writer, double x, double y, double z, double age,
                                      double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / PRISMATIC_SECONDS;
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(0.75f * fade);
        if (age < 0.3 && writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            double swell = PRISMATIC_REACH * (0.3 + 0.7 * Math.sqrt(age / 0.3));
            writer.glow(x, y, z, (float) swell, Colors.alpha(Colors.water(0.4f), alpha * 0.5f
                    * (float) (1.0 - age / 0.3)), FxEffect.Material.TRANSLUCENT, 0.0f);
        }
        if (age < 0.6) {
            double wave = age / 0.6;
            double reach = PRISMATIC_REACH * (1.0 - (1.0 - wave) * (1.0 - wave));
            WaterShapes.band(writer, WaterShapes.ring(x, y - 0.3, z, WaterShapes.Plane.GROUND, Math.max(0.1, reach),
                    reach * 0.04, 5, time * 2.0, 0.0, 1.0), WaterShapes.ringSteps(Math.max(0.5, reach)), 0.3f,
                    Colors.TURQUOISE, Colors.PEARL, alpha * (float) (1.0 - wave), true, 0.5f);
            for (int ring = 0; ring < 2; ring++) {
                double tilt = UltimateShapes.noise(seed, ring) * Math.PI;
                WaterShapes.Plane plane = WaterShapes.Plane.across(Math.sin(tilt), Math.cos(tilt), 0.3);
                int color = Colors.soap(ring * 0.4 + time * 0.3);
                WaterShapes.line(writer, WaterShapes.ring(x, y, z, plane, reach * (0.7 + 0.2 * ring), 0.0, 0, 0.0,
                        time * 3.0, 1.0), WaterShapes.ringSteps(Math.max(0.5, reach)), 0.06f,
                        Colors.alpha(color, alpha * (float) (1.0 - wave)),
                        Colors.alpha(Colors.soap(ring * 0.4 + 0.5), alpha * (float) (1.0 - wave)),
                        FxEffect.Material.EMISSIVE, TRAIL.intensity());
            }
        }
        WaterShapes.burst(writer, x, y, z, PRISMATIC_BUBBLES, age, 3.0, 0.35, 0.7, 1.2, 0xFFFFFFFF, alpha, seed + 3);
        double film = Math.min(1.0, age / 0.4);
        float filmLeft = (float) Math.min(1.0, (1.0 - share) * 2.5);
        WaterShapes.pool(writer, x, y - 0.42, z, PRISMATIC_REACH * 0.8 * film, Colors.TURQUOISE,
                alpha * 0.4f * filmLeft, detail.count(4, 2));
        if (detail.has(FxQuality.MEDIUM)) {
            WaterShapes.membrane(writer, x, y - 0.4, z, WaterShapes.Plane.GROUND, PRISMATIC_REACH * 0.6 * film,
                    time * 0.4, alpha * 0.5f * filmLeft, 3, 0, seed + 4);
        }
    }

    /**
     * A splash of water round a point, {@code age} seconds after: drops thrown up and out in a small crown with a
     * soap glint, for the bow taken in hand ({@code size} 1) or its charge spilling back ({@code size} about 1.4).
     */
    public static void splash(FxGeometry.Writer writer, double x, double y, double z, double size, double age,
                              double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / SPLASH_SECONDS;
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f) || !(size > 0.0)) {
            return;
        }
        float alpha = detail.alpha(0.7f * fade);
        spray(writer, x, y - 0.15 * size, z, 0.12 * size, 0.6 * size, Math.min(0.99, share * 1.2),
                detail.count(10, 4), (float) (0.05 * size), alpha, seed);
        WaterShapes.burst(writer, x, y, z, detail.count(4, 2), age, 1.6 * size, 0.08 * size, 0.4, SPLASH_SECONDS,
                0xFFFFFFFF, alpha, seed + 1);
        if (share < 0.3 && writer.accepts(FxEffect.Material.ADDITIVE)) {
            writer.glow(x, y, z, (float) (0.5 * size), Colors.alpha(Colors.soap(time * 0.3), alpha * 0.4f
                    * (float) (1.0 - share / 0.3)), FxEffect.Material.ADDITIVE, 1.0f);
        }
    }

    /**
     * A small spray: {@code count} thin jets of water leaping out and up from a ring of {@code radius} and falling
     * back, {@code share} of the way through, each with a drop at its tip (a splash crown too small for
     * {@link WaterShapes#crown}'s wide jets).
     */
    private static void spray(FxGeometry.Writer writer, double x, double y, double z, double radius, double height,
                              double share, int count, float width, float alpha, long seed) {
        if (count <= 0 || !(share > 0.0) || share >= 1.0) {
            return;
        }
        float life = (float) (1.0 - share * share);
        double[] end = new double[3];
        for (int jet = 0; jet < count; jet++) {
            double angle = jet * TAU / count + UltimateShapes.noise(seed, jet) * 0.5;
            double reach = radius * (1.5 + 2.0 * UltimateShapes.noise(seed, jet + 50));
            double lift = height * (0.6 + 0.4 * UltimateShapes.noise(seed, jet + 100));
            double ca = Math.cos(angle);
            double sa = Math.sin(angle);
            WaterShapes.Path arc = (t, out) -> {
                double s = share * t;
                out[0] = x + ca * (radius + reach * s);
                out[1] = y + lift * 4.0 * s * (1.0 - s);
                out[2] = z + sa * (radius + reach * s);
            };
            WaterShapes.band(writer, arc, 6, width, Colors.TURQUOISE, Colors.PEARL, alpha * life, false, 0.4f);
            if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
                arc.point(1.0, end);
                writer.glow(end[0], end[1], end[2], width * 1.6f, Colors.alpha(Colors.PEARL, alpha * 0.7f * life),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
    }
}
