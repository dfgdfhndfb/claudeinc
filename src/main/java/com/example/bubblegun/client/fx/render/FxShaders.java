package com.example.bubblegun.client.fx.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The effect engine's core shaders ({@code assets/bubblegun/shaders/core/fx_*}), loaded with the game's own shaders
 * and reloaded with them (F3+T). Until they have loaded, or if a resource pack breaks them, the getters return null
 * and the effects fall back to vanilla shaders.
 */
@Environment(EnvType.CLIENT)
public final class FxShaders {

    private static @Nullable ShaderProgram particle;
    private static @Nullable ShaderProgram distortion;
    private static @Nullable ShaderProgram downsample;
    private static @Nullable ShaderProgram upsample;
    private static @Nullable ShaderProgram composite;

    private FxShaders() {
    }

    /** Registers the shaders. Call once from the client entrypoint. */
    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(id("fx_particle"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
                    program -> particle = program);
            context.register(id("fx_distortion"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
                    program -> distortion = program);
            context.register(id("fx_down"), VertexFormats.POSITION_TEXTURE, program -> downsample = program);
            context.register(id("fx_up"), VertexFormats.POSITION_TEXTURE, program -> upsample = program);
            context.register(id("fx_composite"), VertexFormats.POSITION_TEXTURE, program -> composite = program);
        });
    }

    private static Identifier id(String name) {
        return Identifier.of("bubblegun", name);
    }

    /** Particles: sprites, glowing sprites, iridescent bubbles; or null if not loaded. */
    public static @Nullable ShaderProgram particle() {
        return particle;
    }

    /** Distortion shapes, written into the distortion buffer; or null. */
    public static @Nullable ShaderProgram distortion() {
        return distortion;
    }

    /** Bloom's halving blur; or null. */
    public static @Nullable ShaderProgram downsample() {
        return downsample;
    }

    /** Bloom's doubling blur; or null. */
    public static @Nullable ShaderProgram upsample() {
        return upsample;
    }

    /** The final pass: distortion, bloom and screen pulses; or null. */
    public static @Nullable ShaderProgram composite() {
        return composite;
    }

    /** Whether every post-processing shader has loaded. */
    public static boolean postReady() {
        return distortion != null && downsample != null && upsample != null && composite != null;
    }
}
