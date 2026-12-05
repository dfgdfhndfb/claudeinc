package com.example.bubblegun.client.slash;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumer;

/**
 * Plays an animated effect texture: passes every vertex on to the real buffer, with its texture {@code v} moved
 * into the frame showing now (the frames are stacked one under another, top first; see {@link SlashTextures}).
 * The shapes keep drawing as if the texture were a single picture.
 */
@Environment(EnvType.CLIENT)
final class FlipbookConsumer implements VertexConsumer {

    private final VertexConsumer delegate;
    private final float frameTop;
    private final float frameHeight;

    /**
     * @param delegate the real buffer
     * @param frame    the frame showing, 0..frames-1
     * @param frames   how many frames the texture holds (at least 1)
     */
    FlipbookConsumer(VertexConsumer delegate, int frame, int frames) {
        int count = Math.max(1, frames);
        this.delegate = delegate;
        this.frameHeight = 1.0f / count;
        this.frameTop = Math.floorMod(frame, count) * frameHeight;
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
        // Clamped inside the frame, so a v of exactly 0 or 1 never samples the neighbouring frame.
        float inside = Math.max(0.0f, Math.min(0.999f, v));
        delegate.texture(u, frameTop + inside * frameHeight);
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
