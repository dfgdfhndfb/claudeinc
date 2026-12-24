package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.vfx.SpecialShapes;

/**
 * The drawn-in-code parts of the ultimates' looks, built from the effects engine's pieces (ribbons, glows and soap
 * film balls): the meteor's layered shell, cracks and light bands, the singularity's dark heart and accretion
 * rings, shock rings, spherical waves, flying shell fragments, ground marks with soap glyphs, and spiralling
 * bubble streams. Pure: every shape is a function of its numbers, a seed and a time, so it is the same on every
 * client and can be tested without the game.
 */
public final class UltimateShapes {

    /** Glow strength of the shapes' glowing parts (bloom). */
    public static final float GLOW = 1.8f;
    /** How many cracks a shell has at most. */
    public static final int MAX_CRACKS = 14;
    /** Points in one crack. */
    public static final int CRACK_POINTS = 7;

    private UltimateShapes() {
    }

    /**
     * The giant bubble's shell: a soap film ball, a faint rim halo, meridian and latitude rings turning with it,
     * light bands sweeping over it and cracks that glow as it grows unstable.
     *
     * @param radius      its radius, blocks
     * @param spin        how far it has turned, radians
     * @param time        seconds, for the shimmer and the sweeping bands
     * @param instability 0 (calm) to 1 (about to burst): how much the cracks show
     * @param squash      1 for round; less flattens it (it lands and deforms), more stretches it
     * @param palette     shell, rim, glow and accent colours (ARGB)
     */
    public static void shell(FxGeometry.Writer writer, double cx, double cy, double cz, double radius, double spin,
                             double time, float instability, float squash, int[] palette, long seed, float fade) {
        if (!(radius > 0.05) || !(fade > 0.0f)) {
            return;
        }
        int shell = palette[0];
        int rim = palette[1];
        int glow = palette[2];
        int accent = palette[3];
        float size = (float) (radius * 2.0);
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            writer.bubble(cx, cy, cz, size, SpecialShapes.fade(shell, 0.9f * fade), (float) (seed % 997));
        }
        if (writer.accepts(FxEffect.Material.ADDITIVE)) {
            writer.glow(cx, cy, cz, size * 1.18f, SpecialShapes.fade(rim, 0.22f * fade), FxEffect.Material.ADDITIVE,
                    1.0f);
        }
        if (!writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        double vertical = radius * squash;
        // Meridians: rings through the poles, turning with the bubble.
        for (int index = 0; index < 3; index++) {
            double angle = spin + index * Math.PI / 3.0;
            int color = SpecialShapes.fade(index == 0 ? accent : rim, 0.35f * fade);
            ellipse(writer, cx, cy, cz, Math.cos(angle), 0.0, Math.sin(angle), radius, vertical, 0.08f * (float) radius
                    / 8.0f + 0.03f, color, spin * 0.5);
        }
        // Light bands: latitude rings sweeping from pole to pole.
        for (int band = 0; band < 3; band++) {
            double phase = (time * 0.35 + band / 3.0) % 1.0;
            double latitude = Math.PI * (phase - 0.5);
            double ringRadius = radius * Math.cos(latitude);
            double height = vertical * Math.sin(latitude);
            float brightness = (float) Math.sin(phase * Math.PI);
            SpecialShapes.ring(writer, cx, cy + height, cz, 0.0, 1.0, 0.0, ringRadius, 0.12f + 0.08f * band,
                    SpecialShapes.fade(SpecialShapes.rainbow(time * 0.2 + band * 0.33), 0.45f * brightness * fade),
                    spin, 1.0);
        }
        cracks(writer, cx, cy, cz, radius, vertical, spin, instability, glow, seed, fade);
    }

    /**
     * Glowing cracks over a sphere: jagged lines from random points, more and brighter as {@code instability}
     * grows. They turn with the sphere.
     */
    public static void cracks(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                              double vertical, double spin, float instability, int color, long seed, float fade) {
        int count = Math.round(MAX_CRACKS * Math.max(0.0f, Math.min(1.0f, instability)));
        if (count <= 0) {
            return;
        }
        float width = (float) Math.max(0.05, radius * 0.018);
        for (int crack = 0; crack < count; crack++) {
            double theta = noise(seed, crack * 5) * Math.PI * 2.0 + spin;
            double phi = Math.acos(noise(seed, crack * 5 + 1) * 2.0 - 1.0);
            double dTheta = (noise(seed, crack * 5 + 2) - 0.5) * 0.5;
            double dPhi = (noise(seed, crack * 5 + 3) - 0.5) * 0.5;
            double previousX = 0.0;
            double previousY = 0.0;
            double previousZ = 0.0;
            float flicker = 0.6f + 0.4f * (float) noise(seed, crack * 5 + 4);
            int lit = SpecialShapes.fade(color, Math.min(1.0f, instability * 1.4f) * flicker * fade);
            for (int point = 0; point < CRACK_POINTS; point++) {
                double jag = (noise(seed, crack * 97 + point) - 0.5) * 0.18;
                double t = theta + dTheta * point + jag;
                double p = Math.max(0.05, Math.min(Math.PI - 0.05, phi + dPhi * point - jag));
                double x = cx + Math.sin(p) * Math.cos(t) * radius * 1.005;
                double y = cy + Math.cos(p) * vertical * 1.005;
                double z = cz + Math.sin(p) * Math.sin(t) * radius * 1.005;
                if (point > 0) {
                    float taper = 1.0f - point / (float) CRACK_POINTS;
                    writer.segment(previousX, previousY, previousZ, width * (taper + 0.15f), lit, x, y, z,
                            width * taper, lit, FxEffect.Material.EMISSIVE, GLOW);
                }
                previousX = x;
                previousY = y;
                previousZ = z;
            }
        }
    }

    /**
     * A glowing core with bubbles of different sizes circling inside it and rings turning round it.
     *
     * @param radius the core's radius, blocks
     * @param time   seconds
     */
    public static void core(FxGeometry.Writer writer, double cx, double cy, double cz, double radius, double time,
                            int coreColor, int ringColor, long seed, float fade) {
        if (!(radius > 0.02) || !(fade > 0.0f)) {
            return;
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            float pulse = 1.0f + 0.12f * (float) Math.sin(time * 9.0);
            SpecialShapes.orb(writer, cx, cy, cz, (float) radius * pulse, SpecialShapes.fade(coreColor, fade));
            for (int ring = 0; ring < 3; ring++) {
                double tilt = noise(seed, 40 + ring) * Math.PI;
                double ax = Math.sin(tilt) * Math.cos(ring * 2.1);
                double az = Math.sin(tilt) * Math.sin(ring * 2.1);
                SpecialShapes.ring(writer, cx, cy, cz, ax, Math.cos(tilt), az, radius * (1.3 + ring * 0.35),
                        (float) (radius * 0.05 + 0.02), SpecialShapes.fade(ringColor, 0.8f * fade),
                        time * (1.6 + ring) * (ring % 2 == 0 ? 1 : -1), 1.0);
            }
        }
        orbiters(writer, cx, cy, cz, radius * 0.9, 7, time * 1.7, radius * 0.18, seed + 11, fade);
    }

    /**
     * Bubbles of different sizes circling a point on tilted orbits.
     *
     * @param distance how far out they circle, blocks
     * @param count    how many
     * @param turn     how far round they have gone, radians
     * @param size     the largest one's size, blocks
     */
    public static void orbiters(FxGeometry.Writer writer, double cx, double cy, double cz, double distance,
                                int count, double turn, double size, long seed, float fade) {
        if (!writer.accepts(FxEffect.Material.IRIDESCENT) || !(fade > 0.0f)) {
            return;
        }
        for (int index = 0; index < count; index++) {
            double tilt = (noise(seed, index * 3) - 0.5) * 1.6;
            double speed = 0.6 + noise(seed, index * 3 + 1) * 0.8;
            double angle = turn * speed + index * Math.PI * 2.0 / count;
            double reach = distance * (0.75 + 0.5 * noise(seed, index * 3 + 2));
            double x = cx + Math.cos(angle) * reach;
            double y = cy + Math.sin(angle) * Math.sin(tilt) * reach;
            double z = cz + Math.sin(angle) * Math.cos(tilt) * reach;
            float bubble = (float) (size * (0.35 + 0.65 * noise(seed, index * 3 + 7)));
            writer.bubble(x, y, z, bubble, SpecialShapes.fade(0xFFFFFFFF, 0.85f * fade), index);
        }
    }

    /**
     * A shock ring spreading over the ground: a bright crest, a softer wide band behind it, fading as it goes.
     *
     * @param radius how far it has spread, blocks
     * @param share  how far through its life it is, 0..1
     * @param width  its crest's width, blocks
     */
    public static void shockRing(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                                 float share, float width, int color, double turn) {
        if (!(radius > 0.05) || !(share < 1.0f)) {
            return;
        }
        float life = 1.0f - Math.max(0.0f, share);
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            SpecialShapes.ring(writer, cx, cy, cz, 0.0, 1.0, 0.0, radius, width * life,
                    SpecialShapes.fade(color, life), turn, 1.0);
        }
        if (writer.accepts(FxEffect.Material.ADDITIVE)) {
            softRing(writer, cx, cy, cz, radius * 0.93, width * 3.0f * life, SpecialShapes.fade(color, 0.35f * life));
        }
    }

    /**
     * A sphere of force: rings of latitude round a centre, {@code radius} out, as a hollow ball of light.
     *
     * @param share how far through its life it is, 0..1 (it thins and fades)
     */
    public static void sphereWave(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                                  float share, int color, double turn) {
        if (!(radius > 0.05) || !(share < 1.0f) || !writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        float life = 1.0f - Math.max(0.0f, share);
        int rings = 7;
        for (int ring = 1; ring < rings; ring++) {
            double latitude = Math.PI * (ring / (double) rings - 0.5);
            double ringRadius = radius * Math.cos(latitude);
            float width = (float) Math.max(0.06, radius * 0.025) * life;
            SpecialShapes.ring(writer, cx, cy + radius * Math.sin(latitude), cz, 0.0, 1.0, 0.0, ringRadius, width,
                    SpecialShapes.fade(SpecialShapes.mix(color, SpecialShapes.rainbow(turn * 0.1 + ring / 7.0),
                            0.35f), life * 0.8f), turn + ring, 1.0);
        }
        for (int meridian = 0; meridian < 4; meridian++) {
            double angle = turn * 0.3 + meridian * Math.PI / 4.0;
            ellipse(writer, cx, cy, cz, Math.cos(angle), 0.0, Math.sin(angle), radius, radius,
                    (float) Math.max(0.05, radius * 0.018) * life, SpecialShapes.fade(color, 0.6f * life), 0.0);
        }
    }

    /**
     * Fragments of a burst shell flying out from a centre on falling arcs, each a wide sliver turning as it goes.
     *
     * @param count how many
     * @param age   seconds since the burst
     * @param speed how fast they set off, blocks per second
     * @param size  how big the biggest is, blocks
     */
    public static void fragments(FxGeometry.Writer writer, double cx, double cy, double cz, int count, double age,
                                 double speed, double size, long seed, float fade) {
        if (!(age >= 0.0) || !(fade > 0.0f) || !writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        double gravity = 9.0;
        for (int index = 0; index < count; index++) {
            double theta = noise(seed, index * 4) * Math.PI * 2.0;
            double up = 0.25 + noise(seed, index * 4 + 1) * 0.75;
            double out = Math.sqrt(Math.max(0.0, 1.0 - up * up));
            double v = speed * (0.55 + 0.45 * noise(seed, index * 4 + 2));
            double x = cx + Math.cos(theta) * out * v * age;
            double z = cz + Math.sin(theta) * out * v * age;
            double y = cy + up * v * age - 0.5 * gravity * age * age;
            double turn = age * (4.0 + 6.0 * noise(seed, index * 4 + 3)) + index;
            double length = size * (0.4 + 0.6 * noise(seed, index * 4 + 5));
            double hx = Math.cos(turn) * length * 0.5;
            double hy = Math.sin(turn) * length * 0.5;
            int color = SpecialShapes.fade(SpecialShapes.rainbow(noise(seed, index * 4 + 6)), 0.85f * fade);
            writer.segment(x - hx, y - hy, z, (float) (length * 0.5), color, x + hx, y + hy, z,
                    (float) (length * 0.15), SpecialShapes.fade(color, 0.6f), FxEffect.Material.EMISSIVE, 1.2f);
        }
    }

    /**
     * A mark on the ground: concentric rings, spokes and a turning circle of soap glyphs.
     *
     * @param radius the mark's outer radius, blocks
     * @param grow   how far it has opened, 0..1
     * @param turn   radians
     */
    public static void groundMark(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                                  float grow, double turn, int color, int accent, float fade) {
        if (!(radius > 0.05) || !(grow > 0.0f) || !(fade > 0.0f) || !writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        double y = cy + 0.06;
        float width = (float) Math.max(0.06, radius * 0.012);
        SpecialShapes.ring(writer, cx, y, cz, 0.0, 1.0, 0.0, radius * grow, width * 1.6f,
                SpecialShapes.fade(color, fade), turn, grow);
        SpecialShapes.ring(writer, cx, y, cz, 0.0, 1.0, 0.0, radius * 0.72 * grow, width,
                SpecialShapes.fade(accent, 0.8f * fade), -turn * 1.5, grow);
        SpecialShapes.ring(writer, cx, y, cz, 0.0, 1.0, 0.0, radius * 0.3 * grow, width,
                SpecialShapes.fade(color, 0.9f * fade), turn * 2.0, 1.0);
        int spokes = 8;
        for (int spoke = 0; spoke < spokes; spoke++) {
            double angle = turn * 0.5 + spoke * Math.PI * 2.0 / spokes;
            double inner = radius * 0.32 * grow;
            double outer = radius * 0.7 * grow;
            writer.segment(cx + Math.cos(angle) * inner, y, cz + Math.sin(angle) * inner, width,
                    SpecialShapes.fade(accent, 0.7f * fade), cx + Math.cos(angle) * outer, y,
                    cz + Math.sin(angle) * outer, width * 0.3f, SpecialShapes.fade(accent, 0.1f * fade),
                    FxEffect.Material.EMISSIVE, GLOW);
        }
        glyphs(writer, cx, y, cz, radius * 0.86 * grow, 12, turn * -0.8, radius * 0.06,
                SpecialShapes.fade(color, fade));
    }

    /**
     * A circle of soap glyphs (small triangles, diamonds and rings in turn) round a point on the ground.
     *
     * @param distance how far out the glyphs sit, blocks
     * @param size     each glyph's size, blocks
     */
    public static void glyphs(FxGeometry.Writer writer, double cx, double cy, double cz, double distance, int count,
                              double turn, double size, int color) {
        float width = (float) Math.max(0.03, size * 0.12);
        for (int index = 0; index < count; index++) {
            double angle = turn + index * Math.PI * 2.0 / count;
            double gx = cx + Math.cos(angle) * distance;
            double gz = cz + Math.sin(angle) * distance;
            int sides = index % 3 == 0 ? 3 : index % 3 == 1 ? 4 : 0;
            if (sides == 0) {
                SpecialShapes.ring(writer, gx, cy, gz, 0.0, 1.0, 0.0, size * 0.5, width, color, angle, 1.0);
                continue;
            }
            for (int side = 0; side < sides; side++) {
                double a = angle + side * Math.PI * 2.0 / sides;
                double b = angle + (side + 1) * Math.PI * 2.0 / sides;
                writer.segment(gx + Math.cos(a) * size * 0.6, cy, gz + Math.sin(a) * size * 0.6, width, color,
                        gx + Math.cos(b) * size * 0.6, cy, gz + Math.sin(b) * size * 0.6, width, color,
                        FxEffect.Material.EMISSIVE, GLOW);
            }
        }
    }

    /**
     * Bubbles spiralling in towards a point (or out, with a negative {@code inward}): {@code arms} streams of
     * {@code perArm} bubbles each, coiling round the vertical axis.
     *
     * @param radius how far out the spiral starts, blocks
     * @param inward how far the bubbles have travelled along their arms, in turns of the spiral (they wrap)
     */
    public static void spiral(FxGeometry.Writer writer, double cx, double cy, double cz, double radius, int arms,
                              int perArm, double inward, double size, long seed, float fade) {
        if (!(radius > 0.05) || !(fade > 0.0f) || !writer.accepts(FxEffect.Material.IRIDESCENT)) {
            return;
        }
        for (int arm = 0; arm < arms; arm++) {
            for (int index = 0; index < perArm; index++) {
                double along = ((index / (double) perArm) + inward) % 1.0;
                if (along < 0.0) {
                    along += 1.0;
                }
                double reach = radius * (1.0 - along);
                double angle = arm * Math.PI * 2.0 / arms + along * Math.PI * 3.0;
                double lift = (noise(seed, arm * 31 + index) - 0.5) * radius * 0.25 * (1.0 - along);
                float bubble = (float) (size * (0.4 + 0.6 * (1.0 - along)));
                writer.bubble(cx + Math.cos(angle) * reach, cy + lift, cz + Math.sin(angle) * reach, bubble,
                        SpecialShapes.fade(0xFFFFFFFF, fade * (float) Math.min(1.0, along * 4.0)), arm * 7 + index);
            }
        }
    }

    /**
     * A dark, unstable heart: a black core inside a halo of its colour, with an event-horizon ring and a tilted
     * accretion disc of rings turning round it.
     *
     * @param radius the singularity's radius, blocks
     */
    public static void abyss(FxGeometry.Writer writer, double cx, double cy, double cz, double radius, double time,
                             int dark, int rim, int accent, long seed, float fade) {
        if (!(radius > 0.02) || !(fade > 0.0f)) {
            return;
        }
        float size = (float) (radius * 2.0);
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            writer.glow(cx, cy, cz, size * 1.05f, SpecialShapes.fade(dark, 0.95f * fade), FxEffect.Material.TRANSLUCENT,
                    0.0f);
            writer.glow(cx, cy, cz, size * 0.8f, SpecialShapes.fade(0xFF000000, fade), FxEffect.Material.TRANSLUCENT,
                    0.0f);
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            float flicker = 0.8f + 0.2f * (float) Math.sin(time * 23.0 + seed);
            SpecialShapes.ring(writer, cx, cy, cz, 0.0, 1.0, 0.0, radius * 1.02, (float) (radius * 0.05 + 0.04),
                    SpecialShapes.fade(rim, flicker * fade), time * 2.0, 1.0);
            double tilt = 0.45;
            for (int disc = 0; disc < 4; disc++) {
                double reach = radius * (1.35 + disc * 0.28);
                int color = disc % 2 == 0 ? rim : accent;
                SpecialShapes.ring(writer, cx, cy, cz, Math.sin(tilt), Math.cos(tilt), 0.0, reach,
                        (float) (radius * 0.04 + 0.03), SpecialShapes.fade(color, (0.75f - disc * 0.12f) * fade),
                        time * (3.0 - disc * 0.5), 0.8);
            }
        }
        if (writer.accepts(FxEffect.Material.ADDITIVE)) {
            writer.glow(cx, cy, cz, size * 1.6f, SpecialShapes.fade(rim, 0.25f * fade), FxEffect.Material.ADDITIVE,
                    1.0f);
        }
    }

    /**
     * A discharge: a jagged bolt of light between two points, re-drawn {@code flash} times a second.
     */
    public static void discharge(FxGeometry.Writer writer, double ax, double ay, double az, double bx, double by,
                                 double bz, double time, double flash, float width, int color, long seed) {
        if (!writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        long frame = (long) Math.floor(time * flash);
        int points = 6;
        double previousX = ax;
        double previousY = ay;
        double previousZ = az;
        double length = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        for (int point = 1; point <= points; point++) {
            double t = point / (double) points;
            double jag = point == points ? 0.0 : length * 0.12;
            double x = ax + (bx - ax) * t + (noise(seed + frame, point * 3) - 0.5) * jag;
            double y = ay + (by - ay) * t + (noise(seed + frame, point * 3 + 1) - 0.5) * jag;
            double z = az + (bz - az) * t + (noise(seed + frame, point * 3 + 2) - 0.5) * jag;
            writer.segment(previousX, previousY, previousZ, width, color, x, y, z, width, color,
                    FxEffect.Material.EMISSIVE, GLOW);
            previousX = x;
            previousY = y;
            previousZ = z;
        }
    }

    /** A soft band: a ring of overlapping glows (for the wide part of a shock ring). */
    public static void softRing(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                                float width, int color) {
        if (!(radius > 0.05) || !(width > 0.0f)) {
            return;
        }
        int count = Math.max(8, Math.min(48, (int) Math.ceil(radius * Math.PI * 2.0 / Math.max(0.3, width * 0.7))));
        for (int index = 0; index < count; index++) {
            double angle = index * Math.PI * 2.0 / count;
            writer.glow(cx + Math.cos(angle) * radius, cy, cz + Math.sin(angle) * radius, width, color,
                    FxEffect.Material.ADDITIVE, 1.0f);
        }
    }

    /**
     * An ellipse round a centre: {@code horizontal} out along the horizontal direction (dx, 0, dz) and
     * {@code vertical} up, as a ring of ribbons.
     */
    public static void ellipse(FxGeometry.Writer writer, double cx, double cy, double cz, double dx, double dy,
                               double dz, double horizontal, double vertical, float width, int color, double turn) {
        if ((color >>> 24) == 0 || !(horizontal > 0.0)) {
            return;
        }
        int segments = 32;
        double previousX = 0.0;
        double previousY = 0.0;
        double previousZ = 0.0;
        for (int index = 0; index <= segments; index++) {
            double angle = turn + index * Math.PI * 2.0 / segments;
            double across = Math.cos(angle) * horizontal;
            double x = cx + dx * across;
            double y = cy + dy * across + Math.sin(angle) * vertical;
            double z = cz + dz * across;
            if (index > 0) {
                writer.segment(previousX, previousY, previousZ, width, color, x, y, z, width, color,
                        FxEffect.Material.EMISSIVE, GLOW);
            }
            previousX = x;
            previousY = y;
            previousZ = z;
        }
    }

    /** A number from 0 to 1 for a seed and index, the same every time. */
    public static double noise(long seed, int index) {
        long mixed = seed * 0x9E3779B97F4A7C15L + index * 0xC2B2AE3D27D4EB4FL;
        mixed ^= mixed >>> 33;
        mixed *= 0xFF51AFD7ED558CCDL;
        mixed ^= mixed >>> 33;
        return (mixed >>> 11) * 0x1.0p-53;
    }
}
