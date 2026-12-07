package com.example.bubblegun.client.fx;

/**
 * Where the things effects are attached to (creatures, projectiles) are now. The game side answers from the world;
 * tests answer from a table. Effects never hold on to anything but the opaque source object, and a source that is
 * gone (despawned, unloaded, dead) simply answers {@code false}.
 */
@FunctionalInterface
public interface FxSources {

    /** Index of the x position (the source's feet) in the state array. */
    int X = 0;
    /** Index of the y position. */
    int Y = 1;
    /** Index of the z position. */
    int Z = 2;
    /** Index of the x velocity, blocks per second. */
    int VELOCITY_X = 3;
    /** Index of the y velocity. */
    int VELOCITY_Y = 4;
    /** Index of the z velocity. */
    int VELOCITY_Z = 5;
    /** Index of half the source's width, blocks. */
    int HALF_WIDTH = 6;
    /** Index of the source's height, blocks. */
    int HEIGHT = 7;
    /** Length of the state array. */
    int SIZE = 8;

    /** Knows no sources: everything attached is taken as gone. */
    FxSources NONE = (source, state) -> false;

    /**
     * Fills {@code state} ({@link #SIZE} long, indexed by the constants above) with the source's state.
     *
     * @return whether the source still exists; when not, {@code state} is left as it was
     */
    boolean locate(Object source, float[] state);
}
