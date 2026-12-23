package com.example.bubblegun.ultimate.core;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Who the abyss hands have let go and until when they may not be grabbed again, so no foe is passed from hand to
 * hand without a breath. Bounded: past {@link #MAX_ENTRIES} the expired entries are forgotten first, and if all of
 * them are still running the new one is not recorded (the foe can be grabbed again at once rather than the map
 * growing without end).
 */
public final class RegrabTimers {

    /** The most foes remembered at once. */
    public static final int MAX_ENTRIES = 512;

    private final Map<Integer, Integer> until = new HashMap<>();

    /** Whether foe {@code entityId} may be grabbed at {@code now} (ticks). */
    public boolean ready(int entityId, int now) {
        Integer free = until.get(entityId);
        return free == null || now >= free;
    }

    /**
     * Records that foe {@code entityId} was let go at {@code now}: it may not be grabbed again for {@code cooldown}
     * ticks.
     */
    public void release(int entityId, int now, int cooldown) {
        if (cooldown <= 0) {
            until.remove(entityId);
            return;
        }
        if (until.size() >= MAX_ENTRIES && !until.containsKey(entityId)) {
            prune(now);
            if (until.size() >= MAX_ENTRIES) {
                return;
            }
        }
        until.put(entityId, now + cooldown);
    }

    /** Forgets the entries that have run out by {@code now}. */
    public void prune(int now) {
        Iterator<Map.Entry<Integer, Integer>> iterator = until.entrySet().iterator();
        while (iterator.hasNext()) {
            if (now >= iterator.next().getValue()) {
                iterator.remove();
            }
        }
    }

    /** How many foes are remembered. */
    public int size() {
        return until.size();
    }
}
