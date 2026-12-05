package com.example.bubblegun.warrior;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/**
 * Shared particle shapes for the warrior weapons' moves (arcs, rings, lines, bursts), all spawned on the server
 * and scaled by the effects level ({@link WarriorConfig#particles}). Each shape spawns a bounded number of
 * particles, so even the biggest moves stay cheap.
 */
public final class WarriorFx {

    private WarriorFx() {
    }

    /** A dust particle of an RGB colour ({@code 0xRRGGBB}). */
    public static DustParticleEffect dust(int rgb, float size) {
        return new DustParticleEffect(new Vector3f(((rgb >> 16) & 0xFF) / 255.0f, ((rgb >> 8) & 0xFF) / 255.0f,
                (rgb & 0xFF) / 255.0f), size);
    }

    /** A dust particle in a rainbow hue 0..1. */
    public static DustParticleEffect rainbow(float hue, float size) {
        return dust(MathHelper.hsvToRgb(MathHelper.fractionalPart(hue), 0.55f, 1.0f), size);
    }

    /**
     * An arc of particles in front of the player at chest height, as a blade sweeping through it.
     *
     * @param radius    distance from the player, in blocks
     * @param halfAngle half the arc's width in degrees (180 = a full circle)
     * @param tilt      tilt of the arc in degrees: 0 flat, 90 a vertical arc (an overhead chop)
     * @param base      particles at the normal effects level
     */
    public static void arc(ServerWorld world, PlayerEntity player, double radius, double halfAngle, double tilt,
                           ParticleEffect particle, int base) {
        int count = WarriorConfig.get().particles(base);
        double yaw = Math.toRadians(-player.getYaw());
        double tiltRadians = Math.toRadians(tilt);
        Vec3d center = player.getPos().add(0.0, player.getHeight() * 0.65, 0.0);
        for (int i = 0; i < count; i++) {
            double along = count == 1 ? 0.0 : i / (double) (count - 1) * 2.0 - 1.0;
            double angle = Math.toRadians(halfAngle) * along;
            double forward = Math.cos(angle) * radius;
            double side = Math.sin(angle) * radius;
            // Tilting turns the side offset into height.
            double up = side * Math.sin(tiltRadians);
            side *= Math.cos(tiltRadians);
            double x = Math.sin(yaw) * forward + Math.cos(yaw) * side;
            double z = Math.cos(yaw) * forward - Math.sin(yaw) * side;
            world.spawnParticles(particle, center.x + x, center.y + up, center.z + z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /** A flat ring of particles around a point. */
    public static void ring(ServerWorld world, Vec3d center, double radius, ParticleEffect particle, int base,
                            double speed) {
        int count = WarriorConfig.get().particles(base);
        for (int i = 0; i < count; i++) {
            double angle = i * Math.PI * 2.0 / count;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            world.spawnParticles(particle, center.x + dx * radius, center.y, center.z + dz * radius, 0,
                    dx, 0.0, dz, speed);
        }
    }

    /** A line of particles from one point to another. */
    public static void line(ServerWorld world, Vec3d from, Vec3d to, ParticleEffect particle, int base) {
        int count = WarriorConfig.get().particles(base);
        Vec3d step = to.subtract(from);
        for (int i = 0; i <= count; i++) {
            Vec3d at = from.add(step.multiply(i / (double) Math.max(1, count)));
            world.spawnParticles(particle, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /** A burst of particles at a point. */
    public static void burst(ServerWorld world, Vec3d at, ParticleEffect particle, int base, double spread,
                             double speed) {
        world.spawnParticles(particle, at.x, at.y, at.z, WarriorConfig.get().particles(base), spread, spread, spread,
                speed);
    }
}
