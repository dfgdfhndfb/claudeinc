package com.example.bubblegun.client.warrior;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Vector3f;

/**
 * Draws free-standing coloured boxes and ribbons with any orientation, for geometry built on the fly (chain links,
 * trails). Meant for a layer textured with a plain white texel (the bubble film's middle), so the vertex colour is
 * the colour.
 */
@Environment(EnvType.CLIENT)
public final class BoxQuads {

    private static final float WHITE_U = 0.5f;
    private static final float WHITE_V = 0.5f;
    /** How much darker the sides and the underside are than the top, for a little shape. */
    private static final float SIDE_SHADE = 0.8f;
    private static final float BOTTOM_SHADE = 0.6f;

    private BoxQuads() {
    }

    /**
     * A box centred on {@code center} with its edges along three perpendicular unit axes.
     *
     * @param half half its size along each axis
     * @param rgb  0xRRGGBB
     */
    public static void box(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f center, Vector3f axisX,
                           Vector3f axisY, Vector3f axisZ, Vector3f half, int rgb, int alpha, int light) {
        Vector3f x = new Vector3f(axisX).mul(half.x);
        Vector3f y = new Vector3f(axisY).mul(half.y);
        Vector3f z = new Vector3f(axisZ).mul(half.z);
        Vector3f[] corners = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            corners[i] = new Vector3f(center)
                    .add(new Vector3f(x).mul((i & 1) == 0 ? -1.0f : 1.0f))
                    .add(new Vector3f(y).mul((i & 2) == 0 ? -1.0f : 1.0f))
                    .add(new Vector3f(z).mul((i & 4) == 0 ? -1.0f : 1.0f));
        }
        // Each face: four corners counter-clockwise seen from outside, and its outward normal.
        face(buffer, entry, corners[1], corners[3], corners[7], corners[5], axisX, rgb, alpha, light, SIDE_SHADE);
        face(buffer, entry, corners[4], corners[6], corners[2], corners[0], negate(axisX), rgb, alpha, light,
                SIDE_SHADE);
        face(buffer, entry, corners[2], corners[6], corners[7], corners[3], axisY, rgb, alpha, light, 1.0f);
        face(buffer, entry, corners[1], corners[5], corners[4], corners[0], negate(axisY), rgb, alpha, light,
                BOTTOM_SHADE);
        face(buffer, entry, corners[4], corners[5], corners[7], corners[6], axisZ, rgb, alpha, light, SIDE_SHADE);
        face(buffer, entry, corners[2], corners[3], corners[1], corners[0], negate(axisZ), rgb, alpha, light,
                SIDE_SHADE);
    }

    /**
     * A flat quad with both sides drawn (a ribbon segment), corners in order around it: the edge a-b coloured
     * {@code rgbFront}, the edge c-d {@code rgbBack}.
     */
    public static void quad(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f a, Vector3f b, Vector3f c,
                            Vector3f d, int rgbFront, int alphaFront, int rgbBack, int alphaBack, int light) {
        Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a));
        if (normal.lengthSquared() < 1.0e-12f) {
            return;
        }
        normal.normalize();
        vertex(buffer, entry, a, rgbFront, alphaFront, light, normal, 1.0f);
        vertex(buffer, entry, b, rgbFront, alphaFront, light, normal, 1.0f);
        vertex(buffer, entry, c, rgbBack, alphaBack, light, normal, 1.0f);
        vertex(buffer, entry, d, rgbBack, alphaBack, light, normal, 1.0f);
        Vector3f back = negate(normal);
        vertex(buffer, entry, d, rgbBack, alphaBack, light, back, 1.0f);
        vertex(buffer, entry, c, rgbBack, alphaBack, light, back, 1.0f);
        vertex(buffer, entry, b, rgbFront, alphaFront, light, back, 1.0f);
        vertex(buffer, entry, a, rgbFront, alphaFront, light, back, 1.0f);
    }

    private static void face(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f a, Vector3f b, Vector3f c,
                             Vector3f d, Vector3f normal, int rgb, int alpha, int light, float shade) {
        vertex(buffer, entry, a, rgb, alpha, light, normal, shade);
        vertex(buffer, entry, b, rgb, alpha, light, normal, shade);
        vertex(buffer, entry, c, rgb, alpha, light, normal, shade);
        vertex(buffer, entry, d, rgb, alpha, light, normal, shade);
    }

    private static void vertex(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f at, int rgb, int alpha,
                               int light, Vector3f normal, float shade) {
        buffer.vertex(entry, at.x, at.y, at.z)
                .color(Math.round(((rgb >>> 16) & 0xFF) * shade), Math.round(((rgb >>> 8) & 0xFF) * shade),
                        Math.round((rgb & 0xFF) * shade), alpha)
                .texture(WHITE_U, WHITE_V)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, normal.x, normal.y, normal.z);
    }

    private static Vector3f negate(Vector3f vector) {
        return new Vector3f(vector).negate();
    }
}
