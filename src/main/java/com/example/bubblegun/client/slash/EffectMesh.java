package com.example.bubblegun.client.slash;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;

/**
 * Simple shapes for the effect layers ({@link SlashLayers}): rings lying in a plane and strips facing the camera.
 * Positions are in the space of the given matrix entry. A glowing shape's colour is scaled by its strength (light
 * added); a soft shape's strength is its alpha.
 */
@Environment(EnvType.CLIENT)
public final class EffectMesh {

    private static final int FULL_BRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;

    private EffectMesh() {
    }

    /**
     * A flat ring around {@code center} in the plane of the unit vectors {@code axisA} and {@code axisB}, from
     * radius {@code inner} to {@code outer}; texture u runs once around it (shifted by {@code turn}, in turns) and
     * v from the inner edge (0) to the outer (1).
     *
     * @param segments pieces around the ring (at least 3)
     */
    public static void ring(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f center, Vector3f axisA,
                            Vector3f axisB, float inner, float outer, int segments, float turn, int color,
                            float strength, boolean additive) {
        int pieces = Math.max(3, segments);
        for (int index = 0; index < pieces; index++) {
            float from = index / (float) pieces;
            float to = (index + 1) / (float) pieces;
            Vector3f a0 = around(center, axisA, axisB, inner, from);
            Vector3f a1 = around(center, axisA, axisB, inner, to);
            Vector3f b1 = around(center, axisA, axisB, outer, to);
            Vector3f b0 = around(center, axisA, axisB, outer, from);
            vertex(buffer, entry, a0, from + turn, 0.0f, color, strength, additive);
            vertex(buffer, entry, a1, to + turn, 0.0f, color, strength, additive);
            vertex(buffer, entry, b1, to + turn, 1.0f, color, strength, additive);
            vertex(buffer, entry, b0, from + turn, 1.0f, color, strength, additive);
        }
    }

    /**
     * A strip through {@code points}, {@code width} wide, turned to face {@code eye}; texture u runs along it
     * (0..1) and v across it (0..1). {@code strengths} gives each point's strength.
     */
    public static void strip(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f[] points, float[] strengths,
                             Vector3f eye, float width, int color, boolean additive) {
        if (points.length < 2 || strengths.length != points.length) {
            return;
        }
        Vector3f[] left = new Vector3f[points.length];
        Vector3f[] right = new Vector3f[points.length];
        for (int index = 0; index < points.length; index++) {
            Vector3f along = new Vector3f(points[Math.min(points.length - 1, index + 1)])
                    .sub(points[Math.max(0, index - 1)]);
            Vector3f toEye = new Vector3f(eye).sub(points[index]);
            Vector3f side = along.cross(toEye);
            if (side.lengthSquared() < 1.0e-12f) {
                side.set(0.0f, 1.0f, 0.0f);
            }
            side.normalize().mul(width * 0.5f);
            left[index] = new Vector3f(points[index]).sub(side);
            right[index] = new Vector3f(points[index]).add(side);
        }
        for (int index = 0; index + 1 < points.length; index++) {
            float u0 = index / (float) (points.length - 1);
            float u1 = (index + 1) / (float) (points.length - 1);
            vertex(buffer, entry, left[index], u0, 0.0f, color, strengths[index], additive);
            vertex(buffer, entry, right[index], u0, 1.0f, color, strengths[index], additive);
            vertex(buffer, entry, right[index + 1], u1, 1.0f, color, strengths[index + 1], additive);
            vertex(buffer, entry, left[index + 1], u1, 0.0f, color, strengths[index + 1], additive);
        }
    }

    /**
     * A flat square around {@code center} in the plane of {@code axisA} and {@code axisB}, {@code half} from the
     * centre to each side, the whole texture across it.
     */
    public static void square(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f center, Vector3f axisA,
                              Vector3f axisB, float half, int color, float strength, boolean additive) {
        Vector3f a = new Vector3f(axisA).mul(half);
        Vector3f b = new Vector3f(axisB).mul(half);
        vertex(buffer, entry, new Vector3f(center).sub(a).sub(b), 0.0f, 0.0f, color, strength, additive);
        vertex(buffer, entry, new Vector3f(center).add(a).sub(b), 1.0f, 0.0f, color, strength, additive);
        vertex(buffer, entry, new Vector3f(center).add(a).add(b), 1.0f, 1.0f, color, strength, additive);
        vertex(buffer, entry, new Vector3f(center).sub(a).add(b), 0.0f, 1.0f, color, strength, additive);
    }

    private static Vector3f around(Vector3f center, Vector3f axisA, Vector3f axisB, float radius, float turns) {
        float angle = turns * MathHelper.TAU;
        return new Vector3f(axisA).mul(MathHelper.cos(angle) * radius)
                .add(new Vector3f(axisB).mul(MathHelper.sin(angle) * radius)).add(center);
    }

    /** One vertex of an effect layer. */
    static void vertex(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f at, float u, float v, int color,
                       float strength, boolean additive) {
        float amount = MathHelper.clamp(strength, 0.0f, 1.0f);
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        if (additive) {
            red = Math.round(red * amount);
            green = Math.round(green * amount);
            blue = Math.round(blue * amount);
        }
        buffer.vertex(entry, at.x, at.y, at.z)
                .color(red, green, blue, additive ? 255 : Math.round(255 * amount))
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(FULL_BRIGHT)
                .normal(entry, 0.0f, 1.0f, 0.0f);
    }
}
