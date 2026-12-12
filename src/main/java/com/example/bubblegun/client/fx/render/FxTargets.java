package com.example.bubblegun.client.fx.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

/**
 * The engine's own framebuffers: a copy of the scene for the final pass to read, the bloom buffer and its chain of
 * ever smaller blur levels, and the distortion buffer. Each is made when first needed, follows the window's size
 * (resizing, not remaking, when it changes) and is deleted as soon as nothing needs it, so turning an effect off
 * also frees its video memory.
 */
@Environment(EnvType.CLIENT)
final class FxTargets {

    private @Nullable SimpleFramebuffer sceneCopy;
    private @Nullable SimpleFramebuffer bloom;
    private @Nullable SimpleFramebuffer distortion;
    private SimpleFramebuffer[] levels = new SimpleFramebuffer[0];

    /**
     * Makes sure the buffers needed this frame exist at the screen's size, and frees the ones that are not needed.
     *
     * @param width          the screen's width, pixels (above 0)
     * @param height         the screen's height, pixels (above 0)
     * @param wantBloom      whether bloom runs
     * @param bloomPasses    how many times bloom halves (0 or more)
     * @param wantDistortion whether distortion runs
     */
    void prepare(int width, int height, boolean wantBloom, int bloomPasses, boolean wantDistortion) {
        sceneCopy = fit(sceneCopy, width, height, false);
        if (wantBloom) {
            bloom = fit(bloom, width, height, true);
            fitLevels(width, height, Math.max(1, bloomPasses));
        } else {
            bloom = free(bloom);
            fitLevels(width, height, 0);
        }
        distortion = wantDistortion ? fit(distortion, width, height, true) : free(distortion);
    }

    /** The scene copy; only valid after {@link #prepare}. */
    SimpleFramebuffer sceneCopy() {
        if (sceneCopy == null) {
            throw new IllegalStateException("the effect buffers have not been prepared");
        }
        return sceneCopy;
    }

    /** Whether the scene copy exists at this size. */
    boolean sceneCopyMatches(int width, int height) {
        return sceneCopy != null && sceneCopy.textureWidth == width && sceneCopy.textureHeight == height;
    }

    /** The bloom buffer, or null if bloom is off. */
    @Nullable SimpleFramebuffer bloom() {
        return bloom;
    }

    /** The distortion buffer, or null if distortion is off. */
    @Nullable SimpleFramebuffer distortion() {
        return distortion;
    }

    /** The blur levels, half size first. */
    SimpleFramebuffer[] levels() {
        return levels;
    }

    /** Deletes every buffer (a shader pack turned on, effects turned off, the game closing). */
    void close() {
        sceneCopy = free(sceneCopy);
        bloom = free(bloom);
        distortion = free(distortion);
        fitLevels(1, 1, 0);
    }

    /** Whether any buffer exists. */
    boolean allocated() {
        return sceneCopy != null || bloom != null || distortion != null || levels.length > 0;
    }

    private void fitLevels(int width, int height, int count) {
        if (levels.length != count) {
            SimpleFramebuffer[] resized = new SimpleFramebuffer[count];
            for (int index = 0; index < levels.length; index++) {
                if (index < count) {
                    resized[index] = levels[index];
                } else {
                    levels[index].delete();
                }
            }
            levels = resized;
        }
        for (int index = 0; index < count; index++) {
            levels[index] = fit(levels[index], Math.max(1, width >> (index + 1)), Math.max(1, height >> (index + 1)),
                    false);
        }
    }

    /** The buffer at this size: made if missing, resized if another size. */
    private static SimpleFramebuffer fit(@Nullable SimpleFramebuffer buffer, int width, int height, boolean depth) {
        if (buffer == null) {
            SimpleFramebuffer made = new SimpleFramebuffer(width, height, depth, MinecraftClient.IS_SYSTEM_MAC);
            made.setClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            made.setTexFilter(GL11.GL_LINEAR);
            return made;
        }
        if (buffer.textureWidth != width || buffer.textureHeight != height) {
            buffer.resize(width, height, MinecraftClient.IS_SYSTEM_MAC);
            // Remaking the textures resets their filtering.
            buffer.setTexFilter(GL11.GL_LINEAR);
        }
        return buffer;
    }

    private static @Nullable SimpleFramebuffer free(@Nullable SimpleFramebuffer buffer) {
        if (buffer != null) {
            buffer.delete();
        }
        return null;
    }
}
