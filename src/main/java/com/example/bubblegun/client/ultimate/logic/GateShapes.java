package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ThousandGatePlan;

/**
 * Gate of a Thousand Bubbles' look: each portal of the plan ({@link ThousandGatePlan.Portal}) drawn in its own
 * style (one of {@link ThousandGatePlan#VARIANTS}: runes, petals, orbits or crescents round concentric rings and a
 * rainbow soap membrane), opening ring by ring and closing again; the charge (every portal glowing, light drawn in,
 * the final volley's hexagonal formations); the synchronized release; the judgment's many-coloured bursts with big
 * bubbles splitting; and the sigil under the target, a different one for each pattern.
 *
 * <p>Pure: every shape is a function of the plan, a seed and a time. The tunable numbers are in the table below.
 */
public final class GateShapes {

    /** A portal's concentric rings: 0.9 rad/s, alternating. */
    public static final LayerSpec RINGS = new LayerSpec(1.0f, 1.0f, 0.9f, 0.5f, 1.1f, Colors.CYAN, 1.0f, 0.0f);
    /** A portal's membrane: it fills the portal to its rim. */
    public static final LayerSpec MEMBRANE = new LayerSpec(1.0f, 1.0f, 0.7f, 0.85f, 1.0f, Colors.SKY, 0.95f, 0.0f);
    /** A portal's turning elements (runes, petals, orbits, crescents): 1.4 rad/s. */
    public static final LayerSpec ELEMENTS = new LayerSpec(1.0f, 1.0f, 1.4f, 0.5f, 1.2f, 0xFFFFE6A0, 1.0f, 6.0f);
    /** The charge: rings drawn in every 0.6 s, light streaming in from 2.2 radii. */
    public static final LayerSpec CHARGE = new LayerSpec(0.6f, 1.0f, 0.0f, 0.8f, 1.8f, 0xFFFFD45A, 2.2f, 10.0f);
    /** The synchronized release: a ring flying out of each portal at 14 blocks/s for 0.7 s. */
    public static final LayerSpec RELEASE = new LayerSpec(0.7f, 1.0f, 14.0f, 0.55f, 1.4f, Colors.SKY, 1.0f,
            0.0f);
    /** A judgment burst: 0.9 s, 5.5 blocks out, with bubbles splitting. */
    public static final LayerSpec BLOOM = new LayerSpec(0.9f, 1.0f, 6.0f, 0.8f, 1.5f, Colors.MAGENTA, 5.5f, 6.0f);
    /** The sigil under the target. */
    public static final LayerSpec SIGIL = new LayerSpec(1.0f, 1.0f, 0.5f, 0.7f, 1.3f, Colors.CYAN, 1.0f, 0.0f);

    /** The portals' four styles. */
    public static final int RUNES = 0;
    public static final int PETALS = 1;
    public static final int ORBITS = 2;
    public static final int CRESCENTS = 3;

    private static final double TAU = Math.PI * 2.0;
    private static final int GOLD = 0xFFFFE6A0;
    private static final int PINK = 0xFFFF9FE0;

    private GateShapes() {
    }

    /**
     * A portal.
     *
     * @param open   how far open it is, 0..1 (its {@link ThousandGatePlan.Portal#openShare}; closing runs it back)
     * @param charge how much it glows for the final volley, 0..1
     * @param time   seconds
     */
    public static void portal(FxGeometry.Writer writer, ThousandGatePlan.Portal portal, double open, double charge,
                              double time, ExpansionDetail detail, float fade) {
        double opening = Math.max(0.0, Math.min(1.0, open));
        if (!(opening > 0.0) || !(fade > 0.0f)) {
            return;
        }
        Point c = portal.centre();
        Point facing = portal.facing();
        WaterShapes.Plane plane = WaterShapes.Plane.across(facing.x(), facing.y(), facing.z());
        double radius = portal.radius() * (0.25 + 0.75 * backOut(opening));
        double spin = portal.spin() < 0 ? -1.0 : 1.0;
        long seed = portal.index() * 7919L + portal.variant();
        float glow = (float) (1.0 + 0.35 * Math.max(0.0, Math.min(1.0, charge)));
        // Concentric rings, each opening after the one outside it: the rim and the innermost ring are thin bright
        // lines in the portal's colours, the rings between them bands of see-through water.
        double[] reaches = portal.large() ? new double[] {1.0, 0.86, 0.72, 0.5} : new double[] {1.0, 0.78, 0.5};
        int[] colors = portal.large() ? new int[] {GOLD, Colors.CYAN, Colors.TURQUOISE, PINK}
                : new int[] {Colors.CYAN, Colors.TURQUOISE, Colors.LILAC};
        for (int ring = 0; ring < reaches.length; ring++) {
            double arc = Math.max(0.0, Math.min(1.0, opening * 1.8 - ring * 0.25));
            if (arc <= 0.0) {
                continue;
            }
            double reach = radius * reaches[ring];
            double turn = time * RINGS.speed() * spin * (ring % 2 == 0 ? 1.0 : -1.4) + ring * 1.3;
            WaterShapes.Path path = WaterShapes.ring(c.x(), c.y(), c.z(), plane, reach, 0.0, 0, 0.0, turn, arc);
            boolean bright = ring == 0 || ring == reaches.length - 1;
            if (bright) {
                WaterShapes.line(writer, path, WaterShapes.ringSteps(reach), (float) Math.max(0.04, reach * 0.025),
                        RINGS.tint(colors[ring], detail, fade * glow), RINGS.tint(colors[ring], detail,
                                fade * glow * 0.7f), FxEffect.Material.EMISSIVE, RINGS.intensity() * glow);
            } else {
                WaterShapes.band(writer, path, WaterShapes.ringSteps(reach), (float) Math.max(0.15, reach * 0.12),
                        colors[ring], Colors.DEEP, detail.alpha(0.55f * fade), false, 0.15f);
            }
        }
        // A soft water rim under the outer ring.
        WaterShapes.line(writer, WaterShapes.ring(c.x(), c.y(), c.z(), plane, radius, radius * 0.02, 6, time * 2.0,
                        0.0, Math.min(1.0, opening * 1.4)), WaterShapes.ringSteps(radius),
                (float) Math.max(0.25, radius * 0.18), Colors.alpha(Colors.TURQUOISE, detail.alpha(0.35f * fade)),
                Colors.alpha(Colors.DEEP, detail.alpha(0.35f * fade)), FxEffect.Material.TRANSLUCENT, 0.0f);
        // The rainbow soap membrane filling the portal, once the rings are round.
        float film = (float) Math.max(0.0, Math.min(1.0, (opening - 0.45) / 0.45));
        WaterShapes.membrane(writer, c.x(), c.y(), c.z(), plane, radius * MEMBRANE.radius(),
                time * MEMBRANE.speed() * spin, detail.alpha(MEMBRANE.alpha() * film * fade * glow),
                detail.count(portal.large() ? 6 : 4, 2), portal.large() && detail.has(FxQuality.HIGH) ? 1 : 0, seed);
        float elements = (float) Math.max(0.0, Math.min(1.0, (opening - 0.3) / 0.4)) * fade;
        if (elements > 0.0f) {
            switch (Math.floorMod(portal.variant(), ThousandGatePlan.VARIANTS)) {
                case RUNES -> runes(writer, c, plane, radius, portal.large(), time * ELEMENTS.speed() * spin, detail,
                        elements * glow);
                case PETALS -> petals(writer, c, plane, radius, portal.large(), time * ELEMENTS.speed() * spin,
                        detail, elements * glow);
                case ORBITS -> orbits(writer, c, facing, radius, portal.large(), time * ELEMENTS.speed() * spin,
                        detail, elements * glow);
                default -> crescents(writer, c, plane, radius, portal.large(), time * ELEMENTS.speed() * spin * 1.6,
                        detail, elements * glow);
            }
        }
        // The moment it opens: a soft pop of light.
        double flash = 1.0 - Math.abs(opening - 0.9) / 0.12;
        if (flash > 0.0 && writer.accepts(FxEffect.Material.ADDITIVE)) {
            writer.glow(c.x(), c.y(), c.z(), (float) (radius * 2.4), Colors.alpha(Colors.soap(portal.index() * 0.13),
                    detail.alpha((float) (0.35 * flash) * fade)), FxEffect.Material.ADDITIVE, 1.0f);
        }
        if (charge > 0.0) {
            charging(writer, c, plane, radius, charge, time, detail, seed, fade);
        }
    }

    /** Runes: small diamonds riding the outer ring. */
    private static void runes(FxGeometry.Writer writer, Point c, WaterShapes.Plane plane, double radius,
                              boolean large, double turn, ExpansionDetail detail, float alpha) {
        if (!writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        int count = detail.count(large ? 8 : 6, 4);
        double size = radius * 0.11;
        double[] a = new double[3];
        double[] b = new double[3];
        int color = ELEMENTS.color(detail, alpha);
        for (int rune = 0; rune < count; rune++) {
            double angle = turn + rune * TAU / count;
            double across = Math.cos(angle) * radius * 0.91;
            double along = Math.sin(angle) * radius * 0.91;
            for (int side = 0; side < 4; side++) {
                double from = angle + side * Math.PI / 2.0;
                double to = angle + (side + 1) * Math.PI / 2.0;
                plane.at(c.x(), c.y(), c.z(), across + Math.cos(from) * size, along + Math.sin(from) * size, a);
                plane.at(c.x(), c.y(), c.z(), across + Math.cos(to) * size, along + Math.sin(to) * size, b);
                writer.segment(a[0], a[1], a[2], (float) (size * 0.25), color, b[0], b[1], b[2],
                        (float) (size * 0.25), color, FxEffect.Material.EMISSIVE, ELEMENTS.intensity());
            }
        }
    }

    /** Petals: lobes between the inner and outer rings, like a turning flower. */
    private static void petals(FxGeometry.Writer writer, Point c, WaterShapes.Plane plane, double radius,
                               boolean large, double turn, ExpansionDetail detail, float alpha) {
        int count = detail.count(large ? 8 : 6, 4);
        double width = TAU / count * 0.8;
        for (int petal = 0; petal < count; petal++) {
            double start = turn + petal * TAU / count;
            WaterShapes.line(writer, (t, out) -> {
                double angle = start + width * t;
                double reach = radius * (0.62 + 0.4 * Math.sin(Math.PI * t));
                plane.at(c.x(), c.y(), c.z(), Math.cos(angle) * reach, Math.sin(angle) * reach, out);
            }, 10, (float) Math.max(0.04, radius * 0.03), Colors.alpha(PINK, detail.alpha(alpha * 0.85f)),
                    Colors.alpha(GOLD, detail.alpha(alpha * 0.85f)), FxEffect.Material.EMISSIVE, ELEMENTS.intensity());
        }
    }

    /** Orbits: tilted rings round the portal with small bubbles riding them. */
    private static void orbits(FxGeometry.Writer writer, Point c, Point facing, double radius, boolean large,
                               double turn, ExpansionDetail detail, float alpha) {
        int count = detail.count(large ? 3 : 2, 1);
        WaterShapes.Plane base = WaterShapes.Plane.across(facing.x(), facing.y(), facing.z());
        double[] at = new double[3];
        for (int orbit = 0; orbit < count; orbit++) {
            double tilt = 0.5 + orbit * 0.45;
            // The orbit's axis: the facing tipped towards one of the plane's directions.
            double ax = facing.x() * Math.cos(tilt) + (orbit % 2 == 0 ? base.ux() : base.vx()) * Math.sin(tilt);
            double ay = facing.y() * Math.cos(tilt) + (orbit % 2 == 0 ? base.uy() : base.vy()) * Math.sin(tilt);
            double az = facing.z() * Math.cos(tilt) + (orbit % 2 == 0 ? base.uz() : base.vz()) * Math.sin(tilt);
            WaterShapes.Plane plane = WaterShapes.Plane.across(ax, ay, az);
            double reach = radius * (1.08 + 0.08 * orbit);
            double spin = turn * (orbit % 2 == 0 ? 1.0 : -0.8);
            WaterShapes.line(writer, WaterShapes.ring(c.x(), c.y(), c.z(), plane, reach, 0.0, 0, 0.0, spin, 0.75),
                    WaterShapes.ringSteps(reach), (float) Math.max(0.03, radius * 0.02),
                    Colors.alpha(Colors.CYAN, detail.alpha(alpha * 0.7f)), Colors.alpha(Colors.CYAN, 0.0f),
                    FxEffect.Material.EMISSIVE, ELEMENTS.intensity());
            if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                for (int rider = 0; rider < 2; rider++) {
                    double angle = spin + 0.7 * TAU + rider * 0.3;
                    plane.at(c.x(), c.y(), c.z(), Math.cos(angle) * reach, Math.sin(angle) * reach, at);
                    writer.bubble(at[0], at[1], at[2], (float) (radius * (0.2 - rider * 0.06)),
                            Colors.alpha(0xFFFFFFFF, detail.alpha(alpha * 0.9f)), orbit * 2 + rider);
                }
            }
        }
    }

    /** Crescents: fast arcs outside the rim, and short spokes inside it. */
    private static void crescents(FxGeometry.Writer writer, Point c, WaterShapes.Plane plane, double radius,
                                  boolean large, double turn, ExpansionDetail detail, float alpha) {
        int count = detail.count(4, 2);
        for (int crescent = 0; crescent < count; crescent++) {
            double start = turn + crescent * TAU / count;
            double reach = radius * 1.12;
            WaterShapes.line(writer, WaterShapes.ring(c.x(), c.y(), c.z(), plane, reach, 0.0, 0, 0.0, start, 0.2),
                    10, (float) Math.max(0.05, radius * 0.05), Colors.alpha(Colors.LILAC, 0.0f),
                    Colors.alpha(PINK, detail.alpha(alpha * 0.9f)), FxEffect.Material.EMISSIVE,
                    ELEMENTS.intensity());
        }
        if (!writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        int spokes = detail.count(large ? 12 : 8, 4);
        double[] a = new double[3];
        double[] b = new double[3];
        for (int spoke = 0; spoke < spokes; spoke++) {
            double angle = -turn * 0.4 + spoke * TAU / spokes;
            plane.at(c.x(), c.y(), c.z(), Math.cos(angle) * radius * 0.64, Math.sin(angle) * radius * 0.64, a);
            plane.at(c.x(), c.y(), c.z(), Math.cos(angle) * radius * 0.8, Math.sin(angle) * radius * 0.8, b);
            writer.segment(a[0], a[1], a[2], (float) (radius * 0.025), Colors.alpha(GOLD, detail.alpha(alpha * 0.8f)),
                    b[0], b[1], b[2], (float) (radius * 0.01), Colors.alpha(GOLD, 0.0f), FxEffect.Material.EMISSIVE,
                    ELEMENTS.intensity());
        }
    }

    /** The charge: rings drawn in towards the centre one after another, and light streaming in. */
    private static void charging(FxGeometry.Writer writer, Point c, WaterShapes.Plane plane, double radius,
                                 double charge, double time, ExpansionDetail detail, long seed, float fade) {
        float lit = (float) Math.max(0.0, Math.min(1.0, charge)) * fade;
        for (int ring = 0; ring < 3; ring++) {
            double phase = time / CHARGE.seconds() + ring / 3.0;
            phase -= Math.floor(phase);
            double reach = radius * (1.3 - 0.75 * phase);
            WaterShapes.line(writer, WaterShapes.ring(c.x(), c.y(), c.z(), plane, reach, 0.0, 0, 0.0, 0.0, 1.0),
                    WaterShapes.ringSteps(reach), (float) Math.max(0.04, radius * 0.03),
                    CHARGE.color(detail, 0.5f * lit * (float) phase), CHARGE.color(detail, 0.5f * lit * (float) phase),
                    FxEffect.Material.EMISSIVE, CHARGE.intensity());
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            float pulse = 0.8f + 0.2f * (float) Math.sin(time * 10.0 + seed);
            writer.glow(c.x(), c.y(), c.z(), (float) (radius * 0.5 * lit * pulse), CHARGE.color(detail, lit),
                    FxEffect.Material.EMISSIVE, CHARGE.intensity());
        }
        int streaks = detail.count((int) CHARGE.childRate(), 3);
        double[] from = new double[3];
        for (int streak = 0; streak < streaks; streak++) {
            double phase = time * 1.4 + UltimateShapes.noise(seed, streak);
            phase -= Math.floor(phase);
            double angle = UltimateShapes.noise(seed, streak + 30) * TAU;
            double reach = radius * CHARGE.radius() * (1.0 - phase);
            plane.at(c.x(), c.y(), c.z(), Math.cos(angle) * reach, Math.sin(angle) * reach, from);
            double inner = Math.max(0.0, reach - radius * 0.5);
            double[] to = new double[3];
            plane.at(c.x(), c.y(), c.z(), Math.cos(angle) * inner, Math.sin(angle) * inner, to);
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                writer.segment(from[0], from[1], from[2], 0.03f, Colors.alpha(GOLD, 0.0f), to[0], to[1], to[2], 0.07f,
                        CHARGE.color(detail, lit * (float) phase), FxEffect.Material.EMISSIVE, CHARGE.intensity());
            }
        }
    }

    /**
     * A formation of the final volley gathering in front of a large portal: hexagonal rings of light round its
     * middle and a tether of light back to the portal, {@code share} of the way gathered.
     *
     * @param rings how many rings of slots round the middle it has
     */
    public static void formation(FxGeometry.Writer writer, ThousandGatePlan.Portal portal, Point centre, int rings,
                                 double share, double time, ExpansionDetail detail, float fade) {
        float lit = (float) Math.max(0.0, Math.min(1.0, share)) * fade;
        if (!(lit > 0.0f) || rings <= 0 || !writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        Point facing = portal.facing();
        WaterShapes.Plane plane = WaterShapes.Plane.across(facing.x(), facing.y(), facing.z());
        double[] a = new double[3];
        double[] b = new double[3];
        for (int ring = 1; ring <= rings; ring++) {
            double reach = ring * ThousandGatePlan.FORMATION_SPACING * (0.4 + 0.6 * share);
            int color = Colors.alpha(ring % 2 == 0 ? GOLD : Colors.CYAN, detail.alpha(0.7f * lit));
            for (int side = 0; side < 6; side++) {
                double from = Math.PI * 2.0 * side / 6.0 + ring * 0.5 + time * 0.3 * (ring % 2 == 0 ? 1 : -1);
                double to = from + Math.PI / 3.0;
                plane.at(centre.x(), centre.y(), centre.z(), Math.cos(from) * reach, Math.sin(from) * reach, a);
                plane.at(centre.x(), centre.y(), centre.z(), Math.cos(to) * reach, Math.sin(to) * reach, b);
                writer.segment(a[0], a[1], a[2], 0.05f, color, b[0], b[1], b[2], 0.05f, color,
                        FxEffect.Material.EMISSIVE, 1.4f);
            }
        }
        Point from = portal.centre();
        float pulse = 0.6f + 0.4f * (float) Math.sin(time * 8.0 + portal.index());
        writer.segment(from.x(), from.y(), from.z(), 0.12f, Colors.alpha(Colors.PEARL, detail.alpha(0.6f * lit)),
                centre.x(), centre.y(), centre.z(), 0.04f, Colors.alpha(GOLD, detail.alpha(0.8f * lit * pulse)),
                FxEffect.Material.EMISSIVE, 1.6f);
    }

    /** The synchronized release from a portal, {@code age} seconds after it: a ring flying out along its aim. */
    public static void release(FxGeometry.Writer writer, ThousandGatePlan.Portal portal, double age,
                               ExpansionDetail detail, float fade) {
        double share = age / RELEASE.seconds();
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f)) {
            return;
        }
        Point c = portal.centre();
        Point facing = portal.facing();
        WaterShapes.Plane plane = WaterShapes.Plane.across(facing.x(), facing.y(), facing.z());
        float left = (float) (1.0 - share) * fade;
        double travel = RELEASE.speed() * age;
        double reach = portal.radius() * (1.0 + 1.2 * share);
        double cx = c.x() + facing.x() * travel;
        double cy = c.y() + facing.y() * travel;
        double cz = c.z() + facing.z() * travel;
        WaterShapes.line(writer, WaterShapes.ring(cx, cy, cz, plane, reach, 0.0, 0, 0.0, 0.0, 1.0),
                WaterShapes.ringSteps(reach), (float) Math.max(0.05, portal.radius() * 0.06 * left),
                RELEASE.color(detail, left), Colors.alpha(Colors.soap(portal.index() * 0.11), detail.alpha(left)),
                FxEffect.Material.EMISSIVE, RELEASE.intensity());
        if (age < 0.2 && writer.accepts(FxEffect.Material.ADDITIVE)) {
            writer.glow(c.x(), c.y(), c.z(), (float) (portal.radius() * 2.4), Colors.alpha(Colors.SKY,
                    detail.alpha((float) (0.25 * (1.0 - age / 0.2)) * fade)), FxEffect.Material.ADDITIVE, 1.0f);
        }
    }

    /**
     * One of the judgment's many-coloured bursts, {@code age} seconds after it: a sphere of soap-coloured rings
     * swelling out, ribbons of colour curling away, big bubbles flying out and splitting, a ring over the ground.
     */
    public static void bloom(FxGeometry.Writer writer, double x, double y, double z, double age, double ground,
                             ExpansionDetail detail, long seed, float fade) {
        double share = age / BLOOM.seconds();
        if (!(share >= 0.0) || !(fade > 0.0f)) {
            return;
        }
        if (share < 1.0) {
            float left = (float) (1.0 - share) * fade;
            double reach = BLOOM.radius() * Math.sqrt(share);
            double hue = UltimateShapes.noise(seed, 1);
            int rings = detail.count(6, 3);
            for (int ring = 1; ring < rings; ring++) {
                double latitude = Math.PI * (ring / (double) rings - 0.5);
                double across = reach * Math.cos(latitude);
                WaterShapes.line(writer, WaterShapes.ring(x, y + reach * Math.sin(latitude), z,
                                WaterShapes.Plane.GROUND, Math.max(0.05, across), 0.0, 0, 0.0, age * 2.0 + ring, 1.0),
                        WaterShapes.ringSteps(across), (float) Math.max(0.04, reach * 0.02),
                        Colors.alpha(Colors.soap(hue + ring * 0.15), detail.alpha(0.75f * left)),
                        Colors.alpha(Colors.soap(hue + ring * 0.15 + 0.3), detail.alpha(0.75f * left)),
                        FxEffect.Material.EMISSIVE, BLOOM.intensity());
            }
            int ribbons = detail.count((int) BLOOM.childRate() + 2, 4);
            for (int ribbon = 0; ribbon < ribbons; ribbon++) {
                double angle = ribbon * TAU / ribbons + UltimateShapes.noise(seed, ribbon + 10) * 0.5;
                double rise = (UltimateShapes.noise(seed, ribbon + 20) - 0.3) * 1.2;
                int color = Colors.soap(hue + ribbon / (double) ribbons);
                WaterShapes.line(writer, (t, out) -> {
                    double s = share * t;
                    double curl = angle + s * 1.4;
                    out[0] = x + Math.cos(curl) * reach * 1.2 * t;
                    out[1] = y + rise * reach * t;
                    out[2] = z + Math.sin(curl) * reach * 1.2 * t;
                }, 8, 0.09f, Colors.alpha(color, 0.0f), Colors.alpha(color, detail.alpha(0.85f * left)),
                        FxEffect.Material.EMISSIVE, BLOOM.intensity());
            }
            if (age < 0.15 && writer.accepts(FxEffect.Material.ADDITIVE)) {
                writer.glow(x, y, z, (float) (BLOOM.radius() * 1.2), Colors.alpha(Colors.soap(hue),
                        detail.alpha((float) (0.45 * (1.0 - age / 0.15)) * fade)), FxEffect.Material.ADDITIVE, 1.0f);
            }
            WaterShapes.ripples(writer, x, ground + 0.06, z, WaterShapes.Plane.GROUND, BLOOM.radius() * 1.4, 1,
                    Math.min(age, BLOOM.seconds() * 0.99), BLOOM.seconds(), 0.02, Colors.soap(hue + 0.5),
                    detail.alpha(left), seed + 3);
        }
        WaterShapes.burst(writer, x, y, z, detail.count(6, 2), age, BLOOM.speed(), 1.1, 0.5, 2.2, 0xFFFFFFFF,
                detail.alpha(0.85f * fade), seed + 5);
    }

    /**
     * The sigil under the target for a part of the cast: an outer ring with, inside it, a crosshair for the single
     * shots, scattered rings for the barrage, spiral arms for the spiral, dashed rings for the rain, rings drawn in
     * for the charge and the full sigil for the judgment.
     *
     * @param share how far it has opened, 0..1
     */
    public static void sigil(FxGeometry.Writer writer, double x, double y, double z, double radius,
                             ThousandGatePlan.Part part, double share, double time, ExpansionDetail detail,
                             float fade) {
        float lit = (float) Math.max(0.0, Math.min(1.0, share)) * fade;
        if (!(lit > 0.0f) || !(radius > 0.5)) {
            return;
        }
        double ground = y + 0.07;
        int color = partColor(part);
        float width = (float) Math.max(0.06, radius * 0.012);
        WaterShapes.line(writer, WaterShapes.ring(x, ground, z, WaterShapes.Plane.GROUND, radius, 0.0, 0, 0.0,
                        time * SIGIL.speed(), share), WaterShapes.ringSteps(radius), width * 1.5f,
                Colors.alpha(color, detail.alpha(SIGIL.alpha() * lit)), Colors.alpha(Colors.PEARL,
                        detail.alpha(SIGIL.alpha() * lit)), FxEffect.Material.EMISSIVE, SIGIL.intensity());
        int inner = Colors.alpha(color, detail.alpha(0.6f * lit));
        switch (part) {
            case SINGLE -> {
                WaterShapes.line(writer, WaterShapes.ring(x, ground, z, WaterShapes.Plane.GROUND, radius * 0.25, 0.0,
                        0, 0.0, 0.0, 1.0), 24, width, inner, inner, FxEffect.Material.EMISSIVE, SIGIL.intensity());
                for (int tick = 0; tick < 4; tick++) {
                    double angle = tick * Math.PI / 2.0 + time * 0.3;
                    WaterShapes.line(writer, (t, out) -> {
                        double reach = radius * (0.35 + 0.5 * t);
                        out[0] = x + Math.cos(angle) * reach;
                        out[1] = ground;
                        out[2] = z + Math.sin(angle) * reach;
                    }, 1, width, inner, Colors.alpha(color, 0.0f), FxEffect.Material.EMISSIVE, SIGIL.intensity());
                }
            }
            case BARRAGE -> {
                for (int spot = 0; spot < 6; spot++) {
                    double angle = spot * TAU / 6.0 - time * 0.4;
                    double reach = radius * 0.55;
                    WaterShapes.line(writer, WaterShapes.ring(x + Math.cos(angle) * reach, ground,
                                    z + Math.sin(angle) * reach, WaterShapes.Plane.GROUND, radius * 0.16, 0.0, 0, 0.0,
                                    0.0, 1.0), 20, width, inner, inner, FxEffect.Material.EMISSIVE, SIGIL.intensity());
                }
            }
            case SPIRAL -> {
                for (int arm = 0; arm < 3; arm++) {
                    WaterShapes.line(writer, WaterShapes.spiral(x, ground, z, WaterShapes.Plane.GROUND, radius * 0.1,
                                    radius * 0.92, 0.8, time * 1.2 + arm * TAU / 3.0), 24, width,
                            Colors.alpha(color, 0.0f), inner, FxEffect.Material.EMISSIVE, SIGIL.intensity());
                }
            }
            case RAIN -> {
                for (int ring = 1; ring <= 3; ring++) {
                    double reach = radius * ring / 3.6;
                    for (int dash = 0; dash < 12; dash++) {
                        WaterShapes.line(writer, WaterShapes.ring(x, ground, z, WaterShapes.Plane.GROUND, reach, 0.0,
                                        0, 0.0, dash * TAU / 12.0 + time * 0.5 * (ring % 2 == 0 ? 1 : -1), 0.04), 2,
                                width, inner, inner, FxEffect.Material.EMISSIVE, SIGIL.intensity());
                    }
                }
            }
            case CHARGE -> {
                for (int ring = 0; ring < 3; ring++) {
                    double phase = time / CHARGE.seconds() + ring / 3.0;
                    phase -= Math.floor(phase);
                    double reach = radius * (1.0 - 0.85 * phase);
                    WaterShapes.line(writer, WaterShapes.ring(x, ground, z, WaterShapes.Plane.GROUND, reach, 0.0, 0,
                                    0.0, 0.0, 1.0), WaterShapes.ringSteps(reach), width,
                            Colors.alpha(color, detail.alpha(0.8f * lit * (float) phase)),
                            Colors.alpha(color, detail.alpha(0.8f * lit * (float) phase)),
                            FxEffect.Material.EMISSIVE, SIGIL.intensity());
                }
            }
            case JUDGMENT -> {
                UltimateShapes.groundMark(writer, x, y, z, radius, (float) share, time * 0.6, color, Colors.PEARL,
                        detail.alpha(lit));
                for (int ring = 0; ring < 2; ring++) {
                    double reach = radius * (0.5 + 0.3 * ring);
                    WaterShapes.line(writer, WaterShapes.ring(x, ground, z, WaterShapes.Plane.GROUND, reach, 0.0, 0,
                                    0.0, 0.0, 1.0), WaterShapes.ringSteps(reach), width,
                            Colors.alpha(Colors.soap(time * 0.3 + ring * 0.4), detail.alpha(0.7f * lit)),
                            Colors.alpha(Colors.soap(time * 0.3 + ring * 0.4 + 0.5), detail.alpha(0.7f * lit)),
                            FxEffect.Material.EMISSIVE, SIGIL.intensity());
                }
            }
        }
    }

    /** Each part's colour. */
    public static int partColor(ThousandGatePlan.Part part) {
        return switch (part) {
            case SINGLE -> Colors.CYAN;
            case BARRAGE -> GOLD;
            case SPIRAL -> Colors.LILAC;
            case RAIN -> Colors.SKY;
            case CHARGE -> 0xFFFFD45A;
            case JUDGMENT -> Colors.MAGENTA;
        };
    }

    /** An ease out that overshoots a little and settles: a portal snapping open. */
    public static double backOut(double share) {
        double t = Math.max(0.0, Math.min(1.0, share)) - 1.0;
        double overshoot = 1.6;
        return 1.0 + t * t * ((overshoot + 1.0) * t + overshoot);
    }
}
