package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summoner.MinionProjectileEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/** Firing minion shots. */
final class MinionShots {

    private MinionShots() {
    }

    /**
     * Fires a shot from the shooter's middle at the target's middle.
     *
     * @return the shot, already in the world
     */
    static MinionProjectileEntity fire(ServerWorld world, MinionEntity shooter, PlayerEntity owner,
                                       LivingEntity target, MinionProjectileEntity.Kind kind, float damage,
                                       float splashDamage, float speed) {
        return fireFrom(world, shooter, owner, new Vec3d(shooter.getX(), shooter.getBodyY(0.5), shooter.getZ()),
                target, kind, damage, splashDamage, speed);
    }

    /**
     * Fires a shot from {@code from} at the target's middle (such as a star falling from the sky).
     *
     * @return the shot, already in the world
     */
    static MinionProjectileEntity fireFrom(ServerWorld world, MinionEntity shooter, PlayerEntity owner, Vec3d from,
                                           LivingEntity target, MinionProjectileEntity.Kind kind, float damage,
                                           float splashDamage, float speed) {
        MinionProjectileEntity shot = new MinionProjectileEntity(world, shooter, owner, kind, damage, splashDamage);
        shot.setPosition(from);
        Vec3d aim = target.getPos().add(0.0, target.getHeight() * 0.55, 0.0);
        shot.aimAt(aim, speed);
        world.spawnEntity(shot);
        return shot;
    }
}
