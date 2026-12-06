package com.example.bubblegun.client.geo;

/** What an animation does when it reaches its end (Blockbench's {@code loop}). */
public enum LoopMode {
    /** Starts over. */
    LOOP,
    /** Stops: the bones go back to how they are without it. */
    ONCE,
    /** Stays on its last frame. */
    HOLD_ON_LAST_FRAME
}
