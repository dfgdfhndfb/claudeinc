package com.example.bubblegun.client.tide.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.Colors;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.OceanShapes;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.client.ultimate.logic.WaterShapes;
import com.example.bubblegun.ranger.core.CataclysmRing;

/**
 * OCEANIC CATACLYSM, the full-charge spear's impact, in ten layered steps over time (each a {@link Step} with its
 * window): the water compresses into a shrinking sphere, its shell cracks, water bursts out of it in jets, a huge
 * shock wave of water rolls out, a column of water climbs, big bubbles fly, burst into small ones, small bubbles
 * drift up, the server's three secondary blasts go off on their ring, and foam and liquid are left on the ground.
 * The flash, the sphere of force and the shell fragments are {@code TidebreakerBlast}'s; this is the water.
 *
 * <p>Pure: a function of the impact's radius, the ring's turn, its age, a seed and a time.
 */
public final class CataclysmShapes {

    /** The ten steps, each with its window in seconds after the impact. */
    public enum Step {
        /** The water compresses into a shrinking sphere. */
        COMPRESS(0.0, 0.32),
        /** Its shell cracks. */
        CRACK(0.12, 0.34),
        /** Water bursts out in jets. */
        BURST_OUT(0.3, 1.0),
        /** A huge shock wave of water rolls out. */
        SHOCK_WAVE(0.32, 1.6),
        /** A column of water climbs and falls. */
        COLUMN(0.36, 2.0),
        /** Big bubbles fly out. */
        BIG_BUBBLES(0.4, 3.6),
        /** The big bubbles burst into small ones (the split, seen as pops). */
        SPLIT(1.1, 1.5),
        /** Small bubbles drift up. */
        SMALL_BUBBLES(1.2, 4.5),
        /** Secondary blasts go off on a ring round it, when and where the server's do. */
        SECONDARY(0.35, 2.6),
        /** Foam and liquid are left on the ground. */
        FOAM(0.7, 7.0);

        private final double start;
        private final double end;

        Step(double start, double end) {
            this.start = start;
            this.end = end;
        }

        /** When it starts, seconds after the impact. */
        public double start() {
            return start;
        }

        /** When it is over, seconds after the impact. */
        public double end() {
            return end;
        }

        /** How far through it an age is, 0..1 (below 0 before it, above 1 after it). */
        public double share(double age) {
            return (age - start) / (end - start);
        }

        /** Whether it is showing at an age. */
        public boolean showing(double age) {
            return age >= start && age < end;
        }
    }

    /** How long the whole cataclysm lasts, seconds. */
    public static final double LENGTH = Step.FOAM.end();
    /** Secondary blasts round the impact (the server's three, {@link CataclysmRing}). */
    public static final int SECONDARY_BLASTS = CataclysmRing.BLASTS;
    /** A secondary blast's walls of water reach this far, blocks (the server's blast radius is 2.4). */
    private static final double SECONDARY_RADIUS = 1.6;
    private static final double SECONDARY_HEIGHT = 1.3;
    private static final double SECONDS_PER_TICK = 0.05;
    private static final double TAU = Math.PI * 2.0;

    private CataclysmShapes() {
    }

    /**
     * The cataclysm at a point on the ground, {@code age} seconds after the impact.
     *
     * @param radius the blast's radius, blocks
     * @param turn   the ring of secondary blasts' turn, radians ({@link CataclysmRing#turn} of the impact point)
     */
    public static void draw(FxGeometry.Writer writer, double x, double y, double z, double radius, double turn,
                            double age, double time, ExpansionDetail detail, long seed, float fade) {
        if (!(age >= 0.0) || age >= LENGTH || !(radius > 0.5) || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(0.75f * fade);
        double sphere = radius * 0.45;
        if (Step.COMPRESS.showing(age)) {
            double share = Step.COMPRESS.share(age);
            double size = sphere * (1.0 - 0.45 * share * share);
            if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
                for (int layer = 0; layer < 3; layer++) {
                    writer.glow(x, y + size * 0.6, z, (float) (size * (2.0 + 0.3 * layer)),
                            Colors.alpha(Colors.water(0.25f + 0.2f * layer), alpha * (0.55f - 0.12f * layer)),
                            FxEffect.Material.TRANSLUCENT, 0.0f);
                }
            }
            OceanShapes.inflow(writer, x, y + size * 0.6, z, radius * 1.2, detail.count(16, 6), time, alpha, seed);
        }
        if (Step.CRACK.showing(age)) {
            double share = Step.CRACK.share(age);
            double size = sphere * 0.6;
            UltimateShapes.cracks(writer, x, y + size, z, size, size, time * 0.5, (float) share, Colors.CYAN, seed,
                    alpha);
        }
        if (Step.BURST_OUT.showing(age)) {
            double share = Step.BURST_OUT.share(age);
            int jets = detail.count(12, 6);
            for (int jet = 0; jet < jets; jet++) {
                double angle = jet * TAU / jets + UltimateShapes.noise(seed, jet) * 0.4;
                double rise = 0.25 + 0.6 * UltimateShapes.noise(seed, jet + 20);
                double reach = radius * 0.9 * Math.sqrt(share);
                double ca = Math.cos(angle);
                double sa = Math.sin(angle);
                WaterShapes.band(writer, (t, out) -> {
                    double s = reach * t;
                    out[0] = x + ca * s;
                    out[1] = y + sphere * 0.3 + rise * s - 2.5 * share * t * t;
                    out[2] = z + sa * s;
                }, 8, (float) (0.5 + radius * 0.04), Colors.TURQUOISE, Colors.PEARL,
                        alpha * (float) (1.0 - share), true, 0.4f);
            }
        }
        if (Step.SHOCK_WAVE.showing(age)) {
            double share = Step.SHOCK_WAVE.share(age);
            double reach = radius * 1.6 * (1.0 - (1.0 - share) * (1.0 - share));
            WaterShapes.wall(writer, x, y, z, Math.max(0.5, reach), radius * 0.4 * (1.0 - share),
                    detail.count((int) Math.ceil(reach * 2.5), 16), Colors.DEEP, alpha * (float) (1.0 - share * 0.4),
                    time, seed + 1);
            WaterShapes.ripples(writer, x, y + 0.06, z, WaterShapes.Plane.GROUND, reach * 1.1, 1,
                    Math.min(share, 0.99), 1.0, 0.02, Colors.SKY, alpha * (float) (1.0 - share), seed + 2);
        }
        if (Step.COLUMN.showing(age)) {
            OceanShapes.jet(writer, x, y, z, radius * 0.3, (age - Step.COLUMN.start()) * 0.85, time, detail,
                    seed + 3, fade);
        }
        if (Step.BIG_BUBBLES.showing(age)) {
            WaterShapes.burst(writer, x, y + sphere * 0.5, z, detail.count(12, 5), age - Step.BIG_BUBBLES.start(),
                    radius * 0.6, radius * 0.12, Step.SPLIT.start() - Step.BIG_BUBBLES.start(),
                    Step.BIG_BUBBLES.end() - Step.BIG_BUBBLES.start(), 0xFFFFFFFF, alpha, seed + 4);
        }
        if (Step.SPLIT.showing(age) && writer.accepts(FxEffect.Material.ADDITIVE)) {
            float flare = (float) (1.0 - Step.SPLIT.share(age));
            writer.glow(x, y + radius * 0.5, z, (float) (radius * 1.2), Colors.alpha(Colors.soap(time * 0.2),
                    detail.alpha(0.25f * flare * fade)), FxEffect.Material.ADDITIVE, 1.0f);
        }
        if (Step.SMALL_BUBBLES.showing(age)) {
            float left = (float) Math.min(1.0, (1.0 - Step.SMALL_BUBBLES.share(age)) * 3.0);
            WaterShapes.rising(writer, x, y + 0.2, z, radius * 0.9, radius * 0.6, detail.count(24, 6), time, 1.2,
                    0.35, 0xFFFFFFFF, alpha * left, seed + 5);
        }
        if (Step.SECONDARY.showing(age)) {
            // Every blast is drawn whatever the detail: each one strikes, so each one must be seen.
            for (int blast = 0; blast < SECONDARY_BLASTS; blast++) {
                double since = age - secondaryTime(blast);
                if (since < 0.0) {
                    continue;
                }
                double angle = CataclysmRing.angle(turn, blast);
                OceanShapes.crash(writer, x + Math.cos(angle) * CataclysmRing.RADIUS, y,
                        z + Math.sin(angle) * CataclysmRing.RADIUS, SECONDARY_RADIUS, SECONDARY_HEIGHT, since, time,
                        detail, seed + blast * 17L, fade * 0.8f);
            }
        }
        if (Step.FOAM.showing(age)) {
            double share = Step.FOAM.share(age);
            float left = (float) (1.0 - share);
            double reach = radius * Math.min(1.0, 0.3 + share * 3.0);
            WaterShapes.pool(writer, x, y + 0.04, z, reach, Colors.TURQUOISE, alpha * 0.45f * left,
                    detail.count(6, 2));
            WaterShapes.foam(writer, WaterShapes.ring(x, y + 0.1, z, WaterShapes.Plane.GROUND, reach * 0.95,
                            reach * 0.05, 6, time * 0.4, 0.0, 1.0), detail.count((int) Math.ceil(reach * 2.0), 8),
                    1.2, 0.9, alpha * left, time, seed + 6);
            if (detail.has(FxQuality.MEDIUM)) {
                WaterShapes.membrane(writer, x, y + 0.06, z, WaterShapes.Plane.GROUND, reach * 0.7, time * 0.3,
                        alpha * 0.5f * left, 4, 0, seed + 7);
            }
        }
    }

    /** When secondary blast {@code index} goes off, seconds after the impact (as the server sets them off). */
    public static double secondaryTime(int index) {
        return CataclysmRing.blastDelayTicks(index) * SECONDS_PER_TICK;
    }
}
