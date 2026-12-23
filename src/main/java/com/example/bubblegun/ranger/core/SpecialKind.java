package com.example.bubblegun.ranger.core;

import java.util.Locale;
import java.util.Optional;

/**
 * The ranger's cinematic special attacks (docs/ranger/VFX.md section 6): each belongs to one late-game weapon and
 * replaces its plain "fully charged shot at once". The server runs what they do; clients stage how they look from
 * the stages the server sends ({@link SpecialStage}).
 */
public enum SpecialKind {
    /** A burning arrow, a pillar of fire falling on where it struck, and a shock wave (three variants by draw). */
    PHOENIX_FUGA("draconic_annihilator"),
    /** A core that bends space round it, draws foes in, collapses and throws them out. */
    INFINITY_BUBBLE("bubble_singularity_cannon"),
    /** A pulling and a pushing core circle the shooter, meet and become one piercing streak. */
    PURPLE_COLLAPSE("bubble_singularity_bow"),
    /** Portals open behind the shooter and loose a volley of different weapons (five modes). */
    GATE_OF_BUBBLES("sovereign_handcannon"),
    /** A crown of bubble cores gathers over the shooter and is let loose all at once. */
    BUBBLE_ARMAGEDDON("draconic_cataclysm"),
    /**
     * A sea dragon of water forms out of the opened core, swims along the aim through foes, breathes a stream of
     * water at the end of its run and bursts into huge bubbles ({@code LeviathanEntity}).
     */
    LEVIATHAN_TIDE("divine_tidebreaker");

    private static final SpecialKind[] VALUES = values();

    private final String weaponId;

    SpecialKind(String weaponId) {
        this.weaponId = weaponId;
    }

    /** The weapon whose special attack it is. */
    public String weaponId() {
        return weaponId;
    }

    /** Its id in effect and sound names ({@code phoenix_fuga}). */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The special attack of a weapon, if it has a cinematic one. */
    public static Optional<SpecialKind> forWeapon(String weaponId) {
        for (SpecialKind kind : VALUES) {
            if (kind.weaponId.equals(weaponId)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }

    /** The kind with this index, or null. */
    public static SpecialKind byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }
}
