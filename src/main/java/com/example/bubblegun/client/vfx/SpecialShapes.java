package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.render.FxGeometry;

/**
 * The shapes special attacks are built of, drawn into the effects engine's geometry ({@link FxGeometry.Writer}):
 * rings in any plane, glowing cores, beams, lines converging on a point. Points are world space; directions need not
 * be unit length. Everything glows (emissive) unless a material is given.
 */
public final class SpecialShapes {

    /** Segments in a full ring (fewer for small ones). */
    public static final int RING_SEGMENTS = 48;
    /** The fewest segments a ring has: fewer and portals read as octagons. */
    public static final int RING_MIN_SEGMENTS = 20;
    /** Segments per block of radius, so a ring's edges stay about 0.25 blocks long. */
    private static final double SEGMENTS_PER_BLOCK = 24.0;
    private static final float GLOW = 1.6f;

    private SpecialShapes() {
    }

    /**
     * A ring round {@code centre} square to {@code axis}, {@code radius} wide, turned by {@code turn} radians.
     *
     * @param width its thickness, blocks
     * @param arc   how much of it is drawn, 0..1 (a ring opening or closing)
     */
    public static void ring(FxGeometry.Writer writer, double cx, double cy, double cz, double ax, double ay,
                            double az, double radius, float width, int color, double turn, double arc) {
        if (!(radius > 1.0e-4) || !(arc > 0.0) || (color >>> 24) == 0) {
            return;
        }
        double[] u = new double[3];
        double[] v = new double[3];
        if (!basis(ax, ay, az, u, v)) {
            return;
        }
        int wanted = (int) Math.ceil(radius * SEGMENTS_PER_BLOCK);
        int segments = Math.max(RING_MIN_SEGMENTS, Math.min(RING_SEGMENTS, wanted));
        int drawn = Math.max(1, (int) Math.ceil(segments * Math.min(1.0, arc)));
        double step = Math.PI * 2.0 / segments;
        double previousX = 0.0;
        double previousY = 0.0;
        double previousZ = 0.0;
        for (int index = 0; index <= drawn; index++) {
            double angle = turn + step * Math.min(index, segments * Math.min(1.0, arc));
            double cos = Math.cos(angle) * radius;
            double sin = Math.sin(angle) * radius;
            double x = cx + u[0] * cos + v[0] * sin;
            double y = cy + u[1] * cos + v[1] * sin;
            double z = cz + u[2] * cos + v[2] * sin;
            if (index > 0) {
                writer.segment(previousX, previousY, previousZ, width, color, x, y, z, width, color,
                        FxEffect.Material.EMISSIVE, GLOW);
            }
            previousX = x;
            previousY = y;
            previousZ = z;
        }
    }

    /** A glowing core: a bright white heart inside a halo of its colour. */
    public static void orb(FxGeometry.Writer writer, double x, double y, double z, float size, int color) {
        if (!(size > 0.0f)) {
            return;
        }
        writer.glow(x, y, z, size * 2.2f, fade(color, 0.45f), FxEffect.Material.EMISSIVE, GLOW);
        writer.glow(x, y, z, size, color, FxEffect.Material.EMISSIVE, GLOW);
        writer.glow(x, y, z, size * 0.45f, fade(0xFFFFFFFF, (color >>> 24) / 255.0f), FxEffect.Material.EMISSIVE,
                GLOW);
    }

    /** A beam from one point to another, {@code width} thick, with a brighter, thinner heart. */
    public static void beam(FxGeometry.Writer writer, double ax, double ay, double az, double bx, double by,
                            double bz, float width, int color) {
        if (!(width > 0.0f)) {
            return;
        }
        writer.segment(ax, ay, az, width, fade(color, 0.6f), bx, by, bz, width, fade(color, 0.6f),
                FxEffect.Material.EMISSIVE, GLOW);
        writer.segment(ax, ay, az, width * 0.35f, color, bx, by, bz, width * 0.35f, color,
                FxEffect.Material.EMISSIVE, GLOW);
    }

    /**
     * Lines converging on a point from a sphere of {@code radius}: {@code count} of them, steady for the seed,
     * drawn from {@code inner} (share of the radius) out, fading outwards.
     */
    public static void converging(FxGeometry.Writer writer, double cx, double cy, double cz, double radius,
                                  double inner, int count, long seed, float width, int color) {
        for (int index = 0; index < count; index++) {
            double theta = noise(seed, index * 2) * Math.PI * 2.0;
            double cosPhi = noise(seed, index * 2 + 1) * 2.0 - 1.0;
            double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
            double dx = Math.cos(theta) * sinPhi;
            double dy = cosPhi;
            double dz = Math.sin(theta) * sinPhi;
            double near = radius * Math.max(0.0, Math.min(1.0, inner));
            writer.segment(cx + dx * near, cy + dy * near, cz + dz * near, width, color, cx + dx * radius,
                    cy + dy * radius, cz + dz * radius, width * 0.3f, fade(color, 0.0f), FxEffect.Material.EMISSIVE,
                    GLOW);
        }
    }

    /** A colour with its alpha times {@code share}. */
    public static int fade(int argb, float share) {
        return TrailGeometry.fadeColor(argb, share);
    }

    /** A colour between two, {@code share} of the way (0..1). */
    public static int mix(int from, int to, float share) {
        float t = Float.isFinite(share) ? Math.max(0.0f, Math.min(1.0f, share)) : 0.0f;
        int a = Math.round(((from >>> 24) & 0xFF) * (1 - t) + ((to >>> 24) & 0xFF) * t);
        int r = Math.round(((from >>> 16) & 0xFF) * (1 - t) + ((to >>> 16) & 0xFF) * t);
        int g = Math.round(((from >>> 8) & 0xFF) * (1 - t) + ((to >>> 8) & 0xFF) * t);
        int b = Math.round((from & 0xFF) * (1 - t) + (to & 0xFF) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** A rainbow colour, {@code hue} turns round (0..1 repeating), fully opaque. */
    public static int rainbow(double hue) {
        double h = (hue % 1.0 + 1.0) % 1.0 * 6.0;
        int sector = (int) Math.floor(h);
        double f = h - sector;
        int up = (int) Math.round(255 * f);
        int down = 255 - up;
        return switch (sector) {
            case 0 -> 0xFF000000 | (255 << 16) | (up << 8);
            case 1 -> 0xFF000000 | (down << 16) | (255 << 8);
            case 2 -> 0xFF000000 | (255 << 8) | up;
            case 3 -> 0xFF000000 | (down << 8) | 255;
            case 4 -> 0xFF000000 | (up << 16) | 255;
            default -> 0xFF000000 | (255 << 16) | down;
        };
    }

    /** Two unit vectors square to an axis and to each other; false if the axis has no length. */
    static boolean basis(double ax, double ay, double az, double[] u, double[] v) {
        double length = Math.sqrt(ax * ax + ay * ay + az * az);
        if (!(length > 1.0e-9)) {
            return false;
        }
        double nx = ax / length;
        double ny = ay / length;
        double nz = az / length;
        double hx = Math.abs(ny) < 0.9 ? 0.0 : 1.0;
        double hy = Math.abs(ny) < 0.9 ? 1.0 : 0.0;
        u[0] = hy * nz;
        u[1] = -hx * nz;
        u[2] = hx * ny - hy * nx;
        double ul = Math.sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2]);
        u[0] /= ul;
        u[1] /= ul;
        u[2] /= ul;
        v[0] = ny * u[2] - nz * u[1];
        v[1] = nz * u[0] - nx * u[2];
        v[2] = nx * u[1] - ny * u[0];
        return true;
    }

    private static double noise(long seed, int index) {
        long mixed = seed * 0x9E3779B97F4A7C15L + index * 0xC2B2AE3D27D4EB4FL;
        mixed ^= mixed >>> 33;
        mixed *= 0xFF51AFD7ED558CCDL;
        mixed ^= mixed >>> 33;
        return (mixed >>> 11) * 0x1.0p-53;
    }
}
