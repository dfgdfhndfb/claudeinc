package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Dragon Slayer: a colossal two-handed sword of scarred dark iron, its rough edge chipped, blue cracks full of soap
 * energy running through it and pearly drops set into its face. Every blow is slow and crushing; it blocks even
 * heavy blows and strikes back.
 *
 * <p><b>Berserker Weight</b>: the longer the charge, the mightier the charged blow (up to 3.5 times the weapon's
 * damage, piercing armour); at a full charge the blade trembles, its cracks blaze, heavy bubbles gather and the blow
 * sends a shockwave through the ground.
 *
 * <p><b>Dragon Execution</b> (special): the sword raised high in both hands and brought down in one devastating
 * blow that pierces armour and drives a wave of energy far ahead, throwing lesser foes aside.
 */
public final class DragonSlayer implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.DRAGON_SLAYER;

    private static final int STEEL = 0x5C6274;
    private static final int CRACK = 0x5AC8FF;
    private static final float CHARGE_PIERCE = 0.8f;
    private static final float EXECUTION_PIERCE = 1.5f;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        ParticleEffect steel = WarriorFx.dust(STEEL, 1.4f);
        ParticleEffect crack = WarriorFx.dust(CRACK, 1.2f);
        switch (move) {
            case EQUIP -> {
                Vec3d at = hit.player().getPos().add(0.0, 1.0, 0.0);
                WarriorFx.burst(world, at, crack, 14, 0.5, 0.05);
                WarriorFx.burst(world, at, ModParticles.SOAP_BUBBLE, 6, 0.5, 0.02);
                hit.shake(0.3f);
            }
            case COMBO_1 -> {
                WarriorFx.arc(world, hit.player(), reach, 100.0, 10.0, steel, 22);
                HeavyMoves.strike(hit, hit.sweep(reach + 1.0, 100.0), 1.0f, 1.0, 0.0f);
            }
            case COMBO_2 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 30.0, 90.0, crack, 14);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.5, 30.0), 1.5f, 0.6, 0.2f);
                Vec3d landing = HeavyMoves.groundAhead(hit.player(), 2.5);
                HeavyMoves.strike(hit, hit.around(landing, 1.6), 0.6f, 0.5, 0.0f);
                ShockwaveEntity.start(world, hit.player(), landing, new ShockwaveEntity.Wave(
                        ShockwaveEntity.Shape.RING, 2.5, 0.0, 6, 0.0f, 0.0f, 0.0, 0.0, 0, 0, crack));
                hit.shake(0.5f);
            }
            case COMBO_3 -> {
                Vec3d front = HeavyMoves.groundAhead(hit.player(), 2.0);
                sparks(world, front);
                WarriorFx.arc(world, hit.player(), reach, 120.0, -20.0, steel, 22);
                for (LivingEntity target : HeavyMoves.strike(hit, hit.sweep(reach + 1.0, 120.0), 1.1f, 0.4,
                        0.0f)) {
                    target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 1), hit.player());
                }
            }
            case AIR -> {
                Vec3d landing = HeavyMoves.groundAhead(hit.player(), 1.5);
                HeavyMoves.strike(hit, hit.around(landing, 2.5), 1.3f, 0.8, 0.2f);
                ShockwaveEntity.start(world, hit.player(), landing, new ShockwaveEntity.Wave(
                        ShockwaveEntity.Shape.RING, 3.0, 0.0, 7, 0.0f, 0.0f, 0.0, 0.0, 0, 0, crack));
                hit.shake(0.6f);
            }
            case CHARGED -> berserkerWeight(hit, power, steel, crack);
            case COUNTER -> {
                WarriorFx.arc(world, hit.player(), reach, 70.0, 40.0, crack, 18);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.5, 70.0), 1.8f, 1.2, 0.3f);
            }
            case SPECIAL -> execution(hit, crack);
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** Berserker Weight: the charged blow, mightier the longer it was charged. */
    private static void berserkerWeight(WarriorCombat.Context hit, float power, ParticleEffect steel,
                                        ParticleEffect crack) {
        ServerWorld world = hit.world();
        double reach = hit.reach() + 1.0 + power;
        double width = 40.0 + 60.0 * power;
        WarriorFx.arc(hit.world(), hit.player(), reach * 0.8, width, 70.0, steel, 18 + Math.round(18 * power));
        HeavyMoves.strike(hit, hit.sweep(reach, width), 1.2f + 2.3f * power, 0.8 + 0.8 * power,
                CHARGE_PIERCE * power);
        if (power >= 1.0f) {
            Vec3d landing = HeavyMoves.groundAhead(hit.player(), 2.5);
            ShockwaveEntity.start(world, hit.player(), landing, new ShockwaveEntity.Wave(
                    ShockwaveEntity.Shape.RING, 5.0, 0.0, 10, hit.damage(0.8f), 0.3f, 0.9, 0.35, 0, 0, crack));
            WarriorFx.burst(world, landing.add(0.0, 0.5, 0.0), ParticleTypes.EXPLOSION, 2, 0.4, 0.0);
        }
        hit.shake(0.5f + 0.6f * power);
    }

    /** Dragon Execution: one devastating overhead blow and a wave of energy far ahead. */
    private static void execution(WarriorCombat.Context hit, ParticleEffect crack) {
        ServerWorld world = hit.world();
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        Vec3d landing = HeavyMoves.groundAhead(hit.player(), 2.0);
        for (LivingEntity target : HeavyMoves.strike(hit, hit.sweep(hit.reach() + 1.0, 40.0), 3.5f, 1.5,
                EXECUTION_PIERCE)) {
            if (target.getMaxHealth() <= HeavyMoves.WEAK_HEALTH * 1.5f) {
                target.addVelocity(0.0, 0.5, 0.0);
                target.velocityModified = true;
            }
        }
        ShockwaveEntity.start(world, hit.player(), landing, new ShockwaveEntity.Wave(
                ShockwaveEntity.Shape.LINE, master ? 14.0 : 10.0, master ? 3.5 : 2.5, 12,
                hit.damage(master ? 2.6f : 2.0f), EXECUTION_PIERCE, 1.4, 0.45, 0, 0, crack));
        ShockwaveEntity.start(world, hit.player(), landing, new ShockwaveEntity.Wave(
                ShockwaveEntity.Shape.RING, 3.5, 0.0, 8, 0.0f, 0.0f, 0.0, 0.0, 0, 0, crack));
        WarriorFx.burst(world, landing.add(0.0, 0.5, 0.0), ParticleTypes.EXPLOSION_EMITTER, 1, 0.0, 0.0);
        WarriorFx.burst(world, landing.add(0.0, 0.6, 0.0), ModParticles.SOAP_BUBBLE, 30, 1.0, 0.2);
        hit.shake(1.0f);
    }

    /** Sparks and dust where the blade drags along the ground. */
    private static void sparks(ServerWorld world, Vec3d front) {
        BlockStateParticleEffect dust = HeavyMoves.groundDust(world, front);
        if (dust != null) {
            WarriorFx.burst(world, front.add(0.0, 0.1, 0.0), dust, 12, 0.6, 0.15);
        }
        WarriorFx.burst(world, front.add(0.0, 0.2, 0.0), ParticleTypes.ELECTRIC_SPARK, 10, 0.5, 0.2);
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        ServerWorld world = hit.world();
        Vec3d at = hit.player().getPos().add(0.0, 1.6, 0.0);
        if (hit.player().age % 2 == 0) {
            WarriorFx.burst(world, at, ModParticles.SOAP_BUBBLE, charge >= 1.0f ? 4 : 1, 0.5 + 0.3 * charge, 0.01);
        }
        if (charge >= 1.0f) {
            WarriorFx.burst(world, at, WarriorFx.dust(CRACK, 1.4f), 3, 0.4, 0.02);
            if (hit.player().age % 10 == 0) {
                hit.shake(0.15f);
            }
        }
    }
}
