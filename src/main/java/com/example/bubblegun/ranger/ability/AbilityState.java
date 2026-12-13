package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.core.DraconicEnergy;
import com.example.bubblegun.ranger.core.HitStreaks;

import java.util.UUID;

/**
 * What a weapon's mechanic remembers while one player holds it: hit streaks per target, the draconic energy gauge,
 * a running chaos surge. Owned by the player's combat state on the server and started afresh every time the weapon
 * is drawn, so nothing outlives the player or the weapon in hand.
 */
public final class AbilityState {

    /** A hit streak ends after this long without hitting its target, ticks. */
    public static final int STREAK_WINDOW_TICKS = 40;

    private final HitStreaks<UUID> streaks = new HitStreaks<>(STREAK_WINDOW_TICKS);
    private final DraconicEnergy energy = new DraconicEnergy();
    private long surgeUntil = Long.MIN_VALUE;

    /** Hits in a row per target. */
    public HitStreaks<UUID> streaks() {
        return streaks;
    }

    /** Draconic Assault's gauge. */
    public DraconicEnergy energy() {
        return energy;
    }

    /** Whether a chaos surge runs at {@code now}. */
    public boolean surging(long now) {
        return now < surgeUntil;
    }

    /** Ticks of the chaos surge left at {@code now}. */
    public long surgeLeft(long now) {
        return Math.max(0L, surgeUntil - now);
    }

    /** Starts a chaos surge lasting until {@code until}. */
    public void surgeUntil(long until) {
        this.surgeUntil = until;
    }

    /** Called every tick while the weapon is held. */
    public void tick(long now) {
        energy.tick();
        if (now % STREAK_WINDOW_TICKS == 0) {
            streaks.prune(now);
        }
    }
}
