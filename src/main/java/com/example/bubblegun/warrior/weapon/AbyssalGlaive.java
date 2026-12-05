package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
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
    private static final int PEARL = 0xC8D4F0;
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
                WarriorFx.arc(world, hit.player(), reach * 0.8, 80.0, 0.0, core, 18);
                strike(hit, hit.sweep(reach + 0.5, 80.0), 1.0f, 0.5);
            }
            case COMBO_2 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.75, 35.0, 90.0, core, 14);
                List<LivingEntity> chopped = hit.sweep(reach, 25.0);
                strike(hit, chopped, 1.3f, 0.3);
                if (!chopped.isEmpty()) {
                    LivingEntity first = chopped.get(0);
                    WarriorFx.ring(world, first.getPos().add(0.0, 0.1, 0.0), 0.9, ModParticles.SOAP_BUBBLE, 12,
                            0.08);
                }
            }
            case COMBO_3 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 180.0, 0.0, core, 30);
                strike(hit, hit.sweep(reach, 180.0), 0.9f, 0.7);
            }
            case COMBO_4 -> {
                Vec3d eye = hit.player().getEyePos();
                WarriorFx.line(world, eye.add(hit.look().multiply(1.0)),
                        eye.add(hit.look().multiply(reach + THRUST_EXTRA_REACH)), core, 12);
                strike(hit, hit.sweep(reach + THRUST_EXTRA_REACH, THRUST_HALF_ANGLE), 1.4f, 0.9);
            }
            case AIR -> {
                WarriorFx.arc(world, hit.player(), reach * 0.7, 60.0, 60.0, core, 14);
                strike(hit, hit.sweep(reach, 60.0), 1.1f, 0.4);
            }
            case CHARGED -> {
                double radius = reach + power;
                WarriorFx.arc(world, hit.player(), radius * 0.85, 180.0, 0.0, core, 24 + Math.round(16 * power));
                WarriorFx.arc(world, hit.player(), radius * 0.7, 180.0, 0.0, WarriorFx.rainbow(0.5f, 1.2f), 16);
                strike(hit, hit.sweep(radius, 180.0), 1.0f + 1.4f * power, 0.8 + 0.6 * power);
            }
            case COUNTER -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 60.0, 30.0, WarriorFx.dust(PEARL, 1.2f), 16);
                strike(hit, hit.sweep(reach, 60.0), 1.6f, 1.0);
            }
            case SPECIAL -> {
                boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
                float scale = master ? MASTER_CRESCENT : 1.0f;
                AbyssalCrescentEntity.launch(world, hit.player(), CRESCENT_WIDTH * scale,
                        hit.damage(CRESCENT_DAMAGE * scale), hit.sounds().hit());
                WarriorFx.arc(world, hit.player(), reach * 0.8, 90.0, 0.0, WarriorFx.rainbow(0.45f, 1.2f), 20);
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
