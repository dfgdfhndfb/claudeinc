package com.example.bubblegun.summon;

/**
 * A creature whose model is driven by the summoner-expansion creature motions: it tells the client how far along
 * its action animations are. Values run as {@code CreatureInput} expects them.
 */
public interface AnimatedCreature {

    /** Attack animation left, 1 right at the attack down to 0 when over. */
    float attackProgress(float tickDelta);

    /** Special animation value: for most creatures 1 at the start of the ability down to 0; some creatures use it
     * for a lasting state instead (hiding, revealed), 0 to 1. */
    float specialProgress(float tickDelta);

    /** Hurt flinch, 1 right at the hit down to 0. */
    float hurtProgress(float tickDelta);

    /** Death animation progress, 0 alive up to 1 when the body is removed. */
    float deathProgress(float tickDelta);
}
