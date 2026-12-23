package com.example.bubblegun.ultimate.core;

/**
 * What sort of foe a hand takes hold of, which decides how long it may be held and how far the hands may move it:
 * no one is ever held without end, players are held briefly and moved half as far, bosses are held even more briefly
 * and not moved at all (they shake the hand off).
 */
public enum GraspTarget {

    /** Any other creature: held for the whole grasp, moved fully. */
    CREATURE(1.0),
    /** A player the caster may fight: held at most {@code hands.playerHoldSeconds}, moved half as far. */
    PLAYER(0.5),
    /** A boss: held at most {@code hands.bossHoldSeconds}, never moved. */
    BOSS(0.0);

    private final double effect;

    GraspTarget(double effect) {
        this.effect = effect;
    }

    /** How far the hands move it (lifts, throws, tosses), as a share of how far they move a common creature. */
    public double effect() {
        return effect;
    }
}
