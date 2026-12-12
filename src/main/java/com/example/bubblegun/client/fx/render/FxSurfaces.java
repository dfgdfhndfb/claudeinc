package com.example.bubblegun.client.fx.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * BubbleFX materials for model surfaces, as render layers any entity, armour or item renderer can draw into with
 * the entity vertex format:
 * <ul>
 *   <li>{@link #iridescent}: crystal and soap film, see-through, colours running with the angle and with time;</li>
 *   <li>{@link #pearl}: a mother-of-pearl sheen added over a cut-out surface already drawn (same vertices);</li>
 *   <li>{@link #channel}: glowing energy channels with running waves (overlay u = 1 turns the waves on; the light
 *       slot's u then carries the wave phase);</li>
 *   <li>{@link #sphere}: perfect soap bubbles with swirling liquid inside;</li>
 *   <li>{@link #glow}: the same glowing surfaces drawn as light into the bloom buffer (only while the world is
 *       drawn; elsewhere it draws nothing).</li>
 * </ul>
 * Every method returns null when the material cannot be used right now (an Iris shader pack is on, or the shaders
 * did not load): the caller then draws with the game's own layers instead.
 */
@Environment(EnvType.CLIENT)
public final class FxSurfaces extends RenderLayer {

    private static final int BUFFER_SIZE = 1536;

    private static final Target BLOOM_TARGET = new Target("bubblegun_fx_bloom", FxFrame::beginGlow,
            FxFrame::endGlow);

    private static final Function<Identifier, RenderLayer> IRIDESCENT = Util.memoize(texture -> of(
            "bubblegun_fx_iridescent", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS, BUFFER_SIZE, true, true, MultiPhaseParameters.builder()
                    .program(new ShaderProgram(FxShaders::iridescent))
                    .texture(new Texture(texture, false, false))
                    .transparency(TRANSLUCENT_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .lightmap(ENABLE_LIGHTMAP)
                    .writeMaskState(COLOR_MASK)
                    .build(false)));

    private static final Function<Identifier, RenderLayer> PEARL = Util.memoize(texture -> of(
            "bubblegun_fx_pearl", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS, BUFFER_SIZE, false, true, MultiPhaseParameters.builder()
                    .program(new ShaderProgram(FxShaders::pearl))
                    .texture(new Texture(texture, false, false))
                    .transparency(ADDITIVE_TRANSPARENCY)
                    .depthTest(EQUAL_DEPTH_TEST)
                    .cull(DISABLE_CULLING)
                    .lightmap(ENABLE_LIGHTMAP)
                    .writeMaskState(COLOR_MASK)
                    .build(false)));

    private static final Function<Identifier, RenderLayer> CHANNEL = Util.memoize(texture -> of(
            "bubblegun_fx_channel", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS, BUFFER_SIZE, false, true, MultiPhaseParameters.builder()
                    .program(new ShaderProgram(FxShaders::channel))
                    .texture(new Texture(texture, false, false))
                    .transparency(TRANSLUCENT_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .writeMaskState(COLOR_MASK)
                    .build(false)));

    private static final Function<Identifier, RenderLayer> GLOW = Util.memoize(texture -> of(
            "bubblegun_fx_glow", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS, BUFFER_SIZE, false, true, MultiPhaseParameters.builder()
                    .program(new ShaderProgram(FxShaders::glow))
                    .texture(new Texture(texture, false, false))
                    .transparency(ADDITIVE_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .writeMaskState(COLOR_MASK)
                    .target(BLOOM_TARGET)
                    .build(false)));

    private static final RenderLayer SPHERE = of(
            "bubblegun_fx_sphere", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS, BUFFER_SIZE, false, true, MultiPhaseParameters.builder()
                    .program(new ShaderProgram(FxShaders::sphere))
                    .transparency(TRANSLUCENT_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .lightmap(ENABLE_LIGHTMAP)
                    .writeMaskState(COLOR_MASK)
                    .build(false));

    private FxSurfaces(String name, VertexFormat format, VertexFormat.DrawMode mode, int size, boolean crumbling,
                       boolean translucent, Runnable start, Runnable end) {
        super(name, format, mode, size, crumbling, translucent, start, end);
    }

    /** Whether the materials can be used now: their shaders loaded and no shader pack is drawing the world. */
    public static boolean available() {
        return FxShaders.surfacesReady() && !FxCompat.shaderPackActive();
    }

    /**
     * Soap bubbles drawn as spheres (camera-facing discs, UV 0..1 across; colour = the liquid's tint, overlay u =
     * the film's thickness in nanometres), or null if unavailable (draw a pre-drawn bubble texture instead).
     */
    public static @Nullable RenderLayer sphere() {
        return available() ? SPHERE : null;
    }

    /** Crystal and soap film over {@code texture}, or null if unavailable (draw it translucent instead). */
    public static @Nullable RenderLayer iridescent(Identifier texture) {
        return available() ? IRIDESCENT.apply(texture) : null;
    }

    /** A pearl sheen over a cut-out surface of {@code texture}, or null if unavailable (draw nothing extra). */
    public static @Nullable RenderLayer pearl(Identifier texture) {
        return available() ? PEARL.apply(texture) : null;
    }

    /** Glowing channels of {@code texture}, or null if unavailable (draw them emissive instead). */
    public static @Nullable RenderLayer channel(Identifier texture) {
        return available() ? CHANNEL.apply(texture) : null;
    }

    /**
     * The glow of {@code texture}'s glowing surfaces into the bloom buffer, or null if unavailable (or bloom is off:
     * there is nothing to draw into).
     */
    public static @Nullable RenderLayer glow(Identifier texture, boolean bloomEnabled) {
        return bloomEnabled && available() ? GLOW.apply(texture) : null;
    }
}
