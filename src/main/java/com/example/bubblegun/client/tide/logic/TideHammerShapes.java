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
 * The Tidal Breaker's look, drawn round the hammer and where it strikes: the water arc a swing drags behind the head
 * (thin and quick for the light combo, heavy and ringed for the overhead blow), the glowing head, the whirlpool that
 * gathers round it while it charges and the pulsing shell at full charge, Ocean Pressure on the core (a glow and up
 * to five small water rings), the local splash of a hit, the impact wave of a heavy blow, the critical's deep water
 * pulse, the landing wave, Tidal Impact (a water circle, a ring wave, cracks of water spreading over the ground with
 * foam jets at their ends, big bubbles rising and popping, a soap film), Ocean Breaker (a crested wave rolling forward,
 * its wake and the bubble blast it ends in, richer with the charge level) and World Tidebreaker (a sea gathering in a
 * ring high over the arena, huge rings round the hammer, then the blow: a great ring wave, columns of water, bubbles
 * out of the ground, a chain of secondary blasts and a wide film of soap solution) - grand, but kept see-through and
 * high so it never hides the arena.
 *
 * <p>Pure: every shape is a function of its numbers, a seed and a time. The tunable numbers are in the table below.
 */
public final class TideHammerShapes {

    /** The water a swing drags: 0.5 blocks wide for a light swing (heavy swings double it), drops flung off. */
    public static final LayerSpec ARC = new LayerSpec(0.35f, 0.5f, 0.0f, 0.7f, 1.0f, Colors.TURQUOISE, 1.0f, 6.0f);
    /** The heavy blow's glowing head and its rings: 3 rings turning 4 rad/s. */
    public static final LayerSpec HEAD = new LayerSpec(1.0f, 0.55f, 4.0f, 0.7f, 1.6f, Colors.SKY, 0.6f, 3.0f);
    /** The charge's whirlpool: arms of water turning faster as it fills. */
    public static final LayerSpec WHIRL = new LayerSpec(1.0f, 1.0f, 6.0f, 0.65f, 1.2f, Colors.TURQUOISE, 1.1f, 3.0f);
    /** Ocean Pressure on the core: up to five small rings turning 2.5 rad/s. */
    public static final LayerSpec PRESSURE = new LayerSpec(1.0f, 0.18f, 2.5f, 0.8f, 1.6f, Colors.CYAN, 0.22f, 5.0f);
    /** A hit's local splash: 0.6 s. */
    public static final LayerSpec SPLASH = new LayerSpec(0.6f, 1.0f, 0.0f, 0.75f, 1.0f, Colors.TURQUOISE, 1.0f,
            8.0f);
    /** A heavy blow's impact wave: out to 3.5 blocks in 0.7 s. */
    public static final LayerSpec WAVE = new LayerSpec(0.7f, 0.9f, 0.0f, 0.7f, 1.0f, Colors.TURQUOISE, 3.5f, 1.5f);
    /** The critical's deep pulse: 0.8 s, 2.5 blocks. */
    public static final LayerSpec PULSE = new LayerSpec(0.8f, 1.0f, 0.0f, 0.75f, 1.6f, Colors.DEEP, 2.5f, 0.0f);
    /** Tidal Impact: 2.2 s, cracks reaching its radius, foam jets at their ends, bubbles rising. */
    public static final LayerSpec TIDAL = new LayerSpec(2.2f, 1.0f, 0.0f, 0.75f, 1.2f, Colors.TURQUOISE, 1.0f,
            10.0f);
    /** Ocean Breaker's wave: 3 blocks tall, 5 wide at level 1. */
    public static final LayerSpec BREAKER = new LayerSpec(1.0f, 3.0f, 0.0f, 0.75f, 1.0f, Colors.TURQUOISE, 5.0f,
            1.0f);
    /** World Tidebreaker: the sea gathers 14 blocks up, the blow's wave reaches 1.4 radii in 1.6 s. */
    public static final LayerSpec WORLD = new LayerSpec(1.6f, 14.0f, 0.3f, 0.55f, 1.2f, Colors.TURQUOISE, 1.4f,
            12.0f);

    /** The most Ocean Pressure stacks. */
    public static final int MAX_PRESSURE = 5;
    private static final double TAU = Math.PI * 2.0;

    private TideHammerShapes() {
    }

    // ------------------------------------------------------------------------------------------- Swings.

    /**
     * The water a swing drags behind the hammer's head: a ribbon through the head's recent positions (oldest first),
     * thicker and darker for a heavy swing, thinning to nothing at its tail, with drops flung off it.
     *
     * @param path   the head's recent positions, x, y, z back to back (oldest first)
     * @param points how many positions there are
     * @param heavy  whether it is the heavy overhead blow
     */
    public static void arc(FxGeometry.Writer writer, double[] path, int points, boolean heavy, double time,
                           ExpansionDetail detail, long seed, float fade) {
        int count = Math.min(points, path.length / 3);
        if (count < 2 || !(fade > 0.0f)) {
            return;
        }
        float width = ARC.scale() * (heavy ? 2.0f : 1.0f);
        int body = heavy ? Colors.DEEP : Colors.TURQUOISE;
        WaterShapes.Path ribbon = WaterShapes.through(path, count);
        WaterShapes.band(writer, ribbon, Math.min(WaterShapes.MAX_STEPS, count * 2), width, body, Colors.SKY,
                detail.alpha(ARC.alpha() * fade), true, heavy ? 0.5f : 0.35f);
        if (!writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            return;
        }
        int drops = detail.count((int) ARC.childRate() * (heavy ? 2 : 1), 2);
        double[] at = new double[3];
        for (int drop = 0; drop < drops; drop++) {
            double t = 0.3 + 0.7 * UltimateShapes.noise(seed, drop);
            ribbon.point(t, at);
            double fall = (time * 2.0 + UltimateShapes.noise(seed, drop + 30)) % 1.0;
            writer.glow(at[0] + (UltimateShapes.noise(seed, drop + 60) - 0.5) * 0.6, at[1] - fall * fall * 0.8,
                    at[2] + (UltimateShapes.noise(seed, drop + 90) - 0.5) * 0.6, (float) (0.12 + 0.1 * t),
                    Colors.alpha(Colors.PEARL, detail.alpha(0.7f * fade * (float) (1.0 - fall))),
                    FxEffect.Material.TRANSLUCENT, 0.0f);
        }
    }

    /**
     * The hammer's head glowing for a heavy blow: a water halo, a bright heart and rings turning round the haft's
     * axis (ax, ay, az), {@code power} 0..1.
     */
    public static void head(FxGeometry.Writer writer, double x, double y, double z, double ax, double ay, double az,
                            double power, double time, ExpansionDetail detail, float fade) {
        float lit = (float) Math.max(0.0, Math.min(1.0, power)) * fade;
        if (!(lit > 0.0f)) {
            return;
        }
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            writer.glow(x, y, z, HEAD.scale() * 2.4f, Colors.alpha(Colors.TURQUOISE, detail.alpha(0.45f * lit)),
                    FxEffect.Material.TRANSLUCENT, 0.0f);
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            writer.glow(x, y, z, HEAD.scale(), HEAD.color(detail, lit), FxEffect.Material.EMISSIVE, HEAD.intensity());
        }
        WaterShapes.Plane plane = WaterShapes.Plane.across(ax, ay, az);
        int rings = detail.count((int) HEAD.childRate(), 1);
        for (int ring = 0; ring < rings; ring++) {
            double reach = HEAD.radius() * (1.0 + 0.35 * ring);
            WaterShapes.band(writer, WaterShapes.ring(x, y, z, plane, reach, reach * 0.06, 4, time * 3.0 + ring,
                            time * HEAD.speed() * (ring % 2 == 0 ? 1 : -1), 0.7), 18, 0.14f, Colors.TURQUOISE,
                    Colors.SKY, detail.alpha(HEAD.alpha() * lit), false, 0.6f);
        }
    }

    /**
     * The whirlpool round the head while the hammer charges, {@code charge} 0..1: arms of water spiralling in round
     * the haft's axis, faster and tighter as it fills; at full charge ({@code full}) a soap shell pulses round it.
     */
    public static void whirlpool(FxGeometry.Writer writer, double x, double y, double z, double ax, double ay,
                                 double az, double charge, boolean full, double time, ExpansionDetail detail,
                                 long seed, float fade) {
        double share = Math.max(0.0, Math.min(1.0, charge));
        if (!(share > 0.0) || !(fade > 0.0f)) {
            return;
        }
        WaterShapes.Plane plane = WaterShapes.Plane.across(ax, ay, az);
        double outer = WHIRL.radius() * (1.0 - 0.3 * share);
        int arms = detail.count((int) WHIRL.childRate(), 2);
        double turn = time * WHIRL.speed() * (0.4 + share);
        double axisLength = Math.max(1.0e-6, Math.sqrt(ax * ax + ay * ay + az * az));
        double nx = ax / axisLength;
        double ny = ay / axisLength;
        double nz = az / axisLength;
        double climb = outer * 0.8;
        for (int arm = 0; arm < arms; arm++) {
            double start = turn + arm * TAU / arms;
            // Each arm spirals in round the head while it climbs the haft: a funnel, not a flat disc.
            WaterShapes.band(writer, (t, out) -> {
                double angle = start + TAU * 0.9 * t;
                double reach = outer * (1.0 - 0.75 * t);
                double lift = (t - 0.5) * climb;
                plane.at(x + nx * lift, y + ny * lift, z + nz * lift, Math.cos(angle) * reach,
                        Math.sin(angle) * reach, out);
            }, 16, (float) (0.12 + 0.12 * share), Colors.DEEP, Colors.TURQUOISE,
                    detail.alpha(WHIRL.alpha() * fade * (float) (0.4 + 0.6 * share)), true, 0.4f);
        }
        UltimateShapes.orbiters(writer, x, y, z, outer * 0.9, detail.count(6, 2), turn * 0.7, 0.14, seed,
                detail.alpha(fade * (float) share));
        if (full) {
            float pulse = 0.75f + 0.25f * (float) Math.sin(time * 9.0);
            if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                writer.bubble(x, y, z, (float) (outer * 1.4 * pulse), Colors.alpha(0xFFFFFFFF,
                        detail.alpha(0.8f * fade)), (float) (seed % 997));
            }
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                writer.glow(x, y, z, (float) (outer * 0.5 * pulse), Colors.alpha(Colors.SKY,
                        detail.alpha(0.7f * fade)), FxEffect.Material.EMISSIVE, 1.6f);
            }
        }
    }

    /**
     * Ocean Pressure on the hammer's core: a glow growing with the stacks and one small water ring per stack turning
     * round the haft's axis. {@code scale} shrinks it for the first-person view.
     *
     * @param stacks 0 to {@link #MAX_PRESSURE}
     */
    public static void pressure(FxGeometry.Writer writer, double x, double y, double z, double ax, double ay,
                                double az, int stacks, double scale, double time, ExpansionDetail detail,
                                float fade) {
        int filled = Math.max(0, Math.min(MAX_PRESSURE, stacks));
        if (filled == 0 || !(fade > 0.0f) || !(scale > 0.0)) {
            return;
        }
        float share = filled / (float) MAX_PRESSURE;
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            float beat = 0.85f + 0.15f * (float) Math.sin(time * (3.0 + 2.0 * filled));
            writer.glow(x, y, z, (float) (PRESSURE.scale() * (0.6 + share) * scale * beat),
                    PRESSURE.color(detail, fade * (0.5f + 0.5f * share)), FxEffect.Material.EMISSIVE,
                    PRESSURE.intensity());
        }
        WaterShapes.Plane plane = WaterShapes.Plane.across(ax, ay, az);
        for (int ring = 0; ring < filled; ring++) {
            double reach = PRESSURE.radius() * scale * (1.0 + 0.3 * ring);
            double tilt = ring * 0.6;
            double turn = time * PRESSURE.speed() * (ring % 2 == 0 ? 1 : -1) + tilt;
            WaterShapes.line(writer, WaterShapes.ring(x + plane.ux() * Math.sin(tilt) * 0.02 * scale, y,
                            z + plane.uz() * Math.sin(tilt) * 0.02 * scale, plane, reach, 0.0, 0, 0.0, turn, 0.75),
                    WaterShapes.MIN_RING_STEPS, (float) (0.03 * scale), Colors.alpha(Colors.TURQUOISE,
                            detail.alpha(0.8f * fade)), Colors.alpha(Colors.SKY, 0.0f), FxEffect.Material.EMISSIVE,
                    PRESSURE.intensity());
        }
    }

    // ------------------------------------------------------------------------------------------- Impacts.

    /** A hit's local splash, {@code age} seconds after it, {@code size} 1 for a light hit. */
    public static void splash(FxGeometry.Writer writer, double x, double y, double z, double size, double age,
                              ExpansionDetail detail, long seed, float fade) {
        double share = age / SPLASH.seconds();
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(SPLASH.alpha() * fade);
        WaterShapes.crown(writer, x, y, z, 0.42 * size, 0.52 * size, Math.min(0.99, share * 1.2),
                detail.count((int) SPLASH.childRate(), 4), Colors.TURQUOISE, alpha, seed);
        WaterShapes.ripples(writer, x, y + 0.05, z, WaterShapes.Plane.GROUND, 1.4 * size, 1, age,
                SPLASH.seconds(), 0.03, Colors.SKY, alpha, seed + 1);
    }

    /** A heavy blow's impact wave, {@code age} seconds after it: a low wall of water and foam spreading out. */
    public static void impactWave(FxGeometry.Writer writer, double x, double y, double z, double size, double age,
                                  double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / WAVE.seconds();
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f)) {
            return;
        }
        double reach = WAVE.radius() * size * (1.0 - (1.0 - share) * (1.0 - share));
        WaterShapes.wall(writer, x, y, z, Math.max(0.3, reach), 0.58 * size * (1.0 - share),
                detail.count((int) Math.ceil(reach * TAU * WAVE.childRate()), 10), Colors.DEEP,
                detail.alpha(WAVE.alpha() * fade * (float) (1.0 - share * 0.5)), time, seed);
        splash(writer, x, y, z, size * 1.3, age, detail, seed + 1, fade);
    }

    /**
     * A shallow ground surge: broken sheets of water fan out across the surface, curl briefly, then collapse.
     * The low, separated arcs read as a wave scattering material rather than a vertical geyser.
     */
    public static void groundSurge(FxGeometry.Writer writer, double x, double y, double z, double radius,
                                   double age, double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / 1.0;
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f) || !(radius > 0.05)) {
            return;
        }
        double ease = 1.0 - (1.0 - share) * (1.0 - share);
        double reach = radius * (0.28 + 0.82 * ease);
        double lift = Math.min(0.46, Math.max(0.12, radius * 0.22)) * Math.sin(Math.PI * (0.18 + share * 0.62));
        float left = (float) Math.pow(1.0 - share, 1.35) * fade;
        float alpha = detail.alpha(0.62f * left);
        int lobes = detail.count(7, 4);
        for (int lobe = 0; lobe < lobes; lobe++) {
            double noise = UltimateShapes.noise(seed, lobe * 5 + 1);
            double angle = lobe * TAU / lobes + (UltimateShapes.noise(seed, lobe * 5) - 0.5) * 0.34;
            double length = reach * (0.62 + 0.58 * noise);
            double side = (UltimateShapes.noise(seed, lobe * 5 + 2) - 0.5) * radius * 0.22;
            double arcHeight = lift * (0.72 + 0.28 * UltimateShapes.noise(seed, lobe * 5 + 3));
            int lobeIndex = lobe;
            WaterShapes.Path fan = (t, out) -> {
                double arc = Math.sin(Math.PI * t);
                double flutter = Math.sin(t * 5.0 + time * 2.2 + lobeIndex * 0.7) * 0.025 * t;
                out[0] = x + Math.cos(angle) * length * t - Math.sin(angle) * (side * arc + flutter);
                out[1] = y + 0.045 + arcHeight * arc;
                out[2] = z + Math.sin(angle) * length * t + Math.cos(angle) * (side * arc + flutter);
            };
            WaterShapes.band(writer, fan, 7, (float) (0.07 + radius * 0.035), Colors.DEEP, Colors.TURQUOISE,
                    alpha, false, 0.0f);
            WaterShapes.line(writer, fan, 7, 0.025f, Colors.alpha(Colors.PEARL, alpha * 0.8f),
                    Colors.alpha(Colors.SKY, 0.0f), FxEffect.Material.EMISSIVE, WaterShapes.HIGHLIGHT_GLOW);
        }
        WaterShapes.foam(writer, WaterShapes.ring(x, y + 0.055, z, WaterShapes.Plane.GROUND, reach * 0.86,
                        reach * 0.055, 4, time * 1.1, time * 0.2, 1.0), detail.count(8, 4),
                Math.max(0.12, radius * 0.16), Math.max(0.18, radius * 0.22), detail.alpha(0.66f * left),
                time, seed + 7);
        WaterShapes.ripples(writer, x, y + 0.045, z, WaterShapes.Plane.GROUND, Math.max(0.5, reach * 1.55),
                detail.count(2, 1), age, 0.95, 0.025, Colors.SKY, detail.alpha(0.48f * left), seed + 11);
    }

    /**
     * The critical's deep water pulse, {@code age} seconds after it: a dark sphere of water rings swelling from the
     * hit point, a column of water thrown up and a ring over the ground.
     */
    public static void deepPulse(FxGeometry.Writer writer, double x, double y, double z, double age,
                                 ExpansionDetail detail, long seed, float fade) {
        double share = age / PULSE.seconds();
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f)) {
            return;
        }
        float left = (float) (1.0 - share) * fade;
        double reach = PULSE.radius() * Math.sqrt(share);
        for (int ring = 1; ring < 5; ring++) {
            double latitude = Math.PI * (ring / 5.0 - 0.5);
            double across = reach * Math.cos(latitude);
            WaterShapes.band(writer, WaterShapes.ring(x, y + reach * Math.sin(latitude), z, WaterShapes.Plane.GROUND,
                            Math.max(0.05, across), 0.0, 0, 0.0, age * 3.0 + ring, 1.0), WaterShapes.ringSteps(across),
                    (float) Math.max(0.1, reach * 0.12), Colors.ABYSSAL_BLUE, Colors.CYAN,
                    detail.alpha(PULSE.alpha() * left), false, 0.5f);
        }
        if (age < 0.15 && writer.accepts(FxEffect.Material.EMISSIVE)) {
            writer.glow(x, y, z, 1.6f, Colors.alpha(Colors.CYAN, detail.alpha((float) (0.6 * (1.0 - age / 0.15))
                    * fade)), FxEffect.Material.EMISSIVE, PULSE.intensity());
        }
        groundSurge(writer, x, y, z, 0.75, age, age, detail, seed, fade);
    }

    /** The landing wave, {@code age} seconds after a heavy landing: a ring of water and spray round the feet. */
    public static void landing(FxGeometry.Writer writer, double x, double y, double z, double age, double time,
                               ExpansionDetail detail, long seed, float fade) {
        impactWave(writer, x, y, z, 0.8, age, time, detail, seed, fade);
    }

    // --------------------------------------------------------------------------------------- Tidal Impact.

    /**
     * Tidal Impact. While the hammer is raised ({@code raise} 0..1, before the slam) a water circle opens under the
     * player; {@code age} seconds after the slam: the ring wave, cracks of water spreading over the ground to
     * {@code radius} with foam jets at their ends, big bubbles rising and popping, and a soap film fading.
     */
    public static void tidalImpact(FxGeometry.Writer writer, double x, double y, double z, double radius,
                                   double raise, double age, double time, ExpansionDetail detail, long seed,
                                   float fade) {
        if (!(fade > 0.0f) || !(radius > 0.5)) {
            return;
        }
        float alpha = detail.alpha(TIDAL.alpha() * fade);
        double open = age >= 0.0 ? 1.0 : Math.max(0.0, Math.min(1.0, raise));
        float circleLeft = age >= 0.0 ? (float) Math.max(0.0, 1.0 - age / 0.8) : 1.0f;
        if (open > 0.0 && circleLeft > 0.0f) {
            double reach = radius * 0.5 * open;
            WaterShapes.band(writer, WaterShapes.ring(x, y + 0.06, z, WaterShapes.Plane.GROUND, reach, reach * 0.03,
                            6, time * 2.0, time * 0.8, open), WaterShapes.ringSteps(reach), 0.35f, Colors.TURQUOISE,
                    Colors.DEEP, alpha * circleLeft, false, 0.4f);
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                UltimateShapes.glyphs(writer, x, y + 0.07, z, reach * 0.8, 8, -time * 0.6, reach * 0.08,
                        Colors.alpha(Colors.CYAN, alpha * 0.5f * circleLeft));
            }
            WaterShapes.pool(writer, x, y + 0.04, z, reach * 0.9, Colors.TURQUOISE, alpha * 0.4f * circleLeft,
                    detail.count(4, 2));
        }
        if (age < 0.0) {
            return;
        }
        double share = age / TIDAL.seconds();
        if (share >= 1.0) {
            return;
        }
        float left = (float) (1.0 - share);
        // The ring wave.
        double wave = Math.min(1.0, age / 0.7);
        if (wave < 1.0) {
            double reach = radius * (1.0 - (1.0 - wave) * (1.0 - wave));
            WaterShapes.wall(writer, x, y, z, Math.max(0.4, reach), 0.78 * (1.0 - wave),
                    detail.count((int) Math.ceil(reach * 4.0), 12), Colors.DEEP, alpha * (float) (1.0 - wave * 0.5),
                    time, seed);
        }
        // Cracks of water spreading over the ground, foam jets where they end.
        int cracks = detail.count(9, 5);
        double spread = Math.min(1.0, age / 0.45);
        for (int crack = 0; crack < cracks; crack++) {
            double angle = crack * TAU / cracks + (UltimateShapes.noise(seed, crack) - 0.5) * 0.5;
            double length = radius * (0.65 + 0.35 * UltimateShapes.noise(seed, crack + 20)) * spread;
            long crackSeed = seed + crack * 31L;
            WaterShapes.Path path = (t, out) -> {
                double jag = (UltimateShapes.noise(crackSeed, (int) (t * 6.0)) - 0.5) * 0.5 * t;
                out[0] = x + Math.cos(angle + jag) * length * t;
                out[1] = y + 0.05;
                out[2] = z + Math.sin(angle + jag) * length * t;
            };
            WaterShapes.line(writer, path, 8, 0.28f, Colors.alpha(Colors.DEEP, alpha * 0.7f * left),
                    Colors.alpha(Colors.TURQUOISE, alpha * 0.4f * left), FxEffect.Material.TRANSLUCENT, 0.0f);
            WaterShapes.line(writer, path, 8, 0.06f, Colors.alpha(Colors.CYAN, alpha * 0.6f * left),
                    Colors.alpha(Colors.SKY, 0.0f), FxEffect.Material.EMISSIVE, WaterShapes.HIGHLIGHT_GLOW);
            if (spread >= 1.0) {
                double[] end = new double[3];
                path.point(1.0, end);
                groundSurge(writer, end[0], y, end[2], 0.65, age - 0.45, time, detail, crackSeed, fade);
            }
        }
        // Big bubbles rising and popping, a soap film over the ground.
        WaterShapes.burst(writer, x, y + 0.5, z, detail.count((int) TIDAL.childRate(), 4), age, 3.0, 0.9, 1.1,
                TIDAL.seconds(), 0xFFFFFFFF, alpha, seed + 7);
        WaterShapes.membrane(writer, x, y + 0.04, z, WaterShapes.Plane.GROUND, radius * 0.85, time * 0.4,
                alpha * 0.6f * left, detail.count(5, 2), 0, seed + 9);
    }

    // -------------------------------------------------------------------------------------- Ocean Breaker.

    /**
     * Ocean Breaker's wave at {@code frame}'s front, rolling forward; the charge {@code level} (1 to 3) makes it
     * taller and richer (whirls and rainbow foam at 3). {@code travelled} blocks of wake lie behind it.
     */
    public static void breaker(FxGeometry.Writer writer, OceanShapes.WaveFrame frame, int level, double travelled,
                               double time, ExpansionDetail detail, long seed, float fade) {
        OceanShapes.wave(writer, frame, 1.0, 0.6 + 0.15 * level, 0.0, 0.0, time, detail, seed, fade);
        OceanShapes.wake(writer, frame, travelled, time, detail, seed + 1, fade);
        if (level >= 3 && detail.has(FxQuality.MEDIUM)) {
            double[] crest = new double[3];
            frame.place(0.2, 0.0, frame.height(), crest);
            WaterShapes.membrane(writer, crest[0], crest[1] - frame.height() * 0.4, crest[2],
                    WaterShapes.Plane.across(frame.hx(), 0.0, frame.hz()), frame.width() * 0.3, time,
                    detail.alpha(0.45f * fade), 3, 1, seed + 2);
        }
    }

    /** The frame of Ocean Breaker's wave for a charge level, its front at a point, heading (hx, hz). */
    public static OceanShapes.WaveFrame breakerFrame(double x, double y, double z, double hx, double hz, int level) {
        int clamped = Math.max(1, Math.min(3, level));
        return new OceanShapes.WaveFrame(x, y, z, hx, hz, BREAKER.radius() * (0.8 + 0.2 * clamped),
                BREAKER.scale() * (0.8 + 0.2 * clamped));
    }

    /** The bubble blast Ocean Breaker ends in, {@code age} seconds after it. */
    public static void breakerBurst(FxGeometry.Writer writer, double x, double y, double z, int level, double age,
                                    double time, ExpansionDetail detail, long seed, float fade) {
        double size = 1.0 + 0.3 * Math.max(1, Math.min(3, level));
        OceanShapes.crash(writer, x, y, z, 2.5 * size, 2.0 * size, age, time, detail, seed, fade);
    }

    // ---------------------------------------------------------------------------------- World Tidebreaker.

    /**
     * World Tidebreaker gathering, {@code share} 0..1: a ring of sea held high over the arena (centre x, z, the
     * ground at y, {@code radius} across), fed by streams rising from the ground, and huge rings turning round the
     * raised hammer (hx, hy, hz). See-through and high: the arena stays visible under it.
     */
    public static void worldGather(FxGeometry.Writer writer, double x, double y, double z, double radius,
                                   double hx, double hy, double hz, double share, double time,
                                   ExpansionDetail detail, long seed, float fade) {
        double grow = Math.max(0.0, Math.min(1.0, share));
        if (!(grow > 0.0) || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(WORLD.alpha() * fade);
        double height = y + WORLD.scale();
        double reach = radius * (0.4 + 0.6 * grow);
        int layers = detail.count(4, 2);
        for (int layer = 0; layer < layers; layer++) {
            double ring = reach * (0.75 + 0.1 * layer);
            WaterShapes.band(writer, WaterShapes.ring(x, height + layer * 0.8, z, WaterShapes.Plane.GROUND, ring,
                            ring * 0.03, 5, time * 1.2 + layer, time * WORLD.speed() * (layer % 2 == 0 ? 1 : -1),
                            grow), WaterShapes.ringSteps(ring), (float) (1.4 + 0.4 * layer), Colors.TURQUOISE,
                    Colors.DEEP, alpha * (layer == 0 ? 1.0f : 0.6f), false, layer == 0 ? 0.4f : 0.0f);
        }
        WaterShapes.membrane(writer, x, height + 0.4, z, WaterShapes.Plane.GROUND, reach * 0.65, time * 0.3,
                alpha * 0.5f * (float) grow, detail.count(6, 3), detail.has(FxQuality.HIGH) ? 2 : 0, seed);
        // Streams of water rising from the ground into it.
        int streams = detail.count((int) WORLD.childRate(), 4);
        for (int stream = 0; stream < streams; stream++) {
            double angle = stream * TAU / streams + time * 0.2;
            double sx = x + Math.cos(angle) * reach * 0.9;
            double sz = z + Math.sin(angle) * reach * 0.9;
            double top = y + WORLD.scale() * grow;
            double sway = Math.sin(time * 1.5 + stream) * 0.4;
            WaterShapes.band(writer, (t, out) -> {
                out[0] = sx + sway * Math.sin(Math.PI * t);
                out[1] = y + (top - y) * t;
                out[2] = sz;
            }, 10, 0.45f, Colors.DEEP, Colors.TURQUOISE, alpha * 0.7f, true, 0.3f);
        }
        // Huge rings round the hammer.
        for (int ring = 0; ring < detail.count(3, 1); ring++) {
            double size = 1.6 + ring * 0.9;
            WaterShapes.band(writer, WaterShapes.ring(hx, hy, hz, WaterShapes.Plane.across(Math.sin(ring),
                            1.0, Math.cos(ring)), size * grow, size * 0.04, 4, time * 2.0, time * (2.0 - ring * 0.5),
                    0.8), 24, 0.25f, Colors.TURQUOISE, Colors.SKY, alpha, false, 0.5f);
        }
    }

    /**
     * World Tidebreaker's blow, {@code age} seconds after it: the primary blow at the hammer's point (x, y, z), a
     * great ring wave out to {@link #WORLD}'s reach, columns of water round it, big bubbles rising out of the ground,
     * a chain of secondary blasts spiralling out, and a wide soap film fading over {@code linger} seconds.
     */
    public static void worldBlow(FxGeometry.Writer writer, double x, double y, double z, double radius, double age,
                                 double linger, double time, ExpansionDetail detail, long seed, float fade) {
        if (!(age >= 0.0) || !(fade > 0.0f) || !(radius > 1.0)) {
            return;
        }
        float alpha = detail.alpha(WORLD.alpha() * fade);
        OceanShapes.crash(writer, x, y, z, radius * 0.4, 6.0, age, time, detail, seed, fade);
        double share = age / WORLD.seconds();
        if (share < 1.0) {
            double reach = radius * WORLD.radius() * (1.0 - (1.0 - share) * (1.0 - share));
            WaterShapes.wall(writer, x, y, z, Math.max(1.0, reach), 3.0 * (1.0 - share),
                    detail.count((int) Math.ceil(reach * 2.5), 16), Colors.DEEP, alpha * (float) (1.0 - share * 0.4),
                    time, seed + 1);
        }
        int columns = detail.count(8, 4);
        for (int column = 0; column < columns; column++) {
            double angle = column * TAU / columns + 0.3;
            double reach = radius * (0.55 + 0.25 * UltimateShapes.noise(seed, column));
            groundSurge(writer, x + Math.cos(angle) * reach, y, z + Math.sin(angle) * reach, 1.1,
                    age - 0.3 - column * 0.06, time, detail, seed + column * 7L, fade);
        }
        int blasts = detail.count(10, 4);
        for (int blast = 0; blast < blasts; blast++) {
            double angle = blast * 2.4;
            double reach = radius * (0.2 + 0.8 * blast / (double) blasts);
            double since = age - 0.5 - blast * 0.15;
            if (since >= 0.0) {
                OceanShapes.crash(writer, x + Math.cos(angle) * reach, y, z + Math.sin(angle) * reach, 2.0, 1.5,
                        since, time, detail, seed + blast * 13L, fade * 0.8f);
            }
        }
        WaterShapes.rising(writer, x, y, z, radius * 0.8, 6.0, detail.count(16, 5), time, 2.0, 1.0, 0xFFFFFFFF,
                alpha * (float) Math.max(0.0, 1.0 - age / Math.max(1.0, linger)), seed + 3);
        float film = (float) Math.max(0.0, 1.0 - age / Math.max(1.0, linger));
        WaterShapes.membrane(writer, x, y + 0.05, z, WaterShapes.Plane.GROUND, radius, time * 0.3, alpha * 0.6f * film,
                detail.count(7, 3), detail.has(FxQuality.HIGH) ? 2 : 0, seed + 5);
    }
}
