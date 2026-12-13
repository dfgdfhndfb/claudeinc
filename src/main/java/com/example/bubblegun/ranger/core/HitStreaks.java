package com.example.bubblegun.ranger.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Counts hits in a row on each target (Frostline's growing chill, Emberstorm's every sixth hit, the Serpent rifle's
 * venom stacks). A streak ends when its target goes unhit for {@code windowTicks}; ended streaks are dropped by
 * {@link #prune(long)}, and the number of targets tracked is capped, so the map never grows without end.
 *
 * @param <K> how targets are told apart (entity UUIDs on the server)
 */
public final class HitStreaks<K> {

    /** Most targets tracked at once; past this the streak idle the longest is dropped. */
    public static final int MAX_TARGETS = 64;

    private final int windowTicks;
    private final Map<K, Streak> streaks = new HashMap<>();

    private static final class Streak {
        int count;
        long lastTick;
    }

    /** @param windowTicks a streak ends after this long without a hit (at least 1) */
    public HitStreaks(int windowTicks) {
        this.windowTicks = Math.max(1, windowTicks);
    }

    /**
     * Counts a hit on {@code target} at {@code now}.
     *
     * @return the hits in the streak, this one included (1 for a new streak)
     */
    public int hit(K target, long now) {
        Streak streak = streaks.get(target);
        if (streak == null || now - streak.lastTick > windowTicks) {
            if (streak == null && streaks.size() >= MAX_TARGETS) {
                prune(now);
                if (streaks.size() >= MAX_TARGETS) {
                    dropOldest();
                }
            }
            streak = new Streak();
            streaks.put(target, streak);
        }
        streak.count = streak.count == Integer.MAX_VALUE ? Integer.MAX_VALUE : streak.count + 1;
        streak.lastTick = now;
        return streak.count;
    }

    /** The hits in {@code target}'s running streak at {@code now}; 0 if it has none. */
    public int count(K target, long now) {
        Streak streak = streaks.get(target);
        return streak == null || now - streak.lastTick > windowTicks ? 0 : streak.count;
    }

    /** Drops every streak that has ended by {@code now}. */
    public void prune(long now) {
        streaks.values().removeIf(streak -> now - streak.lastTick > windowTicks);
    }

    /** Forgets everything. */
    public void clear() {
        streaks.clear();
    }

    /** How many targets are tracked. */
    public int size() {
        return streaks.size();
    }

    private void dropOldest() {
        K oldest = null;
        long oldestTick = Long.MAX_VALUE;
        for (Map.Entry<K, Streak> entry : streaks.entrySet()) {
            if (entry.getValue().lastTick < oldestTick) {
                oldestTick = entry.getValue().lastTick;
                oldest = entry.getKey();
            }
        }
        if (oldest != null) {
            streaks.remove(oldest);
        }
    }
}
