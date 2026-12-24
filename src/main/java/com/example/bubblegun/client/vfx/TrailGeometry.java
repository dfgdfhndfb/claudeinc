package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;

/**
 * Turns a projectile's path and its profile's trail into what is drawn: for each layer, segments and glows whose
 * width and opacity follow how long ago the projectile passed each point against that layer's fade. A core reaches
 * back a short way and stays bright, a sheath lingers softer, bands twist round the path where it actually went,
 * afterimages stay where the projectile was at fixed moments. Geometry only: drawing is the {@link Writer}'s.
 */
public final class TrailGeometry {

    /** How strongly emissive layers glow. */
    public static final float GLOW = 1.4f;
    private static final double TAU = Math.PI * 2.0;
    private static final float DEGREES = (float) (Math.PI / 180.0);

    /** Receives the trail's pieces, in world space. */
    public interface Writer {
        /**
         * A ribbon segment from a to b, facing the camera, {@code width} wide at each end.
         *
         * @param material how it is drawn
         * @param glow     how strongly it glows (emissive)
         */
        void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by, double bz,
                     float widthB, int colorB, FxEffect.Material material, float glow);

        /** A soft round glow {@code size} across, facing the camera. */
        void glow(double x, double y, double z, float size, int color, FxEffect.Material material, float glow);
    }

    /**
     * How a trail is drawn this frame.
     *
     * @param now         the time on the path's clock
     * @param headX       where the projectile is drawn now (its live head), or NaN when it is gone
     * @param scale       the projectile's size (sizes every layer)
     * @param detail      how much detail its distance allows
     * @param quality     the quality setting (layers above it are left out)
     * @param afterimages whether the budget allows afterimages at all
     */
    public record Frame(float now, double headX, double headY, double headZ, float scale,
                        PerformanceManager.Detail detail, FxQuality quality, boolean afterimages) {

        /** Whether the projectile is still flying (its live head is drawn). */
        public boolean alive() {
            return Double.isFinite(headX) && Double.isFinite(headY) && Double.isFinite(headZ);
        }
    }

    private TrailGeometry() {
    }

    /** Whether a layer is drawn at this detail and quality. */
    public static boolean drawn(VfxProfile.TrailLayer layer, Frame frame) {
        if (frame.quality().ordinal() < layer.minQuality().ordinal()) {
            return false;
        }
        return switch (layer.kind()) {
            case CORE -> true;
            case SHEATH -> frame.detail() != PerformanceManager.Detail.MINIMAL;
            case BANDS -> frame.detail() == PerformanceManager.Detail.FULL;
            case AFTERIMAGE -> frame.detail() == PerformanceManager.Detail.FULL && frame.afterimages();
        };
    }

    /** How long after the projectile is gone its trail still shows: its slowest drawn layer's fade, seconds. */
    public static float lingers(VfxProfile.Trail trail) {
        float longest = 0.0f;
        for (VfxProfile.TrailLayer layer : trail.layers()) {
            longest = Math.max(longest, layer.fade());
        }
        return longest;
    }

    /** Draws every layer of a trail that shows at this frame. */
    public static void draw(TrailPath path, VfxProfile profile, Frame frame, Writer writer) {
        Scratch scratch = new Scratch();
        for (VfxProfile.TrailLayer layer : profile.trail().layers()) {
            if (!drawn(layer, frame)) {
                continue;
            }
            int color = profile.color(layer.tint());
            switch (layer.kind()) {
                case CORE, SHEATH -> ribbon(path, layer, color, frame, writer, scratch, false, 0.0f);
                case BANDS -> {
                    for (int band = 0; band < layer.count(); band++) {
                        ribbon(path, layer, color, frame, writer, scratch, true,
                                (float) (TAU * band / layer.count()));
                    }
                }
                case AFTERIMAGE -> afterimages(path, layer, color, frame, writer, scratch.at);
            }
        }
    }

    /** Working arrays reused through one trail's drawing. */
    private static final class Scratch {
        final double[] a = new double[3];
        final double[] b = new double[3];
        final double[] offsetA = new double[3];
        final double[] offsetB = new double[3];
        final double[] tangent = new double[3];
        final double[] normal = new double[3];
        final double[] binormal = new double[3];
        final double[] at = new double[3];
    }

    /**
     * A ribbon along the path up to the layer's fade: on the path itself, or as a band {@code layer.radius()} from
     * it, turned by {@code phase} plus its twist.
     */
    private static void ribbon(TrailPath path, VfxProfile.TrailLayer layer, int color, Frame frame, Writer writer,
                               Scratch scratch, boolean band, float phase) {
        int count = path.size();
        if (count == 0) {
            return;
        }
        double[] a = scratch.a;
        double[] b = scratch.b;
        float ageA;
        int next;
        if (frame.alive()) {
            a[0] = frame.headX();
            a[1] = frame.headY();
            a[2] = frame.headZ();
            ageA = 0.0f;
            next = 0;
        } else {
            a[0] = path.x(0);
            a[1] = path.y(0);
            a[2] = path.z(0);
            ageA = frame.now() - path.time(0);
            next = 1;
        }
        float fade = layer.fade();
        if (ageA >= fade) {
            return;
        }
        offset(path, Math.max(0, next - 1), layer, frame, frame.now() - ageA, phase, band, scratch, scratch.offsetA);
        for (int index = next; index < count; index++) {
            float ageB = frame.now() - path.time(index);
            b[0] = path.x(index);
            b[1] = path.y(index);
            b[2] = path.z(index);
            boolean last = ageB >= fade;
            if (last) {
                float share = (fade - ageA) / Math.max(1.0e-6f, ageB - ageA);
                b[0] = a[0] + (b[0] - a[0]) * share;
                b[1] = a[1] + (b[1] - a[1]) * share;
                b[2] = a[2] + (b[2] - a[2]) * share;
                ageB = fade;
            }
            offset(path, index, layer, frame, frame.now() - ageB, phase, band, scratch, scratch.offsetB);
            emit(layer, color, frame, writer, a, ageA, scratch.offsetA, b, ageB, scratch.offsetB);
            if (last) {
                return;
            }
            System.arraycopy(b, 0, a, 0, 3);
            System.arraycopy(scratch.offsetB, 0, scratch.offsetA, 0, 3);
            ageA = ageB;
        }
    }

    private static void emit(VfxProfile.TrailLayer layer, int color, Frame frame, Writer writer, double[] a,
                             float ageA, double[] offsetA, double[] b, float ageB, double[] offsetB) {
        float fractionA = ageA / layer.fade();
        float fractionB = ageB / layer.fade();
        float widthA = layer.width().at(fractionA) * frame.scale();
        float widthB = layer.width().at(fractionB) * frame.scale();
        int baseA = layer.tint().rainbow() ? rainbowAt(color, frame.now() - ageA) : color;
        int baseB = layer.tint().rainbow() ? rainbowAt(color, frame.now() - ageB) : color;
        int colorA = fadeColor(baseA, layer.alpha() * (1.0f - fractionA));
        int colorB = fadeColor(baseB, layer.alpha() * (1.0f - fractionB));
        if ((colorA >>> 24) == 0 && (colorB >>> 24) == 0) {
            return;
        }
        writer.segment(a[0] + offsetA[0], a[1] + offsetA[1], a[2] + offsetA[2], widthA, colorA, b[0] + offsetB[0],
                b[1] + offsetB[1], b[2] + offsetB[2], widthB, colorB, layer.material(), GLOW);
    }

    /**
     * Where a band runs beside the path at a point (into {@code out}; zero when it is not a band):
     * {@code radius} out, turned round the path by its twist for the moment the projectile passed ({@code time})
     * plus its phase, so the helix stays where it was drawn.
     */
    private static void offset(TrailPath path, int index, VfxProfile.TrailLayer layer, Frame frame, float time,
                       float phase, boolean band, Scratch scratch, double[] out) {
        if (!band) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        double[] tangent = tangent(path, index, frame, scratch.tangent);
        double[] normal = perpendicular(tangent, scratch.normal);
        double[] binormal = cross(tangent, normal, scratch.binormal);
        double angle = layer.twist() * DEGREES * time + phase;
        double radius = layer.radius() * frame.scale();
        double cos = Math.cos(angle) * radius;
        double sin = Math.sin(angle) * radius;
        out[0] = normal[0] * cos + binormal[0] * sin;
        out[1] = normal[1] * cos + binormal[1] * sin;
        out[2] = normal[2] * cos + binormal[2] * sin;
    }

    /** Copies of the projectile left at fixed moments ({@code every} seconds apart) while they last. */
    private static void afterimages(TrailPath path, VfxProfile.TrailLayer layer, int color, Frame frame,
                                    Writer writer, double[] at) {
        if (path.size() < 2) {
            return;
        }
        float every = layer.every();
        double newest = Math.floor(frame.now() / every) * every;
        for (int step = 0; step < VfxTimeline.MAX_REPEATS; step++) {
            float moment = (float) (newest - step * every);
            float age = frame.now() - moment;
            if (age >= layer.fade() || moment < path.time(path.size() - 1)) {
                return;
            }
            if (moment > path.time(0) || !at(path, moment, at)) {
                continue;
            }
            float fraction = age / layer.fade();
            int base = layer.tint().rainbow() ? rainbowAt(color, moment) : color;
            int faded = fadeColor(base, layer.alpha() * (1.0f - fraction));
            writer.glow(at[0], at[1], at[2], layer.width().at(fraction) * frame.scale(), faded, layer.material(),
                    GLOW);
        }
    }

    /** Where the path was at {@code moment}, between the two points either side of it. */
    static boolean at(TrailPath path, float moment, double[] out) {
        for (int index = 0; index < path.size() - 1; index++) {
            float newer = path.time(index);
            float older = path.time(index + 1);
            if (moment <= newer && moment >= older) {
                float share = newer - older > 1.0e-6f ? (newer - moment) / (newer - older) : 0.0f;
                out[0] = path.x(index) + (path.x(index + 1) - path.x(index)) * share;
                out[1] = path.y(index) + (path.y(index + 1) - path.y(index)) * share;
                out[2] = path.z(index) + (path.z(index + 1) - path.z(index)) * share;
                return true;
            }
        }
        return false;
    }

    private static double[] tangent(TrailPath path, int index, Frame frame, double[] out) {
        int count = path.size();
        double x0;
        double y0;
        double z0;
        if (index == 0 && frame.alive()) {
            x0 = frame.headX();
            y0 = frame.headY();
            z0 = frame.headZ();
        } else {
            int newer = Math.max(0, index - 1);
            x0 = path.x(newer);
            y0 = path.y(newer);
            z0 = path.z(newer);
        }
        int older = Math.min(count - 1, index + 1);
        out[0] = x0 - path.x(older);
        out[1] = y0 - path.y(older);
        out[2] = z0 - path.z(older);
        return normalize(out, 0.0, 0.0, 1.0);
    }

    private static double[] perpendicular(double[] tangent, double[] out) {
        boolean steep = Math.abs(tangent[1]) > 0.95;
        double upX = steep ? 1.0 : 0.0;
        double upY = steep ? 0.0 : 1.0;
        out[0] = tangent[1] * 0.0 - tangent[2] * upY;
        out[1] = tangent[2] * upX - tangent[0] * 0.0;
        out[2] = tangent[0] * upY - tangent[1] * upX;
        return normalize(out, 1.0, 0.0, 0.0);
    }

    private static double[] cross(double[] a, double[] b, double[] out) {
        out[0] = a[1] * b[2] - a[2] * b[1];
        out[1] = a[2] * b[0] - a[0] * b[2];
        out[2] = a[0] * b[1] - a[1] * b[0];
        return out;
    }

    /** Scales {@code vector} to unit length in place, or sets it to the fallback if it has none. */
    private static double[] normalize(double[] vector, double fallbackX, double fallbackY, double fallbackZ) {
        double length = Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
        if (!(length > 1.0e-9)) {
            vector[0] = fallbackX;
            vector[1] = fallbackY;
            vector[2] = fallbackZ;
            return vector;
        }
        vector[0] /= length;
        vector[1] /= length;
        vector[2] /= length;
        return vector;
    }

    /** The rainbow's hue for the moment a point was passed, keeping the layer colour's alpha. */
    static int rainbowAt(int color, float moment) {
        return (color & 0xFF000000) | (SpecialShapes.rainbow(moment * VfxTint.RAINBOW_TURNS) & 0x00FFFFFF);
    }

    /** A colour with its alpha multiplied by {@code share} (0..1). */
    public static int fadeColor(int argb, float share) {
        float clamped = Float.isFinite(share) ? Math.max(0.0f, Math.min(1.0f, share)) : 0.0f;
        int alpha = Math.round((argb >>> 24) * clamped);
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
