package com.example.bubblegun.ranger.core;

import java.util.HashSet;
import java.util.Set;

/**
 * Which targets each strike of an attack has already hit, so no strike hurts anyone twice: a pillar that lasts
 * several ticks, a streak passing through a crowd, a wave sweeping out. A strike is any number the attack picks
 * (one per pillar, per wave, per projectile). Bounded: past {@link #MAX_ENTRIES} remembered hits it refuses every
 * new one, so a broken attack cannot grow it without end.
 */
public final class HitLedger {

    /** The most hits remembered in one attack. */
    public static final int MAX_ENTRIES = 4096;

    private final Set<Long> hits = new HashSet<>();

    /** Records that {@code strike} hits target {@code entityId}; false if it already did (or the ledger is full). */
    public boolean first(int strike, int entityId) {
        if (hits.size() >= MAX_ENTRIES) {
            return false;
        }
        return hits.add(((long) strike << 32) | (entityId & 0xFFFFFFFFL));
    }

    /** Whether {@code strike} already hit target {@code entityId}. */
    public boolean hit(int strike, int entityId) {
        return hits.contains(((long) strike << 32) | (entityId & 0xFFFFFFFFL));
    }

    /** How many hits are remembered. */
    public int size() {
        return hits.size();
    }
}
