package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.core.CritterKind;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ProjectileTraits.CritterSpawn;
import com.example.bubblegun.ranger.core.RevolverChambers;
import com.example.bubblegun.ranger.core.ShotPlan;
import com.example.bubblegun.ranger.entity.RangerCritterEntity;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Mechanics that follow the shot counter: the Bubble Revolver's chambers, the Mimic Maw's mimics and the
 * Hivebreaker's bees.
 */
final class CounterAbilities {

    /** Every this many shots the Mimic Maw spits a mimic. */
    static final int MIMIC_EVERY = 5;
    /** Every this many shots the Hivebreaker releases a bee. */
    static final int BEE_EVERY = 8;
    private static final int MIMIC_HATCH_TICKS = 2;
    private static final double BEE_LAUNCH_SPEED = 0.6;

    private CounterAbilities() {
    }

    /** Bubble Revolver: with basic rounds, each chamber blows its own bubble as the cylinder turns. */
    static final class Revolver implements RangerAbility {

        @Override
        public List<ShotPlan.Projectile> beforeShot(ShotContext context, List<ShotPlan.Projectile> projectiles) {
            if (context.ammo().isSpecial()) {
                return projectiles;
            }
            int chamber = RevolverChambers.chamber(context.shotIndex() - 1);
            return Projectiles.withTraits(projectiles, RevolverChambers.traits(chamber));
        }

        @Override
        public float gauge(AbilityState state, int shotsFired, long now) {
            return RevolverChambers.chamber(shotsFired) / (float) RevolverChambers.CHAMBERS;
        }
    }

    /** Mimic Maw: every fifth shot turns into a bubble mimic that throws itself at the nearest enemy. */
    static final class MimicMaw implements RangerAbility {

        private static final ProjectileTraits MIMIC = ProjectileTraits.builder()
                .critter(new CritterSpawn(CritterKind.MIMIC, 1, MIMIC_HATCH_TICKS)).build();

        @Override
        public List<ShotPlan.Projectile> beforeShot(ShotContext context, List<ShotPlan.Projectile> projectiles) {
            return context.shotIndex() % MIMIC_EVERY == 0 ? Projectiles.withTraits(projectiles, MIMIC) : projectiles;
        }

        @Override
        public float gauge(AbilityState state, int shotsFired, long now) {
            return (shotsFired % MIMIC_EVERY) / (float) MIMIC_EVERY;
        }
    }

    /** Hivebreaker: every eighth shot a bubble bee flies out beside the round and hunts for four seconds. */
    static final class Hivebreaker implements RangerAbility {

        @Override
        public void afterShot(ShotContext context, ShotPlan plan) {
            if (context.shotIndex() % BEE_EVERY != 0 || plan.projectiles().isEmpty()) {
                return;
            }
            Vec3d look = context.player().getRotationVec(1.0f);
            RangerCritterEntity.spawn(context.world(), context.player(), CritterKind.BEE,
                    context.player().getEyePos().add(look.multiply(0.8)), look.multiply(BEE_LAUNCH_SPEED),
                    plan.projectiles().get(0).damage(), Element.NONE, context.spec().id(), 0);
        }

        @Override
        public float gauge(AbilityState state, int shotsFired, long now) {
            return (shotsFired % BEE_EVERY) / (float) BEE_EVERY;
        }
    }
}
