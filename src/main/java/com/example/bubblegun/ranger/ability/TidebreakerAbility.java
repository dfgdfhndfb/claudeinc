package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ShotPlan;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.TideChargeStages;
import com.example.bubblegun.ranger.core.TideSynergy;

import java.util.ArrayList;
import java.util.List;

/**
 * The Divine Tidebreaker's mechanic beyond its traits: its special is the Leviathan Tide (a cinematic special that
 * spends the full draw), and every arrow it looses passes through the registered {@link TideSynergy} augments
 * (capped) on its way out. The draw stages and arrows themselves are the weapon's spec ({@code RangerSpecs}).
 */
final class TidebreakerAbility implements RangerAbility {

    /** The least size a trait set may report, so the size ratio never divides by zero. */
    private static final float MIN_SCALE = 1.0e-3f;

    private final CinematicSpecial leviathan = new CinematicSpecial(SpecialKind.LEVIATHAN_TIDE);

    @Override
    public boolean specialNeedsAmmo() {
        return leviathan.specialNeedsAmmo();
    }

    @Override
    public void special(ShotContext context) {
        leviathan.special(context);
    }

    @Override
    public List<ShotPlan.Projectile> beforeShot(ShotContext context, List<ShotPlan.Projectile> projectiles) {
        if (!TideSynergy.active()) {
            return projectiles;
        }
        List<ShotPlan.Projectile> augmented = new ArrayList<>(projectiles.size());
        for (ShotPlan.Projectile projectile : projectiles) {
            TideChargeStages.Arrow arrow = TideChargeStages.Arrow.byVisual(projectile.visual());
            if (arrow == null) {
                augmented.add(projectile);
                continue;
            }
            ProjectileTraits own = projectile.traits();
            ProjectileTraits changed;
            try {
                changed = TideSynergy.augment(arrow, own);
            } catch (IllegalArgumentException exception) {
                // An augment built impossible traits: the arrow leaves as the bow made it, and the log says why.
                BubbleGunMod.LOGGER.warn("Bubble Gun: a tide arrow augment failed, the arrow is left as it was",
                        exception);
                augmented.add(projectile);
                continue;
            }
            // A planned projectile carries its damage and size itself (its traits' multipliers are already in):
            // what the augments changed in them is moved into the projectile.
            float damage = projectile.damage() * changed.damage() / Math.max(MIN_SCALE, own.damage());
            float scale = projectile.scale() * changed.scale() / Math.max(MIN_SCALE, own.scale());
            ProjectileTraits traits = changed.toBuilder().damage(own.damage()).scale(own.scale()).build();
            augmented.add(new ShotPlan.Projectile(projectile.yaw(), projectile.pitch(), projectile.speed(), damage,
                    projectile.gravity(), traits, projectile.visual(), scale, projectile.lifetimeTicks(),
                    projectile.barrel(), projectile.side()));
        }
        return augmented;
    }
}
