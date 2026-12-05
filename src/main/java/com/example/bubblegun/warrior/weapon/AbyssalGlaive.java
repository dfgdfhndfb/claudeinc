package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Abyssal Glaive: a long polearm with a great curved blade of dark mother-of-pearl metal, a turquoise core and
 * rainbow edges. It controls space: wide sweeps, a chop, a whirl around the wielder and a long thrust, parries at
 * reach, and its special, Abyssal Crescent, sends a blade of energy flying ahead.
 *
 * <p>Unlike the Bubble Mop Spear (a quick thrusting spear that sprays soap), the glaive cuts in wide arcs and
 * fights at range with its crescent.
 */
public final class AbyssalGlaive implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.ABYSSAL_GLAIVE;

    private static final int CORE = 0x40E8D8;
    private static final int VIOLET = 0xBE96FF;
    private static final float CRESCENT_DAMAGE = 2.0f;
    private static final float CRESCENT_WIDTH = 3.0f;
    private static final float MASTER_CRESCENT = 1.35f;
    private static final float THRUST_EXTRA_REACH = 1.5f;
    private static final double THRUST_HALF_ANGLE = 12.0;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        ParticleEffect core = WarriorFx.dust(CORE, 1.0f);
        switch (move) {
            case EQUIP -> {
                Vec3d at = hit.player().getPos().add(0.0, 1.2, 0.0);
                WarriorFx.burst(world, at, ModParticles.SOAP_BUBBLE, 8, 0.4, 0.05);
                WarriorFx.ring(world, at, 0.8, core, 12, 0.02);
            }
            case COMBO_1 -> {
                strike(hit, hit.sweep(reach + 0.5, 80.0), 1.0f, 0.5);
            }
            case COMBO_2 -> {
                List<LivingEntity> chopped = hit.sweep(reach, 25.0);
                strike(hit, chopped, 1.3f, 0.3);
                if (!chopped.isEmpty()) {
                    LivingEntity first = chopped.get(0);
                    WarriorFx.ring(world, first.getPos().add(0.0, 0.1, 0.0), 0.9, ModParticles.SOAP_BUBBLE, 12,
                            0.08);
                }
            }
            case COMBO_3 -> {
                // The whirl round the wielder: a ring of light spreading out at the blade's reach.
                CombatWaves.sweep(world, WarriorFx.chest(hit.player()), reach, CORE, VIOLET, 0.7f);
                strike(hit, hit.sweep(reach, 180.0), 0.9f, 0.7);
            }
            case COMBO_4 -> {
                // The thrust drives a long wave of light ahead of the point.
                Vec3d eye = hit.player().getEyePos().add(0.0, -0.2, 0.0);
                Vec3d end = eye.add(hit.look().multiply(reach + THRUST_EXTRA_REACH));
                CombatWaves.cut(world, eye.add(hit.look().multiply(1.2)), end, CORE, VIOLET, 0.9f);
                CombatWaves.pulse(world, end, hit.look(), 0.8, CORE, VIOLET, 0.8f);
                strike(hit, hit.sweep(reach + THRUST_EXTRA_REACH, THRUST_HALF_ANGLE), 1.4f, 0.9);
            }
            case AIR -> {
                strike(hit, hit.sweep(reach, 60.0), 1.1f, 0.4);
            }
            case CHARGED -> {
                double radius = reach + power;
                CombatWaves.sweep(world, WarriorFx.chest(hit.player()), radius, CORE, VIOLET, 0.8f + 0.6f * power);
                strike(hit, hit.sweep(radius, 180.0), 1.0f + 1.4f * power, 0.8 + 0.6 * power);
            }
            case COUNTER -> {
                strike(hit, hit.sweep(reach, 60.0), 1.6f, 1.0);
            }
            case SPECIAL -> {
                boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
                float scale = master ? MASTER_CRESCENT : 1.0f;
                AbyssalCrescentEntity.launch(world, hit.player(), CRESCENT_WIDTH * scale,
                        hit.damage(CRESCENT_DAMAGE * scale), hit.sounds().hit());
                strike(hit, hit.sweep(reach, 70.0), 0.8f, 0.5);
            }
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    private static void strike(WarriorCombat.Context hit, List<LivingEntity> targets, float multiplier,
                               double knockback) {
        for (LivingEntity target : targets) {
            hit.hit(target, multiplier, knockback);
        }
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 3 != 0) {
            return;
        }
        Vec3d at = hit.player().getPos().add(0.0, 1.0, 0.0);
        WarriorFx.ring(hit.world(), at, 1.2 + charge, WarriorFx.dust(CORE, 0.6f + 0.6f * charge),
                charge >= 1.0f ? 10 : 4, 0.0);
    }
}
