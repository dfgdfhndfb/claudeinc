package com.example.bubblegun.ranger.core;

import com.example.bubblegun.ranger.core.ProjectileTraits.CritterSpawn;

import java.util.random.RandomGenerator;

/**
 * The kinds of chaotic bubble energy the Chaotic Bubble Rifle rolls for each shot, with their weights.
 */
public enum ChaosEffect {
    /** A plain shot. */
    PLAIN(40, ProjectileTraits.NONE, 0),
    /** Two more projectiles fan out beside the shot. */
    VOLLEY(20, ProjectileTraits.NONE, 2),
    /** The shot bursts in a small blast. */
    BLAST(15, ProjectileTraits.builder().explosion(2.0f, 0.6f).build(), 0),
    /** Lightning leaps from the hit to two more creatures. */
    CHAIN(15, ProjectileTraits.builder().element(Element.ELECTRIC).chain(2, 6.0f, 0.5f).build(), 0),
    /** A tiny bubble creature hatches where the shot lands. */
    CRITTER(10, ProjectileTraits.builder().critter(new CritterSpawn(CritterKind.BEE, 1, 0)).build(), 0);

    /** Side angle of the extra projectiles of a volley, degrees. */
    public static final float VOLLEY_ANGLE = 6.0f;
    private static final ChaosEffect[] VALUES = values();
    private static final int TOTAL_WEIGHT = totalWeight();

    private final int weight;
    private final ProjectileTraits traits;
    private final int extraProjectiles;

    ChaosEffect(int weight, ProjectileTraits traits, int extraProjectiles) {
        this.weight = weight;
        this.traits = traits;
        this.extraProjectiles = extraProjectiles;
    }

    private static int totalWeight() {
        int total = 0;
        for (ChaosEffect effect : values()) {
            total += effect.weight;
        }
        return total;
    }

    /** Rolls an effect, each as likely as its weight. */
    public static ChaosEffect roll(RandomGenerator random) {
        int pick = random.nextInt(TOTAL_WEIGHT);
        for (ChaosEffect effect : VALUES) {
            pick -= effect.weight;
            if (pick < 0) {
                return effect;
            }
        }
        return PLAIN;
    }

    /** Its weight in the table. */
    public int weight() {
        return weight;
    }

    /** Its share of all rolls, 0..1. */
    public float chance() {
        return weight / (float) TOTAL_WEIGHT;
    }

    /** What it adds to the shot's projectiles. */
    public ProjectileTraits traits() {
        return traits;
    }

    /** How many extra projectiles it adds beside the shot. */
    public int extraProjectiles() {
        return extraProjectiles;
    }
}
