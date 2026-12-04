package com.example.bubblegun.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;

/**
 * Passes model vertices on to another consumer, fading out every vertex whose face does not look up.
 *
 * <p>Entity models are drawn without the camera turn (the game applies it separately), so a face normal with
 * a large y points up in the world: the tops of heads, shoulders and backs. Soap blots drawn through this
 * consumer therefore lie where poured soap would land, and vanish on the sides and the underside.
 */
@Environment(EnvType.CLIENT)
public final class TopFacingVertexConsumer implements VertexConsumer {

    /** Faces whose normal points up less than this get nothing… */
    private static final float HIDDEN_BELOW = 0.2f;
    /** …and faces pointing up more than this get everything; in between the soap thins out. */
    private static final float FULL_ABOVE = 0.75f;

    private final VertexConsumer delegate;

    public TopFacingVertexConsumer(VertexConsumer delegate) {
        this.delegate = delegate;
    }

    @Override
    public void vertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                       float normalX, float normalY, float normalZ) {
        float length = MathHelper.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        float up = length > 0.0f ? normalY / length : 0.0f;
        float visibility = MathHelper.clamp((up - HIDDEN_BELOW) / (FULL_ABOVE - HIDDEN_BELOW), 0.0f, 1.0f);
        int alpha = MathHelper.floor(ColorHelper.Argb.getAlpha(color) * visibility);
        int faded = ColorHelper.Argb.getArgb(alpha, ColorHelper.Argb.getRed(color),
                ColorHelper.Argb.getGreen(color), ColorHelper.Argb.getBlue(color));
        delegate.vertex(x, y, z, faded, u, v, overlay, light, normalX, normalY, normalZ);
    }

    @Override
    public VertexConsumer vertex(float x, float y, float z) {
        delegate.vertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        delegate.color(red, green, blue, alpha);
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        delegate.texture(u, v);
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        delegate.overlay(u, v);
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v) {
        delegate.light(u, v);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        delegate.normal(x, y, z);
        return this;
    }
}
