package com.example.bubblegun.ranger.core;

import java.util.Locale;

/**
 * The four families of basic ammunition. Every weapon category draws its basic rounds from one family; special
 * bubble charges ({@link AmmoKind#isSpecial()}) fit several families at once.
 */
public enum AmmoFamily {
    /** Foam arrows, for bows. */
    ARROW,
    /** Reinforced bolts, for crossbows. */
    BOLT,
    /** Standard bubble rounds, for pistols and rifles. */
    BUBBLE,
    /** Dense pearl rounds, for sniper rifles. */
    PEARL;

    /** The family a weapon category draws its basic rounds from. */
    public static AmmoFamily of(WeaponCategory category) {
        return switch (category) {
            case BOW -> ARROW;
            case CROSSBOW -> BOLT;
            case PISTOL, RIFLE -> BUBBLE;
            case SNIPER -> PEARL;
        };
    }

    /** The family's id ({@code arrow}, {@code bolt}...), for translation keys. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
