package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorEffects;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Shared pieces of the heavy weapons' moves: armour piercing, stuns that only hold weaker creatures, sundered
 * armour, short dashes, and the ground under a point (for cracks).
 */
public final class HeavyMoves {

    /** Creatures with at most this much health are "weak": stuns hold them and big blows throw them. */
    public static final float WEAK_HEALTH = 40.0f;
    /** Armour points that make a creature count as fully armoured for piercing. */
    private static final float FULL_ARMOR = 20.0f;

    private HeavyMoves() {
    }

    /**
     * Damage multiplier against a creature's armour: 1 against none, up to {@code 1 + pierce} against full
     * armour, so a piercing blow makes up for (some of) what armour would take off.
     */
    public static float armorBonus(LivingEntity target, float pierce) {
        return 1.0f + pierce * Math.min(1.0f, target.getArmor() / FULL_ARMOR);
    }

    /** Hits every creature in a list, with armour piercing. Returns the creatures that were hurt. */
    public static List<LivingEntity> strike(WarriorCombat.Context hit, List<LivingEntity> targets, float multiplier,
                                            double knockback, float pierce) {
        return targets.stream()
                .filter(target -> hit.hit(target, multiplier * armorBonus(target, pierce), knockback))
                .toList();
    }

    /** Stuns a creature if it is weak enough. */
    public static void stun(LivingEntity target, PlayerEntity source, int ticks) {
        if (ticks > 0 && target.isAlive() && target.getMaxHealth() <= WEAK_HEALTH) {
            target.addStatusEffect(new StatusEffectInstance(WarriorEffects.STUNNED, ticks, 0, false, true), source);
        }
    }

    /** Cracks a creature's armour open: Sundered of a level for a while (a stronger one is kept). */
    public static void sunder(LivingEntity target, PlayerEntity source, int level, int ticks) {
        if (level > 0 && ticks > 0 && target.isAlive()) {
            target.addStatusEffect(new StatusEffectInstance(WarriorEffects.SUNDERED, ticks, level - 1), source);
        }
    }

    /** A short dash forward, where the player faces. */
    public static void dash(PlayerEntity player, double strength) {
        Vec3d facing = player.getRotationVec(1.0f).multiply(1.0, 0.0, 1.0);
        if (facing.lengthSquared() < 1.0e-6) {
            return;
        }
        player.addVelocity(facing.normalize().multiply(strength).add(0.0, 0.1, 0.0));
        player.velocityModified = true;
    }

    /** The point on the ground in front of the player, {@code distance} blocks ahead. */
    public static Vec3d groundAhead(PlayerEntity player, double distance) {
        Vec3d facing = player.getRotationVec(1.0f).multiply(1.0, 0.0, 1.0);
        Vec3d flat = facing.lengthSquared() < 1.0e-6 ? Vec3d.ZERO : facing.normalize();
        return player.getPos().add(flat.multiply(distance));
    }

    /** Dust of the block under a point, for cracks in the ground; {@code null} over air. */
    public static BlockStateParticleEffect groundDust(ServerWorld world, Vec3d at) {
        BlockPos below = BlockPos.ofFloored(at.x, at.y - 0.2, at.z);
        BlockState state = world.getBlockState(below);
        if (state.isAir()) {
            return null;
        }
        return new BlockStateParticleEffect(ParticleTypes.BLOCK, state);
    }
}
