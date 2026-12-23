package com.example.bubblegun.ultimate.core;

import java.util.HashSet;
import java.util.Set;

/**
 * Which creatures one cast has already hurt on the current tick, so none takes full damage twice on the same tick
 * from different parts of it (the wave's crest, a jet, the foam's pressure). Remembers one tick only: moving to
 * another tick forgets the last.
 */
public final class TickHits {

    private final Set<Integer> hurt = new HashSet<>();
    private int tick = Integer.MIN_VALUE;

    /**
     * Records that creature {@code entityId} is hurt on {@code tick}; false if it already was on that tick.
     */
    public boolean first(int tick, int entityId) {
        if (tick != this.tick) {
            hurt.clear();
            this.tick = tick;
        }
        return hurt.add(entityId);
    }

    /** Whether creature {@code entityId} was already hurt on {@code tick}. */
    public boolean hurt(int tick, int entityId) {
        return tick == this.tick && hurt.contains(entityId);
    }
}
