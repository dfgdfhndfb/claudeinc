package com.example.bubblegun.client.vfx.game;

import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.VfxCue;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.function.DoubleSupplier;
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
 * @param source      who caused it (the shooter), so it can be stopped with them; or null
 * @param charge      how far the weapon is charged now (cues sized by charge grow with it), or null to use power
 */
@Environment(EnvType.CLIENT)
public record VfxSubject(@Nullable Entity projectile, Vec3d at, @Nullable Entity target,
                         @Nullable Supplier<Vec3d> muzzle, Vec3d direction, float targetSize, float power,
                         PerformanceManager.Priority priority, @Nullable Entity source,
                         @Nullable DoubleSupplier charge) {

    /** A phase at a point, facing a way. */
    public static VfxSubject at(Vec3d at, Vec3d direction, float power, PerformanceManager.Priority priority) {
        return new VfxSubject(null, at, null, null, direction, 1.0f, power, priority, null, null);
    }

    /** A phase at a shooter's muzzle, facing where they aim. */
    public static VfxSubject muzzle(Entity shooter, Supplier<Vec3d> muzzle, float power,
                                    PerformanceManager.Priority priority, @Nullable DoubleSupplier charge) {
        return new VfxSubject(null, muzzle.get(), null, muzzle, shooter.getRotationVec(1.0f), 1.0f, power, priority,
                shooter, charge);
    }

    /** How strong the shot is now: the live charge if there is one, else its power. */
    public float strength() {
        if (charge != null) {
            double now = charge.getAsDouble();
            return Double.isFinite(now) ? (float) Math.max(0.0, now) : power;
        }
        return power;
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
