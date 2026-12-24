package com.example.bubblegun.ranger.core;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Which ammunition a weapon fires and what the ammunition switch cycles through. The player picks a kind; while
 * they have none of it left the weapon falls back to its basic round, and never spends a special charge the player
 * did not pick.
 */
public final class AmmoSelector {

    private AmmoSelector() {
    }

    /** Every kind this weapon may fire: its basic round first, then the special charges it takes. */
    public static List<AmmoKind> compatible(RangerWeaponSpec spec) {
        List<AmmoKind> kinds = new ArrayList<>();
        kinds.add(AmmoKind.base(spec.category()));
        if (spec.ammoPolicy().acceptsSpecial()) {
            for (AmmoKind kind : AmmoKind.values()) {
                if (kind.isSpecial() && kind.fits(spec)) {
                    kinds.add(kind);
                }
            }
        }
        return kinds;
    }

    /**
     * The kind the next shot uses.
     *
     * @param selected the kind the player picked, or {@code null}
     * @param count    how many of a kind the player has
     * @param infinite whether the player needs no ammunition (creative mode)
     * @return the picked kind if the weapon takes it and the player has some (or needs none), else the basic round
     *         if the player has some (or needs none), else {@code null}
     */
    @Nullable
    public static AmmoKind effective(RangerWeaponSpec spec, @Nullable AmmoKind selected, ToIntFunction<AmmoKind> count,
                                     boolean infinite) {
        if (selected != null && selected.fits(spec) && (infinite || count.applyAsInt(selected) > 0)) {
            return selected;
        }
        AmmoKind base = AmmoKind.base(spec.category());
        return infinite || count.applyAsInt(base) > 0 ? base : null;
    }

    /**
     * The kind the ammunition switch moves to after {@code current}: the next compatible kind the player has, going
     * round; {@code current} itself if the player has no other; the basic round if nothing fits.
     *
     * @param infinite whether every compatible kind counts as available (creative mode)
     */
    public static AmmoKind next(RangerWeaponSpec spec, @Nullable AmmoKind current, ToIntFunction<AmmoKind> count,
                                boolean infinite) {
        List<AmmoKind> kinds = compatible(spec);
        int start = current == null ? -1 : kinds.indexOf(current);
        for (int step = 1; step <= kinds.size(); step++) {
            AmmoKind candidate = kinds.get(Math.floorMod(start + step, kinds.size()));
            if (infinite || count.applyAsInt(candidate) > 0) {
                return candidate;
            }
        }
        return current != null && current.fits(spec) ? current : AmmoKind.base(spec.category());
    }
}
