package com.example.bubblegun.client.vfx.game;

import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.VfxCue;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * What a phase plays for and where: a projectile while it flies (or the point it was at), a muzzle, a struck
 * creature, a direction for directed effects, and how big the target is. Built once per phase played.
 *
 * @param projectile  the projectile the effects follow, or null
 * @param at          where the phase happens if nothing it follows is there any more
 * @param target      the creature struck, or null
 * @param muzzle      where the weapon's muzzle is now, or null
 * @param direction   the way the shot or the impact faces (need not be unit length; zero for none)
 * @param targetSize  the struck creature's size (its larger bounding box side, blocks; 1 when none)
 * @param power       the shot's power: draw or charge 0..1, 1 for a full charge, more for a special's variants
 * @param priority    whose it is
 */
@Environment(EnvType.CLIENT)
public record VfxSubject(@Nullable Entity projectile, Vec3d at, @Nullable Entity target,
                         @Nullable Supplier<Vec3d> muzzle, Vec3d direction, float targetSize, float power,
                         PerformanceManager.Priority priority) {

    /** A phase at a point, facing a way. */
    public static VfxSubject at(Vec3d at, Vec3d direction, float power, PerformanceManager.Priority priority) {
        return new VfxSubject(null, at, null, null, direction, 1.0f, power, priority);
    }

    /** A phase following a projectile. */
    public static VfxSubject following(Entity projectile, float power, PerformanceManager.Priority priority) {
        return new VfxSubject(projectile, projectile.getPos(), null, null, projectile.getVelocity(), 1.0f, power,
                priority);
    }

    /** Where an effect following {@code what} plays now. */
    public Vec3d position(VfxCue.Follow what) {
        return switch (what) {
            case PROJECTILE -> projectile != null && !projectile.isRemoved() ? projectile.getPos() : at;
            case MUZZLE -> muzzle != null ? muzzle.get() : at;
            case TARGET -> target != null && !target.isRemoved()
                    ? target.getPos().add(0.0, target.getHeight() * 0.5, 0.0) : at;
            case NONE -> at;
        };
    }
}
