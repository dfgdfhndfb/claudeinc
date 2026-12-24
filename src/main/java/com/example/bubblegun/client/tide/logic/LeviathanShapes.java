package com.example.bubblegun.client.tide.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.Colors;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.LayerSpec;
import com.example.bubblegun.client.ultimate.logic.OceanShapes;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.client.ultimate.logic.WaterShapes;

/**
 * LEVIATHAN TIDE's water, layered round the sea dragon's model (the model is drawn by its own renderer): it forms
 * head first ({@link #formation}: the head's water, the body flowing back along the spine, fins of soap membrane,
 * rings of water round the body, then the turquoise eyes), swims with a skin of flowing water over its body and a
 * powerful wake behind its tail, bursts water where it passes through a target, opens its jaws in a stream of water,
 * and at its end breaks into huge bubbles that explode one after another down its body, leaving an area of foam.
 *
 * <p>The spine is a list of points, head first (the server computes them from the dragon's path; no entity per
 * segment). Pure: every shape is a function of the spine, a share or an age, a seed and a time.
 */
public final class LeviathanShapes {

    /** The body's water skin: 1.6 blocks wide at the head, 0.3 at the tail; see-through over the model. */
    public static final LayerSpec SKIN = new LayerSpec(1.0f, 1.6f, 3.0f, 0.4f, 1.2f, Colors.TURQUOISE, 0.3f, 0.0f);
    /** Fins of soap membrane: three pairs, up to 2.2 blocks out from the body. */
    public static final LayerSpec FINS = new LayerSpec(1.0f, 2.2f, 0.0f, 0.7f, 1.0f, Colors.SKY, 1.2f, 3.0f);
    /** Rings of water round the body: one every 5 spine points. */
    public static final LayerSpec RINGS = new LayerSpec(1.0f, 1.0f, 2.0f, 0.6f, 1.3f, Colors.CYAN, 1.3f, 5.0f);
    /** The turquoise eyes. */
    public static final LayerSpec EYES = new LayerSpec(1.0f, 0.35f, 0.0f, 0.9f, 2.0f, Colors.TURQUOISE, 0.45f, 0.0f);
    /** The wake: foam and a ribbon of water 2 blocks wide behind the tail. */
    public static final LayerSpec WAKE = new LayerSpec(1.0f, 2.0f, 0.0f, 0.55f, 1.0f, Colors.PEARL, 1.0f, 12.0f);
    /** The jaws' stream: 1.2 s, 7 blocks long (the server's breath reach). */
    public static final LayerSpec JAWS = new LayerSpec(1.2f, 0.9f, 14.0f, 0.7f, 1.2f, Colors.TURQUOISE, 7.0f,
            10.0f);
    /** Breaking apart: six bursts down the body 0.15 s apart (the server's three ticks), foam lasting 4 s. */
    public static final LayerSpec BREAK = new LayerSpec(4.0f, 1.0f, 0.15f, 0.8f, 1.2f, Colors.PEARL, 1.0f, 6.0f);

    /** The formation's parts, as shares of it: the head, the body, the fins, the rings, the eyes, in turn. */
    public static final double HEAD_DONE = 0.2;
    public static final double BODY_DONE = 0.6;
    public static final double FINS_DONE = 0.75;
    public static final double RINGS_DONE = 0.9;
    private static final double TAU = Math.PI * 2.0;

    private LeviathanShapes() {
    }

    /** How far a part of the formation has come at {@code formation} 0..1, given when it starts and ends. */
    public static double part(double formation, double start, double end) {
        if (!Double.isFinite(formation)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, (formation - start) / Math.max(1.0e-6, end - start)));
    }

    /**
     * The leviathan's water along its spine ({@code count} points, x, y, z back to back, head first),
     * {@code formation} 0..1 of the way formed.
     */
    public static void body(FxGeometry.Writer writer, double[] spine, int count, double formation, double time,
                            ExpansionDetail detail, long seed, float fade) {
        int points = Math.min(count, spine.length / 3);
        if (points < 2 || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(SKIN.alpha() * fade);
        WaterShapes.Path path = WaterShapes.through(spine, points);
        double head = part(formation, 0.0, HEAD_DONE);
        double reach = part(formation, HEAD_DONE, BODY_DONE);
        // The head's water: a halo round the first point.
        if (head > 0.0 && writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            writer.glow(spine[0], spine[1], spine[2], (float) (SKIN.scale() * 1.8 * head),
                    Colors.alpha(Colors.TURQUOISE, alpha * (float) head), FxEffect.Material.TRANSLUCENT, 0.0f);
        }
        // The body's skin, flowing back from the head as it forms.
        if (reach > 0.0) {
            WaterShapes.Path formed = (t, out) -> path.point(t * reach, out);
            WaterShapes.band(writer, formed, Math.min(WaterShapes.MAX_STEPS, points * 2), SKIN.scale(),
                    Colors.TURQUOISE, Colors.DEEP, alpha, false, 0.3f);
            flow(writer, formed, reach, time, detail, alpha);
        }
        // Fins of soap membrane, in pairs down the body.
        double fins = part(formation, BODY_DONE, FINS_DONE);
        if (fins > 0.0) {
            int pairs = detail.count((int) FINS.childRate(), 1);
            double[] at = new double[3];
            double[] next = new double[3];
            for (int pair = 0; pair < pairs; pair++) {
                double t = 0.15 + 0.5 * pair / Math.max(1, pairs);
                path.point(t, at);
                path.point(Math.min(1.0, t + 0.05), next);
                double dx = next[0] - at[0];
                double dz = next[2] - at[2];
                double flat = Math.max(1.0e-6, Math.sqrt(dx * dx + dz * dz));
                double sideX = -dz / flat;
                double sideZ = dx / flat;
                double size = FINS.scale() * fins * (1.0 - 0.25 * pair);
                for (int side = -1; side <= 1; side += 2) {
                    double beat = Math.sin(time * 4.0 + pair) * 0.3;
                    WaterShapes.Plane plane = WaterShapes.Plane.across(dx / flat * 0.3, 1.0, dz / flat * 0.3);
                    WaterShapes.membrane(writer, at[0] + sideX * side * size, at[1] + beat, at[2] + sideZ * side * size,
                            plane, size * 0.8, time * side, detail.alpha(FINS.alpha() * fade * (float) fins), 3, 0,
                            seed + pair * 2L + (side > 0 ? 1 : 0));
                }
            }
        }
        // Rings of water round the body.
        double rings = part(formation, FINS_DONE, RINGS_DONE);
        if (rings > 0.0) {
            int count2 = Math.max(1, detail.count(points / (int) RINGS.childRate(), 1));
            double[] at = new double[3];
            double[] next = new double[3];
            for (int ring = 0; ring < count2; ring++) {
                double t = (ring + 0.5) / count2;
                path.point(t, at);
                path.point(Math.min(1.0, t + 0.02), next);
                WaterShapes.Plane plane = WaterShapes.Plane.across(next[0] - at[0], next[1] - at[1], next[2] - at[2]);
                double size = RINGS.radius() * (1.0 - 0.6 * t) * rings;
                WaterShapes.band(writer, WaterShapes.ring(at[0], at[1], at[2], plane, Math.max(0.1, size), size * 0.05,
                                4, time * 3.0 + ring, time * RINGS.speed(), 1.0), 20, 0.18f, Colors.CYAN, Colors.DEEP,
                        detail.alpha(RINGS.alpha() * fade * (float) rings), false, 0.5f);
            }
        }
        // The eyes.
        double eyes = part(formation, RINGS_DONE, 1.0);
        if (eyes > 0.0 && writer.accepts(FxEffect.Material.EMISSIVE)) {
            double[] behind = new double[3];
            path.point(0.04, behind);
            double dx = spine[0] - behind[0];
            double dz = spine[2] - behind[2];
            double flat = Math.max(1.0e-6, Math.sqrt(dx * dx + dz * dz));
            for (int side = -1; side <= 1; side += 2) {
                double ex = spine[0] - dz / flat * side * EYES.radius();
                double ez = spine[2] + dx / flat * side * EYES.radius();
                float flicker = 0.85f + 0.15f * (float) Math.sin(time * 7.0 + side);
                writer.glow(ex, spine[1] + 0.25, ez, EYES.scale() * (float) eyes * flicker,
                        EYES.color(detail, fade * (float) eyes), FxEffect.Material.EMISSIVE, EYES.intensity());
            }
        }
    }

    /** Water flowing back along the body: bright streaks running from the head to the tail. */
    private static void flow(FxGeometry.Writer writer, WaterShapes.Path body, double reach, double time,
                             ExpansionDetail detail, float alpha) {
        if (!writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        int streaks = detail.count(6, 2);
        double[] a = new double[3];
        double[] b = new double[3];
        for (int streak = 0; streak < streaks; streak++) {
            double t = (time * 0.4 + streak / (double) streaks) % 1.0;
            body.point(t, a);
            body.point(Math.min(1.0, t + 0.06), b);
            writer.segment(a[0], a[1] + 0.3, a[2], 0.12f, Colors.alpha(Colors.SKY, alpha * 0.8f), b[0], b[1] + 0.3,
                    b[2], 0.02f, Colors.alpha(Colors.SKY, 0.0f), FxEffect.Material.EMISSIVE, SKIN.intensity());
        }
    }

    /**
     * The wake behind the tail: a ribbon of water through the tail's recent positions (oldest first) and foam
     * along it, fading with distance.
     */
    public static void wake(FxGeometry.Writer writer, double[] trail, int count, double time,
                            ExpansionDetail detail, long seed, float fade) {
        int points = Math.min(count, trail.length / 3);
        if (points < 2 || !(fade > 0.0f)) {
            return;
        }
        WaterShapes.Path path = WaterShapes.through(trail, points);
        float alpha = detail.alpha(WAKE.alpha() * fade);
        WaterShapes.band(writer, path, Math.min(WaterShapes.MAX_STEPS, points * 2), WAKE.scale(), Colors.DEEP,
                Colors.TURQUOISE, alpha, true, 0.3f);
        WaterShapes.foam(writer, path, detail.count((int) WAKE.childRate(), 4), 0.9, 1.0, alpha, time, seed);
        if (detail.has(FxQuality.MEDIUM)) {
            double[] tail = new double[3];
            path.point(1.0, tail);
            WaterShapes.rising(writer, tail[0], tail[1] - 0.5, tail[2], 1.2, 2.5, detail.count(8, 2), time, 1.6,
                    0.35, 0xFFFFFFFF, alpha, seed + 1);
        }
    }

    /** A burst of water where the leviathan passes through a target, {@code age} seconds after. */
    public static void hit(FxGeometry.Writer writer, double x, double y, double z, double age, double time,
                           ExpansionDetail detail, long seed, float fade) {
        OceanShapes.crash(writer, x, y, z, 2.2, 1.8, age, time, detail, seed, fade);
    }

    /**
     * The jaws' stream, {@code age} seconds after they open: a cone of water from the head (x, y, z) along
     * (dx, dy, dz), drops flying out of it, a splash where it reaches.
     */
    public static void jaws(FxGeometry.Writer writer, double x, double y, double z, double dx, double dy, double dz,
                            double age, double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / JAWS.seconds();
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f) || !(length > 1.0e-6)) {
            return;
        }
        double ux = dx / length;
        double uy = dy / length;
        double uz = dz / length;
        double reach = JAWS.radius() * Math.min(1.0, share * 3.0);
        float left = (float) Math.min(1.0, (1.0 - share) * 3.0);
        float alpha = detail.alpha(JAWS.alpha() * fade * left);
        WaterShapes.Plane plane = WaterShapes.Plane.across(ux, uy, uz);
        int strands = detail.count(5, 3);
        for (int strand = 0; strand < strands; strand++) {
            double angle = strand * TAU / strands + time * 3.0;
            double spread = 0.12 + 0.05 * UltimateShapes.noise(seed, strand);
            double ox = plane.ux() * Math.cos(angle) + plane.vx() * Math.sin(angle);
            double oy = plane.uy() * Math.cos(angle) + plane.vy() * Math.sin(angle);
            double oz = plane.uz() * Math.cos(angle) + plane.vz() * Math.sin(angle);
            WaterShapes.band(writer, (t, out) -> {
                double s = reach * t;
                out[0] = x + ux * s + ox * s * spread;
                out[1] = y + uy * s + oy * s * spread - 0.4 * t * t;
                out[2] = z + uz * s + oz * s * spread;
            }, 10, JAWS.scale(), Colors.TURQUOISE, Colors.PEARL, alpha, true, 0.4f);
        }
        WaterShapes.band(writer, (t, out) -> {
            out[0] = x + ux * reach * t;
            out[1] = y + uy * reach * t;
            out[2] = z + uz * reach * t;
        }, 10, JAWS.scale() * 1.8f, Colors.DEEP, Colors.TURQUOISE, alpha * 0.8f, false, 0.3f);
        if (share > 0.3) {
            OceanShapes.crash(writer, x + ux * reach, y + uy * reach, z + uz * reach, 1.8, 1.2, age - 0.36, time,
                    detail, seed + 9, fade);
        }
    }

    /**
     * The leviathan breaking apart, {@code age} seconds after: huge bubbles burst one after another from its head
     * down its spine, each exploding into smaller ones, and an area of foam spreads where it fell.
     */
    public static void breakApart(FxGeometry.Writer writer, double[] spine, int count, double groundY, double age,
                                  double time, ExpansionDetail detail, long seed, float fade) {
        int points = Math.min(count, spine.length / 3);
        if (points < 1 || !(age >= 0.0) || age >= BREAK.seconds() + 2.0 || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(BREAK.alpha() * fade);
        int bursts = Math.min(points, detail.count((int) BREAK.childRate(), 3));
        double cx = 0.0;
        double cz = 0.0;
        for (int burst = 0; burst < bursts; burst++) {
            int index = Math.min(points - 1, burst * points / bursts);
            double bx = spine[index * 3];
            double by = spine[index * 3 + 1];
            double bz = spine[index * 3 + 2];
            cx += bx;
            cz += bz;
            double since = age - burst * BREAK.speed();
            if (since < 0.0) {
                if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                    writer.bubble(bx, by, bz, (float) (2.4 - 1.4 * burst / (double) bursts),
                            Colors.alpha(0xFFFFFFFF, alpha), burst);
                }
                continue;
            }
            WaterShapes.burst(writer, bx, by, bz, detail.count(5, 2), since, 6.0, 1.6, 0.5, 2.6, 0xFFFFFFFF, alpha,
                    seed + burst * 11L);
            if (since < 0.2 && writer.accepts(FxEffect.Material.ADDITIVE)) {
                writer.glow(bx, by, bz, 3.0f, Colors.alpha(Colors.soap(burst * 0.17), alpha * (float) (0.4 * (1.0
                        - since / 0.2))), FxEffect.Material.ADDITIVE, 1.0f);
            }
        }
        cx /= bursts;
        cz /= bursts;
        float foamLeft = (float) Math.max(0.0, 1.0 - age / BREAK.seconds());
        double reach = 4.0 + 6.0 * Math.min(1.0, age / 1.5);
        WaterShapes.pool(writer, cx, groundY + 0.04, cz, reach, Colors.TURQUOISE, alpha * 0.4f * foamLeft,
                detail.count(5, 2));
        WaterShapes.foam(writer, WaterShapes.ring(cx, groundY + 0.1, cz, WaterShapes.Plane.GROUND, reach * 0.9,
                        reach * 0.05, 5, time * 0.4, 0.0, 1.0), detail.count((int) Math.ceil(reach * 2.0), 8), 1.1,
                0.8, alpha * foamLeft, time, seed + 3);
    }
}
