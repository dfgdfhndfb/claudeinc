package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.RangerCombat;
import com.example.bubblegun.ranger.core.ChaosEffect;
import com.example.bubblegun.ranger.core.DraconicEnergy;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ShotPlan;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Mechanics with a gauge or a special attack: Draconic Assault's energy, the Chaotic Bubble Rifle's chaos, and the
 * charged specials of the late-game weapons.
 */
final class PowerAbilities {

    /** How long a chaos surge lasts, ticks. */
    static final int SURGE_TICKS = 100;

    private PowerAbilities() {
    }

    /**
     * Draconic Assault: hits fill the energy gauge; once full, the special unleashes six seconds of empowered
     * fire: more damage and burning rounds.
     */
    static final class DraconicAssault implements RangerAbility {

        private static final ProjectileTraits EMPOWERED = ProjectileTraits.builder().element(Element.EMBER).build();

        @Override
        public List<ShotPlan.Projectile> beforeShot(ShotContext context, List<ShotPlan.Projectile> projectiles) {
            if (!context.state().energy().boosted()) {
                return projectiles;
            }
            List<ShotPlan.Projectile> empowered = new ArrayList<>(projectiles.size());
            for (ShotPlan.Projectile projectile : projectiles) {
                empowered.add(Projectiles.withDamage(Projectiles.withTraits(projectile, EMPOWERED),
                        DraconicEnergy.BOOST_DAMAGE));
            }
            return empowered;
        }

        @Override
        public void onHit(HitContext context) {
            context.state().energy().hit();
        }

        @Override
        public boolean canUseSpecial(AbilityState state, long now) {
            return state.energy().ready();
        }

        @Override
        public void special(ShotContext context) {
            context.state().energy().activate();
        }

        @Override
        public float gauge(AbilityState state, int shotsFired, long now) {
            return state.energy().gauge();
        }
    }

    /**
     * Chaotic Bubble Rifle: every shot rolls a kind of chaos from its table; the special starts a five-second surge
     * in which every shot rolls twice.
     */
    static final class ChaoticRifle implements RangerAbility {

        @Override
        public List<ShotPlan.Projectile> beforeShot(ShotContext context, List<ShotPlan.Projectile> projectiles) {
            RandomGenerator random = context.player().getRandom()::nextLong;
            int rolls = context.state().surging(context.now()) ? 2 : 1;
            List<ShotPlan.Projectile> result = new ArrayList<>(projectiles);
            for (int roll = 0; roll < rolls; roll++) {
                ChaosEffect effect = ChaosEffect.roll(random);
                result = Projectiles.withTraits(result, effect.traits());
                if (effect.extraProjectiles() > 0 && !projectiles.isEmpty()) {
                    ShotPlan.Projectile first = result.get(0);
                    for (int extra = 0; extra < effect.extraProjectiles(); extra++) {
                        float side = (extra % 2 == 0 ? 1.0f : -1.0f) * ChaosEffect.VOLLEY_ANGLE * (extra / 2 + 1);
                        result.add(Projectiles.turned(first, side));
                    }
                }
            }
            return result;
        }

        @Override
        public void special(ShotContext context) {
            context.state().surgeUntil(context.now() + SURGE_TICKS);
        }

        @Override
        public float gauge(AbilityState state, int shotsFired, long now) {
            return state.surgeLeft(now) / (float) SURGE_TICKS;
        }
    }

    /**
     * A special attack that fires the weapon's fully charged shot at once, with no draw or charge: a fan of
     * {@code count} of them {@code fanDegrees} wide, with {@code extra} traits and {@code speedScale} times the
     * speed.
     */
    static final class ChargedSpecial implements RangerAbility {

        private final ProjectileTraits extra;
        private final int count;
        private final float fanDegrees;
        private final float speedScale;

        ChargedSpecial(ProjectileTraits extra, int count, float fanDegrees, float speedScale) {
            this.extra = extra;
            this.count = count;
            this.fanDegrees = fanDegrees;
            this.speedScale = speedScale;
        }

        @Override
        public boolean specialNeedsAmmo() {
            return true;
        }

        @Override
        public void special(ShotContext context) {
            RangerCombat.fireSpecialShot(context, extra, count, fanDegrees, speedScale);
        }
    }
}
