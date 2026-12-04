package com.example.bubblegun.armor;

/**
 * Armour with big 3D parts drawn on top of the worn armour (the "decor", see
 * {@code tools/generate_armor_decor.py}): the class style picks the geometry, the set picks the texture and
 * which parts appear.
 */
public interface DecoratedArmor {

    /** Geometry file name: {@code assets/bubblegun/armor_decor/<style>.json}. */
    String decorStyle();

    /** Id of the set, naming its decor texture {@code textures/models/armor/<id>_decor.png}. */
    String decorSetId();

    /** Rank of the set within its class, 0 for the first; parts with a higher {@code min_tier} stay hidden. */
    int decorTier();
}
