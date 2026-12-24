package com.example.bubblegun.warrior.tide;

import org.jetbrains.annotations.Nullable;

/**
 * The moments of the Tidal Breaker's moves and abilities the server tells clients about, in a
 * {@code TidalBreakerPayload} (one message per moment, never per tick). Every message carries the player's network
 * id, a point, a direction, a {@code level}, a {@code value} and a {@code seed}; what they mean is listed with each
 * stage (unused ones are 0). The moves themselves are animated from the warrior framework's
 * {@code WarriorAnimationPayload}; these add what the animation cannot know (where a wave goes, how strong it is,
 * which variant). Ocean Pressure is read from the hammer's item component, not sent here.
 */
public enum TideStage {

    /** Charging: the whirlpool round the head grows. At the head; level: band 1..3 ({@link TideRules#chargeBand}),
     * 3 = full charge (pulsing shell); value: pressure stacks; seed: 1 if the release will be Ocean Breaker. */
    CHARGE,
    /** A light swing (combo 1..3) landed: a short water arc and a local splash. At the first foe hit; direction:
     * facing; level: combo step 1..3; value: splash radius (larger when enhanced). */
    SWING_SPLASH,
    /** The heavy overhead (combo 4) hit the ground: water rings and a wave. At the ground point; value: wave
     * radius; level: 1 if enhanced by pressure. */
    HEAVY_WAVE,
    /** An ordinary charged slam. At the ground point; value: radius; level: charge in percent. */
    CHARGED_SLAM,
    /** OCEAN BREAKER released: a crested wave rolls forward. At its start (ground); direction: its whole way
     * (facing × length); level: trail variant 1..3 (by the pressure spent); value: travel ticks; seed: width in
     * tenths of a block. */
    OCEAN_BREAKER,
    /** Ocean Breaker's end: the big bubble blast. Where it ended; value: blast radius; level: variant. */
    OCEAN_BREAKER_END,
    /** A critical blow: a vertical slam and a deep water pulse. At the foe; value: pulse radius; level: 1 if
     * enhanced (deeper, wider). */
    CRITICAL_PULSE,
    /** A landing wave (a fall of 3+ blocks with pressure): the AIR slam's landing. At the feet; value: radius;
     * level: pressure stacks. */
    LANDING_WAVE,
    /** TIDAL IMPACT begins: the hammer raised, the core spins faster, a water circle forms. At the slam point;
     * value: the ring wave's radius; level: ticks until the slam; seed: the jets' seed. */
    TIDAL_RAISE,
    /** TIDAL IMPACT's slam: the ring wave, water cracks, big bubbles rising. At the slam point; value: radius;
     * level: jets coming; seed: the jets' seed (positions from {@code OceanWave.jetOffsets}). */
    TIDAL_SLAM,
    /** A foam jet out of a water crack. Where (ground); value: radius; level: which jet. */
    TIDAL_JET,
    /** WORLD TIDEBREAKER begins: the hammer raised, the water structure gathers over the arena. At the arena's
     * centre (ground); value: the arena's radius; level: ticks until the slam; seed: the columns' seed. */
    WORLD_RAISE,
    /** WORLD TIDEBREAKER's slam: primary blow and the great ring wave. At the centre; value: radius; level: the
     * columns coming; seed: the columns' seed. */
    WORLD_SLAM,
    /** A water column bursts out of the ground. Where; value: its radius; level: which. */
    WORLD_COLUMN,
    /** A secondary blast of the chain. Where; value: its radius; level: which. */
    WORLD_BLAST,
    /** WORLD TIDEBREAKER called off before the slam (weapon put away, death, another world): the structure
     * collapses harmlessly. At the centre. */
    WORLD_CANCEL,
    /** To the caster only: World Tidebreaker's cooldown. Value: ticks left; level: its full length in ticks. */
    WORLD_COOLDOWN,
    /** Synergy: hammer impact on soap solution or puddles throws an extra jet. Where; value: radius; level: which. */
    SYNERGY_JET;

    private static final TideStage[] VALUES = values();

    /** The stage with this index, or null for an unknown one. */
    @Nullable
    public static TideStage byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }
}
