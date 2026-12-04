package com.example.bubblegun.summon;

import java.util.Locale;

/** The battle role of a minion, shown in the summoner weapon's tooltip. */
public enum MinionRole {
    MELEE,
    RANGED,
    SUPPORT,
    CONTROL,
    AREA,
    DEFENSE;

    /** Translation key of the role's name. */
    public String translationKey() {
        return "minion_role.bubblegun." + name().toLowerCase(Locale.ROOT);
    }
}
