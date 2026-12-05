package com.example.bubblegun.summon;

/** A creature that swells into being when it appears ({@link SpawnAnimation}); renderers scale it by this. */
public interface SpawningCreature {

    /** The size multiplier of the appearance, 1 once it is over. */
    float spawnScale(float tickDelta);
}
