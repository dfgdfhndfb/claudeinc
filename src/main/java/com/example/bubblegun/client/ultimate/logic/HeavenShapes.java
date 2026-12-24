package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;

/**
 * Heaven's Drop's look: the sky dome (a see-through water surface seen from below with ripples and concentric
 * rainbow rings, latitude rings and thin energy lines over its cap, big soap membranes turning inside, spheres
 * circling its rim and a bright core), the lights that align into meteor cores, the meteors in four sizes and four
 * variants (each with its own shell, core and long trail), the warnings on the ground before each lands, their
 * landings, the hazard zones the large ones leave, the divine meteor (forming, falling with its trail, crashing in a
 * spherical wave with foam and big bubbles that burst into small ones) and the rain from the fading dome.
 *
 * <p>Pure: every shape is a function of the plan's numbers, a seed and a time. The tunable numbers are in the
 * table below.
 */
public final class HeavenShapes {

    /** The dome's water surface and rings: its rings turn at 0.12 rad/s. */
    public static final LayerSpec DOME = new LayerSpec(2.5f, 1.0f, 0.12f, 0.6f, 1.2f, Colors.SKY, 1.0f, 0.0f);
    /** The thin energy lines over the dome's cap: 10, a pulse running up each every 2 s. */
    public static final LayerSpec DOME_LINES = new LayerSpec(2.0f, 1.0f, 0.08f, 0.6f, 1.5f, Colors.CYAN, 1.0f,
            10.0f);
    /** The big soap membranes turning inside the dome: 0.45 of its radius. */
    public static final LayerSpec DOME_MEMBRANES = new LayerSpec(1.0f, 1.0f, 0.15f, 0.5f, 1.0f, Colors.SKY, 0.45f,
            3.0f);
    /** The spheres circling the dome's rim. */
    public static final LayerSpec DOME_SPHERES = new LayerSpec(1.0f, 2.2f, 0.2f, 0.85f, 1.5f, Colors.PEARL, 0.92f,
            10.0f);
    /** The lights that align into meteor cores. */
    public static final LayerSpec ALIGN = new LayerSpec(2.0f, 0.6f, 0.0f, 0.85f, 1.8f, Colors.PEARL, 0.8f, 18.0f);
    /** A meteor: its shell is this many of its radii across, its trail this many radii long. */
    public static final LayerSpec METEOR = new LayerSpec(1.0f, 1.0f, 0.0f, 0.75f, 1.6f, Colors.SKY, 9.0f, 1.0f);
    /** The warning on the ground before a meteor lands. */
    public static final LayerSpec WARNING = new LayerSpec(1.0f, 1.0f, 0.6f, 0.8f, 1.5f, Colors.CYAN, 1.0f, 0.0f);
    /** A meteor's landing: 0.8 s. */
    public static final LayerSpec LANDING = new LayerSpec(0.8f, 1.0f, 0.0f, 0.75f, 1.2f, Colors.TURQUOISE, 1.0f,
            1.0f);
    /** A hazard zone a large meteor leaves: a shimmering pool that pulses. */
    public static final LayerSpec HAZARD = new LayerSpec(1.0f, 1.0f, 0.8f, 0.55f, 1.2f, Colors.LILAC, 1.0f, 0.0f);
    /** The divine meteor: water shell layers, rings turning 1.2 rad/s. */
    public static final LayerSpec DIVINE = new LayerSpec(1.0f, 1.0f, 1.2f, 0.7f, 1.6f, Colors.SKY, 1.0f, 14.0f);
    /** The divine meteor's crash: the spherical wave reaches 1.1 blast radii in 1.4 s. */
    public static final LayerSpec DIVINE_CRASH = new LayerSpec(1.4f, 1.0f, 10.0f, 0.75f, 1.4f, Colors.TURQUOISE,
            1.1f, 16.0f);
    /** The rain from the fading dome. */
    public static final LayerSpec RAIN = new LayerSpec(1.2f, 1.0f, 18.0f, 0.45f, 1.0f, Colors.SKY, 1.0f, 40.0f);

    /** The meteor sizes ({@code UltimatePlanPayload} size field). */
    public static final int SMALL = 0;
    public static final int MEDIUM = 1;
    public static final int LARGE = 2;
    public static final int SPECIAL = 3;

    /** A meteor sets off this far under the dome's centre, blocks. */
    public static final double START_DROP = 1.5;
    private static final double TAU = Math.PI * 2.0;

    private HeavenShapes() {
    }

    // -------------------------------------------------------------------------------------------- Dome.

    /**
     * The dome, its centre at (x, y, z), {@code radius} across, {@code share} risen (0..1) and {@code presence}
     * left (it fades as the divine meteor gathers it and at the end).
     */
    public static void dome(FxGeometry.Writer writer, double x, double y, double z, double radius, double share,
                            double presence, double time, ExpansionDetail detail, long seed) {
        double grow = ease(share);
        float left = (float) Math.max(0.0, Math.min(1.0, presence));
        if (!(grow > 0.0) || !(left > 0.0f) || !(radius > 1.0)) {
            return;
        }
        double reach = radius * (0.2 + 0.8 * grow);
        float alpha = detail.alpha(DOME.alpha() * left);
        // The water surface seen from below: a faint sheet, ripples and rainbow rings opening from the middle.
        WaterShapes.pool(writer, x, y, z, reach, Colors.mix(Colors.TURQUOISE, Colors.DEEP, 0.35f), alpha * 0.95f,
                detail.count(7, 3));
        WaterShapes.ripples(writer, x, y - 0.05, z, WaterShapes.Plane.GROUND, reach, detail.count(4, 2), time, 3.5,
                0.015, Colors.PEARL, alpha, seed);
        int rings = detail.count(6, 3);
        for (int ring = 1; ring <= rings; ring++) {
            double ringShare = ring / (double) rings;
            double open = Math.max(0.0, Math.min(1.0, grow * 1.6 - ringShare * 0.6));
            if (open <= 0.0) {
                continue;
            }
            double ringReach = reach * ringShare * 0.95;
            int color = Colors.soap(time * 0.05 + ringShare * 0.8);
            int next = Colors.soap(time * 0.05 + ringShare * 0.8 + 0.3);
            WaterShapes.Path path = WaterShapes.ring(x, y - 0.1, z, WaterShapes.Plane.GROUND, ringReach,
                    ringReach * 0.01, 7, time * 0.7 + ring, time * DOME.speed() * (ring % 2 == 0 ? 1 : -1), open);
            // Each rainbow ring is a wide band of tinted water with a thin bright edge.
            WaterShapes.line(writer, path, WaterShapes.ringSteps(ringReach), (float) Math.max(0.6, radius * 0.06),
                    Colors.alpha(color, alpha * 0.5f), Colors.alpha(next, alpha * 0.5f),
                    FxEffect.Material.TRANSLUCENT, 0.0f);
            WaterShapes.line(writer, path, WaterShapes.ringSteps(ringReach), (float) Math.max(0.12, radius * 0.01),
                    Colors.alpha(color, alpha * 0.5f), Colors.alpha(next, alpha * 0.5f), FxEffect.Material.EMISSIVE,
                    DOME.intensity());
        }
        // The cap: latitude rings and thin energy lines with pulses running up them to the top.
        double cap = reach * 0.55;
        // The cap's water: see-through bands of sky-blue water from the rim to the top, a body seen from below.
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            int shells = detail.count(6, 3);
            for (int shell = 0; shell < shells; shell++) {
                double angle = Math.PI * 0.5 * (shell + 0.5) / shells;
                double across = reach * Math.cos(angle);
                WaterShapes.line(writer, WaterShapes.ring(x, y + cap * Math.sin(angle), z, WaterShapes.Plane.GROUND,
                                across, across * 0.02, 5, time + shell, 0.0, grow), WaterShapes.ringSteps(across),
                        (float) (reach * 0.9 / shells), Colors.alpha(Colors.SKY, alpha * 0.3f),
                        Colors.alpha(Colors.TURQUOISE, alpha * 0.3f), FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
        int latitudes = detail.count(4, 2);
        for (int latitude = 1; latitude <= latitudes; latitude++) {
            double angle = Math.PI * 0.5 * latitude / (latitudes + 1.0);
            double across = reach * Math.cos(angle);
            WaterShapes.line(writer, WaterShapes.ring(x, y + cap * Math.sin(angle), z, WaterShapes.Plane.GROUND,
                            across, 0.0, 0, 0.0, 0.0, grow), WaterShapes.ringSteps(across), 0.1f,
                    Colors.alpha(Colors.SILVER, alpha * 0.5f), Colors.alpha(Colors.SKY, alpha * 0.5f),
                    FxEffect.Material.EMISSIVE, DOME.intensity());
        }
        int lines = detail.count((int) DOME_LINES.childRate(), 4);
        double[] pulse = new double[3];
        for (int line = 0; line < lines; line++) {
            double angle = time * DOME_LINES.speed() + line * TAU / lines;
            WaterShapes.Path meridian = (t, out) -> {
                double up = Math.PI * 0.5 * t;
                out[0] = x + Math.cos(angle) * reach * Math.cos(up);
                out[1] = y + cap * Math.sin(up);
                out[2] = z + Math.sin(angle) * reach * Math.cos(up);
            };
            WaterShapes.line(writer, meridian, 12, 0.06f, DOME_LINES.color(detail, left * (float) grow),
                    Colors.alpha(Colors.PEARL, alpha * 0.2f), FxEffect.Material.EMISSIVE, DOME_LINES.intensity());
            double run = time / DOME_LINES.seconds() + line / (double) lines;
            meridian.point(run - Math.floor(run), pulse);
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                writer.glow(pulse[0], pulse[1], pulse[2], 0.6f, DOME_LINES.color(detail, left),
                        FxEffect.Material.EMISSIVE, DOME_LINES.intensity());
            }
        }
        // Big soap membranes turning inside it.
        if (detail.has(FxQuality.MEDIUM)) {
            int membranes = detail.count((int) DOME_MEMBRANES.childRate(), 1);
            for (int membrane = 0; membrane < membranes; membrane++) {
                double tilt = 0.5 + membrane * 0.4;
                double spin = time * DOME_MEMBRANES.speed() + membrane * TAU / membranes;
                WaterShapes.Plane plane = WaterShapes.Plane.across(Math.sin(tilt) * Math.cos(spin), Math.cos(tilt),
                        Math.sin(tilt) * Math.sin(spin));
                double ox = Math.cos(spin) * reach * 0.3;
                double oz = Math.sin(spin) * reach * 0.3;
                WaterShapes.membrane(writer, x + ox, y + cap * 0.35, z + oz, plane,
                        reach * DOME_MEMBRANES.radius() * grow, time * 0.4, detail.alpha(DOME_MEMBRANES.alpha() * left),
                        detail.count(5, 2), detail.has(FxQuality.HIGH) ? 2 : 0, seed + membrane);
            }
        }
        // Spheres circling the rim, each with a glowing heart.
        int spheres = detail.count((int) DOME_SPHERES.childRate(), 4);
        for (int sphere = 0; sphere < spheres; sphere++) {
            double angle = time * DOME_SPHERES.speed() + sphere * TAU / spheres;
            double bob = Math.sin(time * 0.8 + sphere) * 1.2;
            double sx = x + Math.cos(angle) * reach * DOME_SPHERES.radius();
            double sz = z + Math.sin(angle) * reach * DOME_SPHERES.radius();
            float size = (float) (DOME_SPHERES.scale() * (0.7 + 0.6 * UltimateShapes.noise(seed, sphere)));
            if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                writer.bubble(sx, y + bob, sz, size, Colors.alpha(0xFFFFFFFF, alpha * 1.2f), sphere);
            }
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                writer.glow(sx, y + bob, sz, size * 0.35f, DOME_SPHERES.color(detail, left),
                        FxEffect.Material.EMISSIVE, DOME_SPHERES.intensity());
            }
        }
        // The bright core.
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            float beat = 0.85f + 0.15f * (float) Math.sin(time * 3.0);
            writer.glow(x, y + cap * 0.2, z, (float) (radius * 0.12 * grow * beat), Colors.alpha(Colors.PEARL,
                    alpha), FxEffect.Material.EMISSIVE, 2.0f);
            writer.glow(x, y + cap * 0.2, z, (float) (radius * 0.3 * grow), Colors.alpha(Colors.SKY, alpha * 0.35f),
                    FxEffect.Material.EMISSIVE, 1.2f);
        }
    }

    /**
     * The lights inside the dome aligning, {@code share} of the way (0..1): scattered points of light drift onto
     * rings under the dome and swell into meteor cores with shells of their own.
     */
    public static void align(FxGeometry.Writer writer, double x, double y, double z, double radius, double share,
                             double time, ExpansionDetail detail, long seed, float fade) {
        float lit = (float) Math.max(0.0, Math.min(1.0, share)) * fade;
        if (!(lit > 0.0f)) {
            return;
        }
        int count = detail.count((int) ALIGN.childRate(), 6);
        double settle = ease(share);
        for (int light = 0; light < count; light++) {
            double startAngle = UltimateShapes.noise(seed, light * 3) * TAU;
            double startReach = radius * ALIGN.radius() * Math.sqrt(UltimateShapes.noise(seed, light * 3 + 1));
            double startUp = (UltimateShapes.noise(seed, light * 3 + 2) - 0.2) * radius * 0.3;
            int ring = light % 3;
            double endAngle = light * TAU / count * 3.0 + ring * 0.4;
            double endReach = radius * (0.3 + 0.22 * ring);
            double angle = startAngle + (endAngle - startAngle) * settle;
            double reach = startReach + (endReach - startReach) * settle;
            double up = startUp * (1.0 - settle) - 1.0 * settle;
            double px = x + Math.cos(angle) * reach;
            double py = y + up;
            double pz = z + Math.sin(angle) * reach;
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                float twinkle = 0.7f + 0.3f * (float) Math.sin(time * 6.0 + light * 1.7);
                writer.glow(px, py, pz, (float) (ALIGN.scale() * (0.5 + settle)), ALIGN.color(detail, lit * twinkle),
                        FxEffect.Material.EMISSIVE, ALIGN.intensity());
            }
            if (settle > 0.55 && writer.accepts(FxEffect.Material.IRIDESCENT)) {
                float shell = (float) ((settle - 0.55) / 0.45);
                writer.bubble(px, py, pz, (float) (ALIGN.scale() * 2.4 * shell), Colors.alpha(0xFFFFFFFF,
                        detail.alpha(0.8f * lit * shell)), light);
            }
        }
    }

    // ------------------------------------------------------------------------------------------ Meteors.

    /** A meteor's radius as drawn: its blast radius is wide; the meteor itself is a fraction of it by size. */
    public static double meteorRadius(int size, double blastRadius) {
        double share = switch (size) {
            case SMALL -> 0.35;
            case MEDIUM -> 0.4;
            case LARGE -> 0.48;
            default -> 0.52;
        };
        return Math.max(0.6, Math.max(0.5, blastRadius) * share);
    }

    /**
     * Where a meteor is, {@code share} (0..1) of the way through its fall from under the dome to its landing:
     * slow at first, ever faster; variant 1 comes down on a slanting line, variant 2 sways, the others fall
     * straight. Written into {@code out}.
     */
    public static void meteorAt(double sx, double sy, double sz, double lx, double ly, double lz, int variant,
                                double share, long seed, double[] out) {
        double t = Math.max(0.0, Math.min(1.0, share));
        double fall = t * t * (0.6 + 0.4 * t);
        double sway = variant == 2 ? Math.sin(t * Math.PI * 2.0 + seed) * (1.0 - t) * 2.0 : 0.0;
        out[0] = sx + (lx - sx) * fall + sway;
        out[1] = sy + (ly - sy) * fall;
        out[2] = sz + (lz - sz) * fall + sway * 0.5;
    }

    /** Where a meteor sets off: under the dome, a little to the side of its landing (variant 1 slants more). */
    public static void meteorStart(double domeY, double lx, double lz, int variant, long seed, double[] out) {
        double angle = UltimateShapes.noise(seed, 1) * TAU;
        double offset = variant == 1 ? 9.0 : 3.0 * UltimateShapes.noise(seed, 2);
        out[0] = lx + Math.cos(angle) * offset;
        out[1] = domeY - START_DROP;
        out[2] = lz + Math.sin(angle) * offset;
    }

    /**
     * A meteor in flight: a soap shell round a water halo and a glowing core, rings by variant, and a long trail
     * back along its path ({@code tx, ty, tz}: a point it passed, behind it).
     *
     * @param variant 0 a clean cyan trail, 1 a spiral of bubbles round it, 2 a twin trail, 3 rings trailing behind
     */
    public static void meteor(FxGeometry.Writer writer, double x, double y, double z, double tx, double ty,
                              double tz, double radius, int size, int variant, double time, ExpansionDetail detail,
                              long seed, float fade) {
        if (!(radius > 0.05) || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(METEOR.alpha() * fade);
        int accent = switch (variant) {
            case 1 -> Colors.PEARL;
            case 2 -> Colors.TURQUOISE;
            case 3 -> Colors.LILAC;
            default -> Colors.CYAN;
        };
        if (size == SPECIAL) {
            accent = Colors.MAGENTA;
        }
        double dx = tx - x;
        double dy = ty - y;
        double dz = tz - z;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length > 1.0e-6) {
            dx /= length;
            dy /= length;
            dz /= length;
        } else {
            dy = 1.0;
        }
        double trail = Math.min(length, radius * METEOR.radius());
        double ux = dx;
        double uy = dy;
        double uz = dz;
        // The trail: a ribbon of water thinning behind it, foam along it.
        WaterShapes.band(writer, (t, out) -> {
            out[0] = x + ux * trail * t;
            out[1] = y + uy * trail * t;
            out[2] = z + uz * trail * t;
        }, 10, (float) (radius * 2.4), Colors.mix(accent, Colors.PEARL, 0.4f), Colors.DEEP, alpha, false, 0.4f);
        WaterShapes.foam(writer, (t, out) -> {
            double s = t * 0.6;
            out[0] = x + ux * trail * s;
            out[1] = y + uy * trail * s;
            out[2] = z + uz * trail * s;
        }, detail.count(6, 2), radius * 0.9, radius * 0.8, alpha * 0.8f, time, seed + 5);
        if (variant == 2 && detail.has(FxQuality.MEDIUM)) {
            WaterShapes.Plane plane = WaterShapes.Plane.across(ux, uy, uz);
            for (int side = -1; side <= 1; side += 2) {
                double offset = radius * 0.8 * side;
                WaterShapes.band(writer, (t, out) -> {
                    out[0] = x + ux * trail * t + plane.ux() * offset * (0.4 + t);
                    out[1] = y + uy * trail * t + plane.uy() * offset * (0.4 + t);
                    out[2] = z + uz * trail * t + plane.uz() * offset * (0.4 + t);
                }, 8, (float) (radius * 0.5), Colors.TURQUOISE, Colors.SKY, alpha * 0.7f, true, 0.4f);
            }
        }
        if (variant == 1 && writer.accepts(FxEffect.Material.IRIDESCENT)) {
            WaterShapes.Plane plane = WaterShapes.Plane.across(ux, uy, uz);
            int bubbles = detail.count(8, 3);
            for (int bubble = 0; bubble < bubbles; bubble++) {
                double t = (bubble + 0.5) / bubbles;
                double angle = time * 5.0 + t * TAU * 2.0;
                double reach = radius * (0.8 + t);
                writer.bubble(x + ux * trail * t + (plane.ux() * Math.cos(angle) + plane.vx() * Math.sin(angle))
                                * reach, y + uy * trail * t + (plane.uy() * Math.cos(angle) + plane.vy()
                                * Math.sin(angle)) * reach, z + uz * trail * t + (plane.uz() * Math.cos(angle)
                                + plane.vz() * Math.sin(angle)) * reach, (float) (radius * 0.45 * (1.0 - t * 0.6)),
                        Colors.alpha(0xFFFFFFFF, alpha * (float) (1.0 - t)), bubble);
            }
        }
        if (variant == 3 || size >= LARGE) {
            WaterShapes.Plane plane = WaterShapes.Plane.across(ux, uy, uz);
            int rings = variant == 3 ? 3 : 1;
            for (int ring = 0; ring < rings; ring++) {
                double phase = time * 2.0 + ring / (double) rings;
                phase -= Math.floor(phase);
                double back = trail * 0.5 * phase;
                double reach = radius * (1.2 + phase);
                WaterShapes.line(writer, WaterShapes.ring(x + ux * back, y + uy * back, z + uz * back, plane, reach,
                                0.0, 0, 0.0, 0.0, 1.0), WaterShapes.ringSteps(reach), (float) Math.max(0.05,
                                radius * 0.08), Colors.alpha(accent, alpha * (float) (1.0 - phase)),
                        Colors.alpha(Colors.PEARL, alpha * (float) (1.0 - phase)), FxEffect.Material.EMISSIVE,
                        METEOR.intensity());
            }
        }
        // The body: soap shell, water halo, glowing core.
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            writer.bubble(x, y, z, (float) (radius * 2.4), Colors.alpha(0xFFFFFFFF, alpha * 1.2f), (float) seed);
        }
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            writer.glow(x, y, z, (float) (radius * 2.6), Colors.alpha(Colors.mix(accent, Colors.DEEP, 0.3f),
                    alpha * 0.35f), FxEffect.Material.TRANSLUCENT, 0.0f);
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            float pulse = 0.85f + 0.15f * (float) Math.sin(time * 9.0 + seed);
            writer.glow(x, y, z, (float) (radius * 0.7 * pulse), Colors.alpha(Colors.PEARL, alpha),
                    FxEffect.Material.EMISSIVE, METEOR.intensity());
            writer.glow(x, y, z, (float) (radius * 2.2), Colors.alpha(accent, alpha * 0.45f),
                    FxEffect.Material.EMISSIVE, 1.0f);
        }
    }

    /**
     * The warning where a meteor will land, {@code progress} (0..1) of the way from its spawn to its landing: a ring
     * of its blast radius, a see-through disc filling in from the middle, a dashed ring turning faster and faster;
     * large and special ones add a second ring and a thin beam of light up into the sky.
     */
    public static void warning(FxGeometry.Writer writer, double x, double y, double z, double radius, int size,
                               double progress, double time, ExpansionDetail detail, float fade) {
        double share = Math.max(0.0, Math.min(1.0, progress));
        if (!(fade > 0.0f) || !(radius > 0.1)) {
            return;
        }
        double ground = y + 0.06;
        int color = size == SPECIAL ? Colors.MAGENTA : size == LARGE ? Colors.SKY : WARNING.color();
        double beat = Math.abs(Math.sin(time * Math.PI * (1.5 + 6.0 * share)));
        float alpha = detail.alpha(WARNING.alpha() * fade * (float) (0.55 + 0.45 * beat));
        float width = (float) Math.max(0.18, radius * 0.05);
        WaterShapes.line(writer, WaterShapes.ring(x, ground, z, WaterShapes.Plane.GROUND, radius, 0.0, 0, 0.0, 0.0,
                Math.min(1.0, share * 4.0)), WaterShapes.ringSteps(radius), width, Colors.alpha(color, alpha),
                Colors.alpha(Colors.PEARL, alpha), FxEffect.Material.EMISSIVE, WARNING.intensity());
        WaterShapes.pool(writer, x, ground - 0.02, z, Math.max(0.1, radius * share), Colors.alpha(color, 0xFF),
                detail.alpha(0.45f * fade), detail.count(3, 1));
        WaterShapes.line(writer, WaterShapes.ring(x, ground - 0.01, z, WaterShapes.Plane.GROUND, radius * 0.92, 0.0,
                        0, 0.0, 0.0, 1.0), WaterShapes.ringSteps(radius), (float) (radius * 0.16),
                Colors.alpha(color, detail.alpha(0.25f * fade)), Colors.alpha(color, detail.alpha(0.25f * fade)),
                FxEffect.Material.TRANSLUCENT, 0.0f);
        for (int dash = 0; dash < 8; dash++) {
            WaterShapes.line(writer, WaterShapes.ring(x, ground, z, WaterShapes.Plane.GROUND, radius * 0.7, 0.0, 0,
                            0.0, dash * TAU / 8.0 + time * (0.6 + 3.0 * share), 0.06), 3, width * 0.8f,
                    Colors.alpha(color, alpha * 0.8f), Colors.alpha(color, alpha * 0.8f), FxEffect.Material.EMISSIVE,
                    WARNING.intensity());
        }
        if (size >= LARGE) {
            WaterShapes.line(writer, WaterShapes.ring(x, ground, z, WaterShapes.Plane.GROUND, radius * 1.15, 0.0, 0,
                            0.0, -time, 1.0), WaterShapes.ringSteps(radius), width * 0.7f, Colors.alpha(color, alpha),
                    Colors.alpha(color, alpha), FxEffect.Material.EMISSIVE, WARNING.intensity());
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                writer.segment(x, ground, z, (float) (0.25 + 0.3 * share), Colors.alpha(color, alpha * 0.8f), x,
                        ground + 18.0, z, 0.05f, Colors.alpha(color, 0.0f), FxEffect.Material.EMISSIVE, 1.4f);
            }
        }
    }

    /**
     * A meteor's landing, {@code age} seconds after it: a splash crown, a low wall of water spreading to its blast
     * radius, ripples; large and special ones add a sphere of water rings and big bubbles flying out (the special
     * one's bursting into small ones).
     */
    public static void landing(FxGeometry.Writer writer, double x, double y, double z, double radius, int size,
                               double age, double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / (LANDING.seconds() * (1.0 + 0.4 * size));
        if (!(share >= 0.0) || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(LANDING.alpha() * fade);
        if (share < 1.0) {
            double reach = radius * (1.0 - (1.0 - share) * (1.0 - share));
            WaterShapes.crown(writer, x, y, z, Math.max(0.4, radius * 0.25), radius * (0.5 + 0.25 * size),
                    Math.min(0.99, share * 1.2), detail.count(6 + size * 3, 4), Colors.TURQUOISE, alpha, seed);
            WaterShapes.wall(writer, x, y, z, Math.max(0.4, reach), radius * 0.25 * (1.0 - share),
                    detail.count((int) Math.ceil(reach * 3.0), 10), Colors.DEEP, alpha * (float) (1.0 - share),
                    time, seed + 1);
            if (size >= LARGE && writer.accepts(FxEffect.Material.EMISSIVE)) {
                int rings = 5;
                double sphere = radius * 0.8 * Math.sqrt(share);
                for (int ring = 1; ring < rings; ring++) {
                    double latitude = Math.PI * 0.5 * ring / rings;
                    double across = sphere * Math.cos(latitude);
                    WaterShapes.line(writer, WaterShapes.ring(x, y + sphere * Math.sin(latitude), z,
                                    WaterShapes.Plane.GROUND, Math.max(0.05, across), 0.0, 0, 0.0, 0.0, 1.0),
                            WaterShapes.ringSteps(across), 0.1f, Colors.alpha(Colors.soap(ring * 0.2 + seed % 7),
                                    alpha * (float) (1.0 - share)), Colors.alpha(Colors.SKY,
                                    alpha * (float) (1.0 - share)), FxEffect.Material.EMISSIVE, LANDING.intensity());
                }
            }
        }
        WaterShapes.ripples(writer, x, y + 0.05, z, WaterShapes.Plane.GROUND, radius * 1.4, detail.count(2, 1),
                Math.min(age, 1.99), 2.0, 0.02, Colors.SKY, alpha * (float) Math.max(0.0, 1.0 - age / 2.0), seed + 2);
        if (size >= LARGE) {
            WaterShapes.burst(writer, x, y + 0.5, z, detail.count(size == SPECIAL ? 8 : 5, 2), age, 6.0,
                    radius * 0.3, size == SPECIAL ? 0.6 : 99.0, 2.4, 0xFFFFFFFF, alpha, seed + 3);
        }
    }

    /**
     * A hazard zone a large meteor left, {@code share} (0..1) through its life: a shimmering pool of soap water
     * {@code radius} across with a pulsing rim, bubbles rising off it, fading out at the end.
     */
    public static void hazard(FxGeometry.Writer writer, double x, double y, double z, double radius, double share,
                              double time, ExpansionDetail detail, long seed, float fade) {
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f) || !(radius > 0.2)) {
            return;
        }
        float left = (float) Math.min(1.0, Math.min(share * 8.0, (1.0 - share) * 5.0)) * fade;
        float pulse = 0.7f + 0.3f * (float) Math.sin(time * TAU * HAZARD.speed());
        WaterShapes.membrane(writer, x, y + 0.05, z, WaterShapes.Plane.GROUND, radius, time * 0.5,
                detail.alpha(HAZARD.alpha() * left), detail.count(4, 2), detail.has(FxQuality.MEDIUM) ? 2 : 0, seed);
        WaterShapes.line(writer, WaterShapes.ring(x, y + 0.08, z, WaterShapes.Plane.GROUND, radius, radius * 0.04, 5,
                        time * 2.0, time * 0.4, 1.0), WaterShapes.ringSteps(radius), 0.12f,
                HAZARD.color(detail, left * pulse), Colors.alpha(Colors.MAGENTA, detail.alpha(0.6f * left * pulse)),
                FxEffect.Material.EMISSIVE, HAZARD.intensity());
        WaterShapes.rising(writer, x, y + 0.1, z, radius * 0.8, 2.0, detail.count(6, 2), time, 1.0, 0.35,
                0xFFFFFFFF, detail.alpha(0.7f * left), seed + 1);
    }

    // ------------------------------------------------------------------------------------ Divine meteor.

    /**
     * The divine meteor: layers of water shell round a soap film and a bright core, three water rings turning
     * round it on tilted axes, bubbles circling; while it forms ({@code form} under 1), streams of water drawn in
     * from the dome's rim feed it.
     */
    public static void divine(FxGeometry.Writer writer, double x, double y, double z, double radius, double form,
                              double domeRadius, double time, ExpansionDetail detail, long seed, float fade) {
        double grow = ease(form);
        double size = radius * (0.1 + 0.9 * grow);
        if (!(size > 0.05) || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(DIVINE.alpha() * fade);
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            for (int layer = 0; layer < 3; layer++) {
                writer.glow(x, y, z, (float) (size * (2.0 + layer * 0.35)), Colors.alpha(Colors.water(0.3f
                        + layer * 0.2f), alpha * (0.6f - layer * 0.15f)), FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            writer.bubble(x, y, z, (float) (size * 2.1), Colors.alpha(0xFFFFFFFF, alpha * 1.2f), (float) seed);
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            float beat = 0.85f + 0.15f * (float) Math.sin(time * 5.0);
            writer.glow(x, y, z, (float) (size * 0.7 * beat), Colors.alpha(Colors.PEARL, alpha),
                    FxEffect.Material.EMISSIVE, DIVINE.intensity());
            writer.glow(x, y, z, (float) (size * 1.6), Colors.alpha(Colors.SKY, alpha * 0.5f),
                    FxEffect.Material.EMISSIVE, 1.2f);
        }
        for (int ring = 0; ring < 3; ring++) {
            double tilt = 0.4 + ring * 0.55;
            double spin = time * DIVINE.speed() * (ring % 2 == 0 ? 1.0 : -0.8) + ring * 2.1;
            WaterShapes.Plane plane = WaterShapes.Plane.across(Math.sin(tilt) * Math.cos(spin * 0.2), Math.cos(tilt),
                    Math.sin(tilt) * Math.sin(spin * 0.2));
            double reach = size * (1.35 + ring * 0.25);
            WaterShapes.band(writer, WaterShapes.ring(x, y, z, plane, reach, reach * 0.03, 5, time * 3.0, spin,
                    0.8), WaterShapes.ringSteps(reach), (float) Math.max(0.3, size * 0.2), Colors.TURQUOISE,
                    Colors.DEEP, alpha, false, 0.4f);
        }
        UltimateShapes.orbiters(writer, x, y, z, size * 1.9, detail.count(10, 4), time * 0.9, size * 0.25, seed + 3,
                alpha);
        if (grow < 1.0 && domeRadius > 1.0) {
            int streams = detail.count(8, 3);
            for (int stream = 0; stream < streams; stream++) {
                double angle = stream * TAU / streams + time * 0.15;
                double phase = time * 0.7 + stream * 0.37;
                phase -= Math.floor(phase);
                double from = domeRadius * 0.95;
                WaterShapes.band(writer, (t, out) -> {
                    double reach = from + (size - from) * t;
                    double curl = angle + t * 0.8;
                    out[0] = x + Math.cos(curl) * reach;
                    out[1] = y - Math.sin(Math.PI * t) * 2.0;
                    out[2] = z + Math.sin(curl) * reach;
                }, 16, 0.5f, Colors.SKY, Colors.TURQUOISE, alpha * (float) (1.0 - grow) * (float) (0.5 + 0.5
                        * phase), true, 0.6f);
            }
        }
    }

    /** The divine meteor's trail from where it set off down to where it is: water, foam and a helix of bubbles. */
    public static void divineTrail(FxGeometry.Writer writer, double sx, double sy, double sz, double x, double y,
                                   double z, double radius, double time, ExpansionDetail detail, long seed,
                                   float fade) {
        double length = Math.sqrt((sx - x) * (sx - x) + (sy - y) * (sy - y) + (sz - z) * (sz - z));
        if (!(length > 0.5) || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(0.6f * fade);
        WaterShapes.band(writer, (t, out) -> {
            out[0] = x + (sx - x) * t;
            out[1] = y + (sy - y) * t;
            out[2] = z + (sz - z) * t;
        }, 16, (float) (radius * 1.6), Colors.mix(Colors.SKY, Colors.PEARL, 0.4f), Colors.TURQUOISE, alpha, false,
                0.7f);
        WaterShapes.foam(writer, (t, out) -> {
            double s = t * 0.6;
            out[0] = x + (sx - x) * s;
            out[1] = y + (sy - y) * s;
            out[2] = z + (sz - z) * s;
        }, detail.count(14, 4), radius * 0.6, radius * 0.9, alpha, time, seed);
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            int bubbles = detail.count(14, 4);
            for (int bubble = 0; bubble < bubbles; bubble++) {
                double t = (bubble + (time * 2.0) % 1.0) / bubbles;
                double angle = time * 4.0 + t * TAU * 3.0;
                double reach = radius * (1.1 + t * 1.5);
                writer.bubble(x + (sx - x) * t * 0.7 + Math.cos(angle) * reach, y + (sy - y) * t * 0.7,
                        z + (sz - z) * t * 0.7 + Math.sin(angle) * reach, (float) (radius * 0.35 * (1.0 - t * 0.5)),
                        Colors.alpha(0xFFFFFFFF, alpha * (float) (1.0 - t)), bubble);
            }
        }
    }

    /**
     * The divine meteor's crash, {@code age} seconds after it: a spherical wave of water rings swelling out, walls
     * of water, rising mounds of foam, big bubbles flying out (most bursting into small ones) and a wide pool
     * fading slowly over {@code linger} seconds.
     */
    public static void divineCrash(FxGeometry.Writer writer, double x, double y, double z, double blast, double age,
                                   double linger, double time, ExpansionDetail detail, long seed, float fade) {
        if (!(age >= 0.0) || !(fade > 0.0f) || !(blast > 0.5)) {
            return;
        }
        float alpha = detail.alpha(DIVINE_CRASH.alpha() * fade);
        double share = age / DIVINE_CRASH.seconds();
        if (share < 1.0) {
            double sphere = blast * DIVINE_CRASH.radius() * (1.0 - (1.0 - share) * (1.0 - share));
            float left = (float) (1.0 - share);
            int rings = detail.count(8, 4);
            for (int ring = 1; ring < rings; ring++) {
                double latitude = Math.PI * 0.5 * ring / rings;
                double across = sphere * Math.cos(latitude);
                WaterShapes.band(writer, WaterShapes.ring(x, y + sphere * Math.sin(latitude) * 0.75, z,
                                WaterShapes.Plane.GROUND, Math.max(0.1, across), across * 0.02, 6, time * 3.0 + ring,
                                0.0, 1.0), WaterShapes.ringSteps(across), (float) Math.max(0.3, blast * 0.05),
                        Colors.water(0.2f + 0.1f * ring), Colors.PEARL, alpha * left, false, 0.5f);
            }
            WaterShapes.crown(writer, x, y, z, blast * 0.25, blast * 0.9, Math.min(0.99, share), detail.count(16, 8),
                    Colors.TURQUOISE, alpha, seed + 4);
            WaterShapes.wall(writer, x, y, z, Math.max(0.5, sphere * 1.05), blast * 0.5 * left,
                    detail.count((int) Math.ceil(sphere * 2.5), 16), Colors.DEEP, alpha * left, time, seed);
            if (age < 0.25 && writer.accepts(FxEffect.Material.ADDITIVE)) {
                writer.glow(x, y + blast * 0.3, z, (float) (blast * 1.6), Colors.alpha(Colors.PEARL,
                        detail.alpha((float) (0.45 * (1.0 - age / 0.25)) * fade)), FxEffect.Material.ADDITIVE, 1.0f);
            }
        }
        // Mounds of foam rising round the crash and settling.
        float foamLeft = (float) Math.max(0.0, 1.0 - age / Math.max(1.0, linger * 0.7)) * fade;
        if (foamLeft > 0.0f) {
            int mounds = detail.count(7, 3);
            for (int mound = 0; mound < mounds; mound++) {
                double angle = mound * TAU / mounds + UltimateShapes.noise(seed, mound) * 0.6;
                double reach = blast * (0.35 + 0.4 * UltimateShapes.noise(seed, mound + 20)) * Math.min(1.0,
                        age / 1.2);
                double mx = x + Math.cos(angle) * reach;
                double mz = z + Math.sin(angle) * reach;
                double rise = Math.min(1.0, age / 0.8) * blast * 0.12;
                WaterShapes.foam(writer, WaterShapes.helix(mx, y, mz, blast * 0.08, rise, 1.0, mound), 6,
                        blast * 0.1, blast * 0.06, detail.alpha(0.8f * foamLeft), time, seed + mound * 3L);
            }
        }
        WaterShapes.burst(writer, x, y + blast * 0.2, z, detail.count((int) DIVINE_CRASH.childRate(), 5), age,
                DIVINE_CRASH.speed(), blast * 0.12, 0.8, 3.5, 0xFFFFFFFF, alpha, seed + 7);
        float pool = (float) Math.max(0.0, 1.0 - age / Math.max(1.0, linger)) * fade;
        if (pool > 0.0f) {
            WaterShapes.pool(writer, x, y + 0.04, z, blast * Math.min(1.0, age / 1.5 + 0.2), Colors.TURQUOISE,
                    detail.alpha(0.35f * pool), detail.count(6, 2));
            WaterShapes.ripples(writer, x, y + 0.06, z, WaterShapes.Plane.GROUND, blast, detail.count(3, 1), time,
                    2.5, 0.02, Colors.SKY, detail.alpha(0.5f * pool), seed + 9);
        }
    }

    /**
     * Rain from the fading dome: streaks falling over the area ({@code radius} round x, z) from {@code top} to the
     * ground at {@code y}, {@code share} of its fade gone.
     */
    public static void rain(FxGeometry.Writer writer, double x, double y, double z, double radius, double top,
                            double share, double time, ExpansionDetail detail, long seed, float fade) {
        float left = (float) (1.0 - Math.max(0.0, Math.min(1.0, share))) * fade;
        if (!(left > 0.0f) || !writer.accepts(FxEffect.Material.TRANSLUCENT) || !(top > y)) {
            return;
        }
        int drops = detail.count((int) RAIN.childRate(), 6);
        double height = top - y;
        for (int drop = 0; drop < drops; drop++) {
            double cycle = time * RAIN.speed() / height + UltimateShapes.noise(seed, drop);
            double phase = cycle - Math.floor(cycle);
            long round = (long) Math.floor(cycle);
            double angle = UltimateShapes.noise(seed + round, drop + 100) * TAU;
            double reach = radius * Math.sqrt(UltimateShapes.noise(seed + round, drop + 200));
            double dx = x + Math.cos(angle) * reach;
            double dz = z + Math.sin(angle) * reach;
            double dy = top - height * phase;
            writer.segment(dx, dy + 1.2, dz, 0.03f, Colors.alpha(Colors.SKY, 0.0f), dx, dy, dz, 0.06f,
                    Colors.alpha(Colors.PEARL, detail.alpha(RAIN.alpha() * left)), FxEffect.Material.TRANSLUCENT,
                    0.0f);
        }
    }

    private static double ease(double share) {
        double clamped = Double.isFinite(share) ? Math.max(0.0, Math.min(1.0, share)) : 0.0;
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
