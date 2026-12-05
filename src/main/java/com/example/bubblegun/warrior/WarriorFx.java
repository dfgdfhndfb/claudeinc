package com.example.bubblegun.warrior;

import net.minecraft.entity.player.PlayerEntity;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualPalette;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Shared particle shapes for the warrior weapons' moves (rings, lines, bursts), all spawned on the server with the
 * mod's own soft glowing sprites and scaled by the effects level ({@link WarriorConfig#particles}). Each shape
 * spawns a bounded number of particles, so even the biggest moves stay cheap. The swings themselves are drawn by
 * every client from the animation (their trails follow the real blades); bigger waves of force go out as
 * {@link com.example.bubblegun.visual.CombatWaves}.
 */
public final class WarriorFx {

    private WarriorFx() {
    }

    /** A glowing spark of an RGB colour ({@code 0xRRGGBB}); {@code size} about 1 for an ordinary one. */
    public static ParticleEffect dust(int rgb, float size) {
        return BubbleParticles.MAGIC_SPARK.of(rgb, 0.5f + 0.4f * size);
    }

    /** A glowing spark in a rainbow hue 0..1. */
    public static ParticleEffect rainbow(float hue, float size) {
        return dust(VisualPalette.rainbow(hue), size);
    }

    /** Chest height of a player, where most of their moves' effects centre. */
    public static Vec3d chest(PlayerEntity player) {
        return player.getPos().add(0.0, player.getHeight() * 0.65, 0.0);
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
