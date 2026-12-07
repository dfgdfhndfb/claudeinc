package com.example.bubblegun.client.fx;

/** Which blocks particles bounce off. */
@FunctionalInterface
public interface FxCollider {

    /** Nothing is solid. */
    FxCollider NONE = (x, y, z) -> false;

    /** Whether the block at these block coordinates stops particles. */
    boolean solid(int x, int y, int z);
}
