package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.summoner.MinionProjectileEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/** Bubble shots of the wild bubble creatures. */
final class WildShots {

    private static final float SPEED = 0.8f;

    private WildShots() {
    }

    /** Fires a small bubble from the shooter's middle at the target's middle, a little off by {@code spread}. */
    static void bubble(ServerWorld world, LivingEntity shooter, LivingEntity target, float damage, double spread) {
        MinionProjectileEntity shot = new MinionProjectileEntity(world, shooter, null,
                MinionProjectileEntity.Kind.BUBBLE, damage, 0.0f);
        shot.setPosition(shooter.getX(), shooter.getBodyY(0.6), shooter.getZ());
        Vec3d aim = target.getPos().add(world.getRandom().nextGaussian() * spread, target.getHeight() * 0.55,
                world.getRandom().nextGaussian() * spread);
        shot.aimAt(aim, SPEED);
        world.spawnEntity(shot);
    }
}
