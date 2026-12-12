package com.example.bubblegun.client.fx.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

/**
 * Where the frame is: whether the world is being drawn right now (so positions in the render matrices are world
 * positions round the camera, and glow can go into the bloom buffer), as opposed to a model drawn in a menu, an
 * inventory or a hand. Set by the world render events, read by model renderers and the glow render layer.
 */
@Environment(EnvType.CLIENT)
public final class FxFrame {

    private static @Nullable FxPostProcessor post;
    private static boolean inWorld;
    private static boolean glowBound;

    private FxFrame() {
    }

    /** Hands the frame's post-processing to the glow render layer. */
    static void bind(FxPostProcessor processor) {
        post = processor;
    }

    /** The world has started drawing. */
    public static void worldStarted() {
        inWorld = true;
    }

    /** The world has finished drawing (menus, hands and the GUI follow). */
    public static void worldEnded() {
        inWorld = false;
    }

    /** Whether the world is being drawn right now. */
    public static boolean inWorld() {
        return inWorld;
    }

    /** The glow render layer's start: draw into the bloom buffer, or nowhere outside the world. */
    static void beginGlow() {
        FxPostProcessor processor = post;
        if (processor == null || !inWorld) {
            RenderSystem.colorMask(false, false, false, false);
            glowBound = false;
            return;
        }
        glowBound = processor.beginGeometryBloom();
    }

    /** The glow render layer's end. */
    static void endGlow() {
        FxPostProcessor processor = post;
        if (processor == null) {
            RenderSystem.colorMask(true, true, true, true);
            return;
        }
        processor.endGeometryBloom(glowBound);
        glowBound = false;
    }
}
