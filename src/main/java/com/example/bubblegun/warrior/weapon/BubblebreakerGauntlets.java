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
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Bubblebreaker Gauntlets: massive metal gauntlets with reinforced knuckles, plated fingers, glass bubble cores on
 * the backs of the hands and glowing lines along the forearms, one on each fist. Close and fast: left and right
 * jabs, a three-punch flurry, an uppercut that throws foes up and a two-handed hammer blow; from the air a dive
 * punch into the ground, a charged power punch that grows into a shockwave, and a guard that turns a parried blow
 * into a quick double counter.
 *
 * <p><b>Bubble Barrage</b> (special): a storm of punches from both fists, then one concentrated blow that releases
 * a soap shockwave ahead. The longer the wielder's unbroken streak of hits (the barrage's own punches count), the
 * stronger that last blow and its wave, up to a limit.
 */
public final class BubblebreakerGauntlets implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.BUBBLEBREAKER_GAUNTLETS;

    private static final int FOAM = 0x9FEFFF;
    private static final int MAGENTA = 0xE070FF;
    /** The barrage's last blow is this much stronger at the longest streak (1 + this). */
    private static final float BARRAGE_STREAK_BONUS = 1.5f;
    private static final double UPPERCUT_LIFT = 0.65;
    private static final double DIVE_SPEED = -1.1;
    private static final double DIVE_RADIUS = 2.5;
    private static final int HAMMER_STUN_TICKS = 12;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        ParticleEffect foam = WarriorFx.dust(FOAM, 1.0f);
        ParticleEffect magenta = WarriorFx.dust(MAGENTA, 1.0f);
        switch (move) {
            case EQUIP -> {
                Vec3d at = hit.player().getEyePos().add(hit.facing().multiply(0.6)).add(0.0, -0.4, 0.0);
                WarriorFx.burst(world, at, ModParticles.SOAP_BUBBLE, 10, 0.25, 0.08);
                WarriorFx.burst(world, at, magenta, 6, 0.2, 0.02);
            }
            case COMBO_1, COMBO_2 -> jab(hit, move == WarriorMove.COMBO_1 ? magenta : foam, 0.9f, 0.15);
            case COMBO_3 -> jab(hit, hit.strike() % 2 == 0 ? magenta : foam, 0.6f, 0.05);
            case COMBO_4 -> uppercut(hit, foam);
            case COMBO_5 -> hammer(hit, foam, magenta);
            case AIR -> dive(hit, foam);
            case CHARGED -> powerPunch(hit, power, foam);
            case COUNTER -> jab(hit, hit.strike() == 0 ? magenta : foam, 1.4f, 0.4);
            case SPECIAL -> barrage(hit, foam, magenta);
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** A straight punch at the nearest foe ahead; bubbles burst where it lands. */
    private static void jab(WarriorCombat.Context hit, ParticleEffect particle, float multiplier,
                            double knockback) {
        List<LivingEntity> ahead = hit.sweep(hit.reach() + 0.2, 40.0);
        Vec3d fist = hit.player().getEyePos().add(hit.look().multiply(Math.min(hit.reach(), 1.6)));
        WarriorFx.burst(hit.world(), fist, particle, 4, 0.08, 0.02);
        if (ahead.isEmpty()) {
            return;
        }
        LivingEntity target = ahead.get(0);
        if (hit.hit(target, multiplier, knockback)) {
            Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
            WarriorFx.burst(hit.world(), at, ModParticles.SOAP_BUBBLE, 5, 0.15, 0.12);
        }
    }

    /** An uppercut that throws light foes into the air. */
    private static void uppercut(WarriorCombat.Context hit, ParticleEffect foam) {
        WarriorFx.arc(hit.world(), hit.player(), hit.reach() * 0.6, 25.0, 90.0, foam, 10);
        for (LivingEntity target : hit.sweep(hit.reach() + 0.3, 45.0)) {
            if (!hit.hit(target, 1.3f, 0.1)) {
                continue;
            }
            if (target.getMaxHealth() <= HeavyMoves.WEAK_HEALTH) {
                Vec3d velocity = target.getVelocity();
                target.setVelocity(velocity.x, Math.max(velocity.y, UPPERCUT_LIFT), velocity.z);
                target.velocityModified = true;
            }
            WarriorFx.burst(hit.world(), target.getPos(), ModParticles.SOAP_BUBBLE, 6, 0.3, 0.2);
        }
    }

    /** Both fists brought down together: a heavy blow that dazes light foes and splashes foam on the ground. */
    private static void hammer(WarriorCombat.Context hit, ParticleEffect foam, ParticleEffect magenta) {
        WarriorFx.arc(hit.world(), hit.player(), hit.reach() * 0.7, 45.0, 80.0, magenta, 12);
        for (LivingEntity target : HeavyMoves.strike(hit, hit.sweep(hit.reach() + 0.5, 70.0), 1.6f, 0.7, 0.0f)) {
            HeavyMoves.stun(target, hit.player(), HAMMER_STUN_TICKS);
        }
        Vec3d ground = HeavyMoves.groundAhead(hit.player(), 1.4).add(0.0, 0.15, 0.0);
        WarriorFx.ring(hit.world(), ground, 1.0, foam, 14, 0.1);
        WarriorFx.burst(hit.world(), ground, ModParticles.SOAP_BUBBLE, 8, 0.5, 0.1);
        hit.shake(0.2f);
    }

    /** From the air: the wielder drives down into the ground, fists first, and the landing hits all around. */
    private static void dive(WarriorCombat.Context hit, ParticleEffect foam) {
        ServerPlayerEntity player = hit.player();
        Vec3d velocity = player.getVelocity();
        player.setVelocity(velocity.x * 0.3, Math.min(velocity.y, DIVE_SPEED), velocity.z * 0.3);
        player.velocityModified = true;
        player.fallDistance = 0.0f;
        Vec3d center = player.getPos();
        for (LivingEntity target : hit.around(center.add(0.0, -1.0, 0.0), DIVE_RADIUS)) {
            hit.hit(target, 1.4f, 0.6, center);
        }
        WarriorFx.ring(hit.world(), center, DIVE_RADIUS * 0.7, foam, 16, 0.12);
        hit.shake(0.3f);
    }

    /** The charged punch: the longer the charge, the harder; a full charge bursts into a short shockwave. */
    private static void powerPunch(WarriorCombat.Context hit, float power, ParticleEffect foam) {
        List<LivingEntity> ahead = hit.sweep(hit.reach() + 0.5, 30.0);
        if (!ahead.isEmpty()) {
            hit.hit(ahead.get(0), 1.2f + 2.3f * power, 0.8 + 1.6 * power);
        }
        Vec3d fist = hit.player().getEyePos().add(hit.look().multiply(1.4));
        WarriorFx.burst(hit.world(), fist, ModParticles.BIG_SOAP_BUBBLE, 2 + Math.round(4 * power), 0.2, 0.1);
        if (power >= 1.0f) {
            ShockwaveEntity.start(hit.world(), hit.player(), HeavyMoves.groundAhead(hit.player(), 1.0),
                    new ShockwaveEntity.Wave(ShockwaveEntity.Shape.LINE, 4.5, 2.0, 6, hit.damage(0.8f), 0.0f, 1.0,
                            0.2, 0, 0, foam));
            hit.shake(0.35f);
        }
    }

    /**
     * Bubble Barrage, one strike of it: a punch from alternating fists at everything close ahead, and for the last
     * strike the concentrated blow and its soap shockwave, stronger with the streak.
     */
    private static void barrage(WarriorCombat.Context hit, ParticleEffect foam, ParticleEffect magenta) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        if (!hit.lastStrike()) {
            ParticleEffect particle = hit.strike() % 2 == 0 ? magenta : foam;
            WarriorFx.arc(world, hit.player(), reach * 0.6, 20.0, hit.strike() % 2 == 0 ? -20.0 : 20.0, particle,
                    6);
            for (LivingEntity target : hit.sweep(reach + 0.4, 50.0)) {
                if (hit.hit(target, 0.45f, 0.02)) {
                    WarriorFx.burst(world, target.getPos().add(0.0, target.getHeight() * 0.6, 0.0),
                            ModParticles.SOAP_BUBBLE, 3, 0.2, 0.1);
                }
            }
            return;
        }
        float streak = Math.min(hit.streak(), WarriorCombat.STREAK_MAX) / (float) WarriorCombat.STREAK_MAX;
        float strength = 1.0f + BARRAGE_STREAK_BONUS * streak;
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        for (LivingEntity target : hit.sweep(reach + 0.6, 45.0)) {
            hit.hit(target, 1.5f * strength, 1.2 * strength);
        }
        Vec3d point = HeavyMoves.groundAhead(hit.player(), 1.0);
        double length = (master ? 7.0 : 5.0) + 3.0 * streak;
        ShockwaveEntity.start(world, hit.player(), point, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.LINE,
                length, 2.5, 8, hit.damage(0.8f * strength), 0.0f, 1.2 * strength, 0.25, 0, 0, foam));
        Vec3d fist = hit.player().getEyePos().add(hit.look().multiply(1.3));
        WarriorFx.burst(world, fist, ModParticles.BIG_SOAP_BUBBLE, 4 + Math.round(6 * streak), 0.3, 0.12);
        world.spawnParticles(ParticleTypes.FLASH, fist.x, fist.y, fist.z, 1, 0.0, 0.0, 0.0, 0.0);
        hit.sound(hit.sounds().crit(), 1.0f, 0.8f);
        hit.shake(0.3f + 0.4f * streak);
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 3 != 0) {
            return;
        }
        Vec3d at = hit.player().getEyePos().add(hit.facing().multiply(0.5)).add(0.0, -0.5, 0.0);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(MAGENTA, 0.6f + 0.6f * charge), charge >= 1.0f ? 4 : 2,
                0.25, 0.02);
        if (charge >= 1.0f) {
            WarriorFx.burst(hit.world(), at, ModParticles.SOAP_BUBBLE, 2, 0.2, 0.05);
        }
    }
}
