package com.example.bubblegun.ranger.core;

import java.util.List;

/**
 * The Bubble Revolver's six chambers: loaded with basic rounds, each chamber blows its own kind of bubble, in turn
 * as the cylinder rotates: plain, bouncing, sticky, explosive, frost, electric.
 */
public final class RevolverChambers {

    /** How many chambers the cylinder has. */
    public static final int CHAMBERS = 6;

    private static final List<ProjectileTraits> TRAITS = List.of(
            ProjectileTraits.NONE,
            ProjectileTraits.builder().bounces(2).build(),
            ProjectileTraits.builder().sticky(20).explosion(1.5f, 0.7f).build(),
            ProjectileTraits.builder().explosion(1.5f, 0.5f).build(),
            ProjectileTraits.builder().element(Element.FROST).build(),
            ProjectileTraits.builder().element(Element.ELECTRIC).chain(1, 5.0f, 0.4f).build());

    private RevolverChambers() {
    }

    /** The chamber shot number {@code shot} comes from, 0..5 (any shot number, negative ones included). */
    public static int chamber(int shot) {
        return Math.floorMod(shot, CHAMBERS);
    }

    /** What the bubble of a chamber does (any index is taken round the cylinder). */
    public static ProjectileTraits traits(int chamber) {
        return TRAITS.get(Math.floorMod(chamber, CHAMBERS));
    }
}
