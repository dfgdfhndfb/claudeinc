package com.example.bubblegun.client.slash;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.util.function.Function;

/**
 * The render layers of the swing and impact effects. Like the game's own layers, their pixel-art textures are drawn
 * unfiltered, so every pixel shows crisp; unlike them, both sides of every face are drawn (a trail is seen from
 * either side) and nothing writes depth (overlapping effects never cut holes in each other).
 *
 * <ul>
 *   <li>{@link #glow}: added to what is behind, never darkening it: light, energy, sparks. The vertex colour
 *       scales the brightness; alpha is ignored.</li>
 *   <li>{@link #soft}: blended over what is behind: smoke, shadow, ripples of air. The vertex alpha is the
 *       coverage.</li>
 * </ul>
 * Both use the entity vertex format (position, colour, texture, overlay, light, normal) and draw full-bright.
 */
@Environment(EnvType.CLIENT)
public final class SlashLayers extends RenderLayer {

    private static final int BUFFER_SIZE = 4096;

    private static final Function<Identifier, RenderLayer> GLOW = Util.memoize(texture -> of(
            BubbleGunMod.MOD_ID + "_effect_glow", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS, BUFFER_SIZE, false, true,
            MultiPhaseParameters.builder()
                    .program(EYES_PROGRAM)
                    .texture(new Texture(texture, false, false))
                    .transparency(ADDITIVE_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .writeMaskState(COLOR_MASK)
                    .build(false)));

    private static final Function<Identifier, RenderLayer> SOFT = Util.memoize(texture -> of(
            BubbleGunMod.MOD_ID + "_effect_soft", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS, BUFFER_SIZE, false, true,
            MultiPhaseParameters.builder()
                    .program(ENTITY_TRANSLUCENT_EMISSIVE_PROGRAM)
                    .texture(new Texture(texture, false, false))
                    .transparency(TRANSLUCENT_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .overlay(ENABLE_OVERLAY_COLOR)
                    .writeMaskState(COLOR_MASK)
                    .build(false)));

    private SlashLayers(String name, VertexFormat format, VertexFormat.DrawMode mode, int size, boolean crumbling,
                        boolean translucent, Runnable begin, Runnable end) {
        super(name, format, mode, size, crumbling, translucent, begin, end);
        throw new UnsupportedOperationException("only holds layer factories");
    }

    /** A layer adding a texture's light to what is behind it. */
    public static RenderLayer glow(Identifier texture) {
        return GLOW.apply(texture);
    }

    /** A layer blending a texture over what is behind it. */
    public static RenderLayer soft(Identifier texture) {
        return SOFT.apply(texture);
    }

    /** The buffer to draw shapes adding a texture's light into, playing it if it is animated. */
    public static VertexConsumer glow(VertexConsumerProvider consumers, Identifier texture) {
        return SlashTextures.animate(consumers.getBuffer(glow(texture)), texture);
    }

    /** The buffer to draw shapes blending a texture over the world into, playing it if it is animated. */
    public static VertexConsumer soft(VertexConsumerProvider consumers, Identifier texture) {
        return SlashTextures.animate(consumers.getBuffer(soft(texture)), texture);
    }
}
