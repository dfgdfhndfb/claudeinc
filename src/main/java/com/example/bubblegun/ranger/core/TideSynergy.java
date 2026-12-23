package com.example.bubblegun.ranger.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Where other systems may later change the Divine Tidebreaker's arrows (Living Projectiles giving them traits,
 * Bubble Fusion making them stronger) without the bow knowing them, and how far they may go: an arrow released by
 * the bow passes through every registered {@link Augment}, and whatever they make of it is capped against the
 * arrow's own traits ({@link #cap}), so no combination can multiply without end. With nothing registered the
 * arrows are exactly the bow's.
 */
public final class TideSynergy {

    /** The most augments that may be registered. */
    public static final int MAX_AUGMENTS = 4;
    /** An augmented arrow hits at most this many times as hard as the bow's own, and is at most this much bigger. */
    public static final float MAX_DAMAGE_BOOST = 1.5f;
    public static final float MAX_SCALE_BOOST = 1.5f;
    /** An augmented arrow may make at most this many more extra projectiles than the bow's own. */
    public static final int MAX_EXTRA_PROJECTILES = 8;

    /** Changes a released arrow's traits. */
    @FunctionalInterface
    public interface Augment {

        /**
         * The arrow's traits with this augment's changes (or the same traits for none).
         *
         * @param arrow  which of the bow's arrows it is
         * @param traits its traits so far
         */
        ProjectileTraits augment(TideChargeStages.Arrow arrow, ProjectileTraits traits);
    }

    private static final List<Augment> AUGMENTS = new CopyOnWriteArrayList<>();

    private TideSynergy() {
    }

    /**
     * Registers an augment (once).
     *
     * @return whether it was registered: false if it already is, is null, or {@link #MAX_AUGMENTS} are
     */
    public static boolean register(Augment augment) {
        if (augment == null || AUGMENTS.contains(augment) || AUGMENTS.size() >= MAX_AUGMENTS) {
            return false;
        }
        return AUGMENTS.add(augment);
    }

    /** Removes an augment; returns whether it was registered. */
    public static boolean unregister(Augment augment) {
        return AUGMENTS.remove(augment);
    }

    /** Whether any augment is registered. */
    public static boolean active() {
        return !AUGMENTS.isEmpty();
    }

    /** A released arrow's traits after every augment, capped against its own. */
    public static ProjectileTraits augment(TideChargeStages.Arrow arrow, ProjectileTraits traits) {
        ProjectileTraits result = traits;
        for (Augment augment : AUGMENTS) {
            ProjectileTraits next = augment.augment(arrow, result);
            if (next != null) {
                result = next;
            }
        }
        return cap(traits, result);
    }

    /**
     * {@code boosted} kept within reach of {@code base}: damage and size at most {@link #MAX_DAMAGE_BOOST} and
     * {@link #MAX_SCALE_BOOST} times the base's, and the projectiles it may come to in all at most
     * {@link #MAX_EXTRA_PROJECTILES} more than the base's (through its shot cap).
     */
    public static ProjectileTraits cap(ProjectileTraits base, ProjectileTraits boosted) {
        if (boosted == base) {
            return base;
        }
        ProjectileTraits.Builder capped = boosted.toBuilder();
        capped.damage(Math.min(boosted.damage(), base.damage() * MAX_DAMAGE_BOOST));
        capped.scale(Math.min(boosted.scale(), base.scale() * MAX_SCALE_BOOST));
        long allowed = 1L + Math.min((long) boosted.extraProjectileDemand(),
                (long) base.extraProjectileDemand() + MAX_EXTRA_PROJECTILES);
        int cap = (int) Math.min(Integer.MAX_VALUE, allowed);
        capped.shotCap(boosted.shotCap() > 0 ? Math.min(boosted.shotCap(), cap) : cap);
        return capped.build();
    }

    /** A Bubble Fusion damage multiplier kept within 1 and {@link #MAX_DAMAGE_BOOST} (1 for a broken number). */
    public static float fusionBoost(float requested) {
        if (!Float.isFinite(requested)) {
            return 1.0f;
        }
        return Math.max(1.0f, Math.min(MAX_DAMAGE_BOOST, requested));
    }
}
