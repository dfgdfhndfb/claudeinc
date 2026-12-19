package com.example.bubblegun.client.fx.render;

import com.example.bubblegun.client.fx.FxEffect;

/**
 * Geometry drawn with the effects (projectile trails and the like) that is not made of particles: it is drawn in the
 * same passes as particles of its material, so glowing parts bloom and see-through parts blend like the rest.
 * Register a source once with {@link FxRenderer#addGeometry}.
 */
public interface FxGeometry {

    /** Whether there is anything to draw this frame (lets the renderer skip a frame with nothing at all). */
    boolean hasGeometry();

    /** Writes this frame's pieces; the writer keeps only those of materials its pass draws. */
    void emit(Writer writer);

    /** Receives pieces in world space. */
    interface Writer {
        /** Whether pieces of this material are drawn in the pass being written (skip work for the others). */
        boolean accepts(FxEffect.Material material);

        /** A ribbon segment from a to b, facing the camera, {@code width} wide at each end. */
        void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by, double bz,
                     float widthB, int colorB, FxEffect.Material material, float glow);

        /** A soft round glow {@code size} across, facing the camera. */
        void glow(double x, double y, double z, float size, int color, FxEffect.Material material, float glow);

        /**
         * A soap film ball {@code size} across, facing the camera, drawn like the engine's bubbles (iridescent,
         * shifting with the view and time). {@code seed} varies its shimmer.
         */
        default void bubble(double x, double y, double z, float size, int color, float seed) {
        }
    }
}
