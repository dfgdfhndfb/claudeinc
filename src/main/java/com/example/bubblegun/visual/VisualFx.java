package com.example.bubblegun.visual;

import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Server-side shapes of particles for every effect of the mod, with counts scaled by the visual intensity
 * ({@link VisualConfig}). Each call sends one packet per particle batch; clients then thin the mod's own particles
 * further if they asked for fewer. Purely visual.
 */
public final class VisualFx {

    private VisualFx() {
    }

    /** A burst of particles around a point, flying out at up to {@code speed}. */
    public static void burst(ServerWorld world, Vec3d at, ParticleEffect particle, int base, double spread,
                             double speed) {
        world.spawnParticles(particle, at.x, at.y, at.z, VisualConfig.get().count(base), spread, spread, spread,
                speed);
    }

    /** One particle at a point, moving with a velocity (sent as a single directed particle). */
    public static void launch(ServerWorld world, Vec3d at, ParticleEffect particle, Vec3d velocity) {
        // A count of 0 makes the offset the particle's velocity (scaled by the speed of 1).
        world.spawnParticles(particle, at.x, at.y, at.z, 0, velocity.x, velocity.y, velocity.z, 1.0);
    }

    /** A flat ring of particles around a point, each moving outwards at {@code speed}. */
    public static void ring(ServerWorld world, Vec3d center, double radius, ParticleEffect particle, int base,
                            double speed) {
        int count = VisualConfig.get().count(base);
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2.0 * i / count;
            double x = Math.cos(angle);
            double z = Math.sin(angle);
            launch(world, center.add(x * radius, 0.0, z * radius), particle, new Vec3d(x * speed, 0.0, z * speed));
        }
    }

    /** Particles spaced along a line. */
    public static void line(ServerWorld world, Vec3d from, Vec3d to, ParticleEffect particle, int base) {
        int count = VisualConfig.get().count(base);
        for (int i = 0; i <= count; i++) {
            Vec3d at = from.lerp(to, count == 0 ? 0.0 : i / (double) count);
            world.spawnParticles(particle, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /** A rising spiral of particles around a column, like magic being drawn up. */
    public static void spiral(ServerWorld world, Vec3d base, double radius, double height, ParticleEffect particle,
                              int baseCount) {
        int count = VisualConfig.get().count(baseCount);
        for (int i = 0; i < count; i++) {
            double share = count == 1 ? 0.0 : i / (double) (count - 1);
            double angle = share * Math.PI * 4.0;
            Vec3d at = base.add(Math.cos(angle) * radius, share * height, Math.sin(angle) * radius);
            launch(world, at, particle, new Vec3d(0.0, 0.02, 0.0));
        }
    }
}
