package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.special.SpecialAttacks;

/**
 * A weapon whose special is one of the cinematic attacks (docs/ranger/VFX.md section 6): using it starts the attack
 * ({@link SpecialAttacks}), which spends the weapon's round itself.
 */
final class CinematicSpecial implements RangerAbility {

    private final SpecialKind kind;

    CinematicSpecial(SpecialKind kind) {
        this.kind = kind;
    }

    @Override
    public boolean specialNeedsAmmo() {
        return true;
    }

    @Override
    public void special(ShotContext context) {
        SpecialAttacks.begin(context, kind, context.state().specialDraw());
    }
}
