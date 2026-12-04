package com.example.bubblegun.client.blower;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Draws soap film geometry procedurally: deformable bubble spheres, the film neck between a bubble and the
 * blower's ring, and the light rays and sparkles of a pop.
 *
 * <p>The film colour is computed per vertex like a cheap soap bubble shader: thin-film interference hues that
 * drift with the film thickness (thinner at the top, swirling), running through blue, turquoise, pink, violet,
 * yellow and pearl white; a Fresnel term that keeps the middle see-through and the rim bright; a sky-tinted
 * upper half and darker lower half that read as reflections of the world; and two specular glints.
 *
 * <p>All positions are relative to the bubble centre, in the frame of the matrix entry given (which must have no
 * rotation, as with entity and world rendering), and {@code camera} is the camera in that same frame.
 */
@Environment(EnvType.CLIENT)
public final class BubbleShell {

    /** Plain white texture: every colour comes from the vertices. */
    public static final Identifier TEXTURE = Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/bubble_film.png");

    private static final float[][] PALETTE = {
        {0.47f, 0.75f, 1.0f},   // blue
        {0.44f, 0.90f, 0.91f},  // turquoise
        {0.96f, 0.71f, 0.91f},  // pink
        {0.74f, 0.66f, 1.0f},   // violet
        {1.0f, 0.93f, 0.59f},   // yellow
        {0.96f, 0.97f, 1.0f},   // pearl white
    };
    private static final float[] PEARL = {0.96f, 0.97f, 1.0f};
    private static final float[] GROUND = {0.33f, 0.36f, 0.40f};
    private static final Vector3f KEY_LIGHT = new Vector3f(-0.35f, 1.0f, 0.45f).normalize();
    private static final Vector3f WINDOW_LIGHT = new Vector3f(0.6f, 0.3f, -0.7f).normalize();
    private static final float KEY_SHININESS = 60.0f;
    private static final float WINDOW_SHININESS = 25.0f;
    private static final float SHRED_KEEP = 0.6f;

    private BubbleShell() {
    }

    /**
     * How the film looks.
     *
     * @param time           seconds, drives the swirl and the wobble
     * @param wobble         slow surface waves, as a share of the radius
     * @param tremble        fast shivering waves, as a share of the radius
     * @param shimmer        extra iridescence (rainbow amulet, the omen of a pop)
     * @param alpha          overall opacity factor
     * @param sky            sky colour (0..1) for the upper reflection
     * @param highlightShift moves the glints (they jump right before a pop)
     * @param pale           washes the colours out to a pearly white (shock wave, flash)
     */
    public record Look(float time, float wobble, float tremble, float shimmer, float alpha, Vector3f sky,
                       float highlightShift, boolean pale) {
    }

    /**
     * The shape of a bubble.
     *
     * @param radius          radius in blocks
     * @param squash          positive flattens and widens, negative stretches up
     * @param motionDirection unit direction the bubble moves in
     * @param motion          stretch along the motion, as a share of the radius
     * @param pullDirection   unit direction of the ring the bubble tears off
     * @param pull            teardrop stretch towards the ring, as a share of the radius
     */
    public record Shape(float radius, float squash, Vector3f motionDirection, float motion, Vector3f pullDirection,
                        float pull) {

        /** A plain round bubble. */
        public static Shape round(float radius) {
            return new Shape(radius, 0.0f, new Vector3f(0.0f, 1.0f, 0.0f), 0.0f,
                    new Vector3f(0.0f, 1.0f, 0.0f), 0.0f);
        }
    }

    /** Latitude bands of the sphere mesh for a bubble of this size. */
    public static int detailFor(float radius) {
        if (radius < 0.3f) {
            return 10;
        }
        return radius < 0.9f ? 14 : 20;
    }

    /**
     * Draws a sphere of soap film.
     *
     * @param shatter 0 for a whole bubble; above 0 the film is torn into shreds that fly out, shrink and fade,
     *                gone at 1
     * @param seed    picks which shreds survive and how fast they fly
     */
    public static void sphere(MatrixStack.Entry entry, VertexConsumer buffer, int light, Vector3f camera,
                              Shape shape, Look look, int bands, float shatter, int seed) {
        int lat = Math.max(4, bands);
        int lon = lat * 2;
        Vector3f[][] positions = new Vector3f[lat + 1][lon + 1];
        Vector3f[][] normals = new Vector3f[lat + 1][lon + 1];
        int[][] colors = new int[lat + 1][lon + 1];
        float t = look.time();
        float collapse = shatter > 0.0f ? 1.0f - 0.3f * Math.min(1.0f, shatter * 3.0f) : 1.0f;
        float radius = shape.radius() * collapse;
        for (int i = 0; i <= lat; i++) {
            float theta = MathHelper.PI * i / lat;
            for (int j = 0; j <= lon; j++) {
                float phi = MathHelper.TAU * j / lon;
                Vector3f normal = new Vector3f(MathHelper.sin(theta) * MathHelper.cos(phi), MathHelper.cos(theta),
                        MathHelper.sin(theta) * MathHelper.sin(phi));
                float bulge = 1.0f
                        + look.wobble() * (0.6f * MathHelper.sin(3 * phi + 2.1f * t) * MathHelper.sin(2 * theta + 1.3f * t)
                        + 0.4f * MathHelper.sin(5 * phi - 2.7f * t) * MathHelper.sin(3 * theta + 0.9f * t))
                        + look.tremble() * MathHelper.sin(9 * phi + 13.0f * t) * MathHelper.sin(7 * theta - 11.0f * t);
                Vector3f position = new Vector3f(normal).mul(radius * bulge);
                position.y *= 1.0f - shape.squash();
                position.x *= 1.0f + shape.squash() * 0.5f;
                position.z *= 1.0f + shape.squash() * 0.5f;
                float along = normal.dot(shape.motionDirection());
                position.add(new Vector3f(shape.motionDirection()).mul(radius * shape.motion() * along));
                float toward = normal.dot(shape.pullDirection());
                if (toward > 0.0f) {
                    position.add(new Vector3f(shape.pullDirection()).mul(radius * shape.pull() * toward * toward * toward));
                }
                positions[i][j] = position;
                normals[i][j] = normal;
                colors[i][j] = filmColor(normal, position, camera, look, phi, theta);
            }
        }
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                if (shatter <= 0.0f) {
                    quad(entry, buffer, light, positions, normals, colors, i, j, null, 1.0f, 1.0f);
                    continue;
                }
                int hash = hash(i, j, seed);
                if ((hash & 0xFF) / 255.0f > SHRED_KEEP) {
                    continue;
                }
                float speed = 0.6f + 1.4f * ((hash >>> 8) & 0xFF) / 255.0f;
                Vector3f middle = new Vector3f(positions[i][j]).add(positions[i + 1][j]).add(positions[i + 1][j + 1])
                        .add(positions[i][j + 1]).mul(0.25f);
                Vector3f outward = middle.lengthSquared() > 1.0E-8f ? new Vector3f(middle).normalize()
                        : new Vector3f(0.0f, 1.0f, 0.0f);
                Vector3f offset = outward.mul(shape.radius() * shatter * speed)
                        .add(0.0f, -0.6f * shatter * shatter * shape.radius(), 0.0f);
                float fade = (float) Math.pow(1.0f - shatter, 1.5f) * 1.6f;
                quad(entry, buffer, light, positions, normals, colors, i, j, offset, 1.0f - 0.7f * shatter, fade);
            }
        }
    }

    private static void quad(MatrixStack.Entry entry, VertexConsumer buffer, int light, Vector3f[][] positions,
                             Vector3f[][] normals, int[][] colors, int i, int j, @Nullable Vector3f offset, float shrink,
                             float alphaScale) {
        int[][] corners = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
        Vector3f middle = null;
        if (offset != null) {
            middle = new Vector3f();
            for (int[] corner : corners) {
                middle.add(positions[corner[0]][corner[1]]);
            }
            middle.mul(0.25f);
        }
        for (int[] corner : corners) {
            Vector3f position = positions[corner[0]][corner[1]];
            if (middle != null) {
                position = new Vector3f(position).sub(middle).mul(shrink).add(middle).add(offset);
            }
            Vector3f normal = normals[corner[0]][corner[1]];
            int color = colors[corner[0]][corner[1]];
            int alpha = Math.min(255, Math.round(((color >>> 24) & 0xFF) * alphaScale));
            vertex(entry, buffer, light, position, normal, color, alpha);
        }
    }

    /**
     * Draws the film neck from {@code start} (the ring) to {@code end} (the bubble), as a tapered tube.
     *
     * @param pinch 0 for an even neck, towards 1 the middle thins to a thread just before it snaps
     */
    public static void neck(MatrixStack.Entry entry, VertexConsumer buffer, int light, Vector3f camera,
                            Vector3f start, Vector3f end, float thickness, float pinch, Look look) {
        final int sides = 8;
        final int segments = 6;
        Vector3f axis = new Vector3f(end).sub(start);
        float length = axis.length();
        if (length < 1.0E-4f || thickness <= 0.0f) {
            return;
        }
        axis.div(length);
        Vector3f helper = Math.abs(axis.y) < 0.9f ? new Vector3f(0.0f, 1.0f, 0.0f) : new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f u = new Vector3f(axis).cross(helper).normalize();
        Vector3f v = new Vector3f(axis).cross(u).normalize();
        Vector3f[][] ring = new Vector3f[segments + 1][sides + 1];
        Vector3f[][] normal = new Vector3f[segments + 1][sides + 1];
        int[][] color = new int[segments + 1][sides + 1];
        for (int s = 0; s <= segments; s++) {
            float along = s / (float) segments;
            float radius = thickness * (1.0f - pinch * MathHelper.sin(MathHelper.PI * along));
            Vector3f center = new Vector3f(start).lerp(end, along);
            for (int k = 0; k <= sides; k++) {
                float angle = MathHelper.TAU * k / sides;
                Vector3f out = new Vector3f(u).mul(MathHelper.cos(angle)).add(new Vector3f(v).mul(MathHelper.sin(angle)));
                ring[s][k] = new Vector3f(out).mul(radius).add(center);
                normal[s][k] = out;
                color[s][k] = filmColor(out, ring[s][k], camera, look, angle, along * MathHelper.PI);
            }
        }
        for (int s = 0; s < segments; s++) {
            for (int k = 0; k < sides; k++) {
                quad(entry, buffer, light, ring, normal, color, s, k, null, 1.0f, 1.0f);
            }
        }
    }

    /**
     * The short light rays of a burst, flying out from the shell and shrinking.
     *
     * @param progress 0 at the burst, 1 when gone
     */
    public static void rays(MatrixStack.Entry entry, VertexConsumer buffer, int light, Vector3f camera, float radius,
                            float progress, int seed) {
        if (progress >= 1.0f) {
            return;
        }
        final int count = 14;
        float fade = (1.0f - progress) * (1.0f - progress);
        float width = 0.025f + radius * 0.02f;
        for (int i = 0; i < count; i++) {
            Vector3f direction = spread(i, count, seed);
            float from = radius * (1.0f + 1.2f * progress);
            float to = from + radius * 0.6f * (1.0f - progress) + 0.1f;
            Vector3f a = new Vector3f(direction).mul(from);
            Vector3f b = new Vector3f(direction).mul(to);
            Vector3f view = new Vector3f(camera).sub(a).normalize();
            Vector3f side = new Vector3f(direction).cross(view);
            if (side.lengthSquared() < 1.0E-6f) {
                continue;
            }
            side.normalize().mul(width);
            int color = rainbow(i / (float) count + seed * 0.07f);
            int alpha = Math.round(230 * fade);
            vertex(entry, buffer, light, new Vector3f(a).sub(side), direction, color, alpha);
            vertex(entry, buffer, light, new Vector3f(a).add(side), direction, color, alpha);
            vertex(entry, buffer, light, new Vector3f(side).mul(0.2f).add(b), direction, color, 0);
            vertex(entry, buffer, light, new Vector3f(side).mul(-0.2f).add(b), direction, color, 0);
        }
    }

    /**
     * Glittering star sparkles thrown out by a burst, falling slightly and blinking out.
     *
     * @param right    camera right in this frame
     * @param up       camera up in this frame
     * @param progress 0 at the burst, 1 when gone
     */
    public static void sparkles(MatrixStack.Entry entry, VertexConsumer buffer, int light, Vector3f right, Vector3f up,
                                float radius, float progress, float time, int count, int seed) {
        if (progress >= 1.0f) {
            return;
        }
        for (int i = 0; i < count; i++) {
            Vector3f direction = spread(i, count, seed + 31);
            int hash = hash(i, 7, seed);
            float speed = 1.0f + 1.4f * (hash & 0xFF) / 255.0f;
            Vector3f center = new Vector3f(direction).mul(radius * (1.0f + speed * progress))
                    .add(0.0f, -0.4f * progress * progress * (0.5f + radius), 0.0f);
            float size = (0.025f + 0.04f * (1.0f - progress)) * (0.7f + radius * 0.3f);
            float blink = 0.5f + 0.5f * MathHelper.sin(time * 25.0f + i * 1.7f);
            int alpha = Math.round(255 * (1.0f - progress) * blink);
            int color = rainbow(i / (float) count + 0.5f);
            star(entry, buffer, light, center, right, up, size, color, alpha);
        }
    }

    private static void star(MatrixStack.Entry entry, VertexConsumer buffer, int light, Vector3f center,
                             Vector3f right, Vector3f up, float size, int color, int alpha) {
        Vector3f facing = new Vector3f(right).cross(up);
        for (int arm = 0; arm < 2; arm++) {
            Vector3f long1 = new Vector3f(arm == 0 ? right : up).mul(size * 2.5f);
            Vector3f thin = new Vector3f(arm == 0 ? up : right).mul(size * 0.35f);
            vertex(entry, buffer, light, new Vector3f(center).sub(long1), facing, color, alpha);
            vertex(entry, buffer, light, new Vector3f(center).add(thin), facing, 0xFFFFFFFF, alpha);
            vertex(entry, buffer, light, new Vector3f(center).add(long1), facing, color, alpha);
            vertex(entry, buffer, light, new Vector3f(center).sub(thin), facing, 0xFFFFFFFF, alpha);
        }
    }

    /** Film colour with alpha (ARGB) at one point of the film. */
    private static int filmColor(Vector3f normal, Vector3f position, Vector3f camera, Look look, float phi,
                                 float theta) {
        Vector3f view = new Vector3f(camera).sub(position);
        if (view.lengthSquared() < 1.0E-8f) {
            view.set(0.0f, 0.0f, 1.0f);
        }
        view.normalize();
        float facing = Math.abs(normal.dot(view));
        float fresnel = (float) Math.pow(1.0f - facing, 2.2f);
        float t = look.time();
        float shimmer = look.shimmer();
        float thickness = 0.5f + 0.35f * normal.y + 0.15f * MathHelper.sin(2 * phi + 3 * theta + 0.8f * t)
                + 0.12f * facing + 0.1f * shimmer * MathHelper.sin(4 * phi - t);
        float hue = thickness * 1.6f + 0.04f * t;
        float[] film = palette(hue - MathHelper.floor(hue));
        float vivid = 0.55f + 0.2f * Math.min(2.0f, shimmer);
        float[] color = mix(PEARL, film, vivid);
        if (look.pale()) {
            color = mix(color, PEARL, 0.75f);
        }
        float[] sky = {look.sky().x, look.sky().y, look.sky().z};
        color = normal.y > 0.0f ? mix(color, sky, 0.3f * normal.y) : mix(color, GROUND, -0.25f * normal.y);

        Vector3f key = new Vector3f(KEY_LIGHT).add(look.highlightShift(), 0.0f, -look.highlightShift()).normalize();
        float spec = specular(normal, view, key, KEY_SHININESS);
        float window = 0.35f * specular(normal, view, WINDOW_LIGHT, WINDOW_SHININESS);
        color = mix(color, PEARL, Math.min(1.0f, spec + window));
        float alpha = look.alpha() * (0.06f + 0.6f * fresnel + 0.06f * shimmer + 0.85f * spec + 0.3f * window);
        int a = Math.round(MathHelper.clamp(alpha, 0.0f, 1.0f) * 255.0f);
        return (a << 24) | (channel(color[0]) << 16) | (channel(color[1]) << 8) | channel(color[2]);
    }

    private static float specular(Vector3f normal, Vector3f view, Vector3f light, float shininess) {
        Vector3f half = new Vector3f(light).add(view);
        if (half.lengthSquared() < 1.0E-8f) {
            return 0.0f;
        }
        half.normalize();
        return (float) Math.pow(Math.max(0.0f, normal.dot(half)), shininess);
    }

    /** The film palette, cycled smoothly; {@code hue} is 0..1. */
    private static float[] palette(float hue) {
        float position = hue * PALETTE.length;
        int index = MathHelper.floor(position);
        float fraction = position - index;
        float[] from = PALETTE[Math.floorMod(index, PALETTE.length)];
        float[] to = PALETTE[Math.floorMod(index + 1, PALETTE.length)];
        return mix(from, to, fraction);
    }

    /** An opaque palette colour as RGB int, for rays and sparkles. */
    private static int rainbow(float hue) {
        float[] color = palette(hue - MathHelper.floor(hue));
        return 0xFF000000 | (channel(color[0]) << 16) | (channel(color[1]) << 8) | channel(color[2]);
    }

    private static float[] mix(float[] a, float[] b, float amount) {
        float t = MathHelper.clamp(amount, 0.0f, 1.0f);
        return new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static int channel(float value) {
        return Math.round(MathHelper.clamp(value, 0.0f, 1.0f) * 255.0f);
    }

    /** Evenly spread directions on a sphere (golden spiral), turned by the seed. */
    private static Vector3f spread(int index, int count, int seed) {
        float y = 1.0f - 2.0f * (index + 0.5f) / count;
        float ring = (float) Math.sqrt(Math.max(0.0f, 1.0f - y * y));
        float angle = index * 2.39996f + seed * 0.37f;
        return new Vector3f(ring * MathHelper.cos(angle), y, ring * MathHelper.sin(angle));
    }

    private static int hash(int a, int b, int seed) {
        int h = a * 0x45D9F3B ^ b * 0x119DE1F3 ^ seed * 0x27D4EB2D;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return h;
    }

    private static void vertex(MatrixStack.Entry entry, VertexConsumer buffer, int light, Vector3f position,
                               Vector3f normal, int color, int alpha) {
        buffer.vertex(entry, position.x, position.y, position.z)
                .color((color >>> 16) & 0xFF, (color >>> 8) & 0xFF, color & 0xFF, alpha)
                .texture(0.5f, 0.5f)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, normal.x, normal.y, normal.z);
    }
}
