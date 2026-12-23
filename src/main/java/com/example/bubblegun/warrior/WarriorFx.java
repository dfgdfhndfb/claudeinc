package com.example.bubblegun.warrior;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualPalette;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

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

    /**
     * A short-lived ground burst: real block-textured fragments kick out in a low radial fan, then fall under
     * Minecraft's ordinary particle gravity. Only client particles are created; no block or world state is changed.
     *
     * @param radius the visual spread of the burst, in blocks
     * @param force  1..3, the relative impact strength
     */
    public static void groundBurst(ServerWorld world, Vec3d center, double radius, int force, long seed) {
        int strength = Math.max(1, Math.min(3, force));
        double spread = Double.isFinite(radius) ? Math.max(0.45, Math.min(6.0, radius)) : 1.0;
        int count = WarriorConfig.get().particles(17 + strength * 8);
        if (count <= 0) {
            return;
        }
        Random random = new Random(seed);
        BlockPos centrePos = BlockPos.ofFloored(center.x, center.y - 0.03, center.z);
        BlockState fallback = terrain(world, centrePos);
        double tau = Math.PI * 2.0;
        for (int index = 0; index < count; index++) {
            double angle = tau * (index + random.nextDouble() * 0.32) / count
                    + (random.nextDouble() - 0.5) * 0.12;
            double start = spread * (0.04 + random.nextDouble() * 0.24);
            double x = center.x + Math.cos(angle) * start;
            double z = center.z + Math.sin(angle) * start;
            BlockPos sample = BlockPos.ofFloored(x, center.y - 0.03, z);
            BlockState ground = world.isChunkLoaded(sample) ? terrain(world, sample) : fallback;
            if (ground.isAir()) {
                ground = fallback;
            }
            boolean fine = random.nextFloat() < 0.28f;
            BlockStateParticleEffect fragment = new BlockStateParticleEffect(
                    fine ? ParticleTypes.FALLING_DUST : ParticleTypes.BLOCK, ground);
            double horizontal = 0.12 + random.nextDouble() * 0.14 + strength * 0.025
                    + Math.min(0.05, spread * 0.012);
            double tangent = (random.nextDouble() - 0.5) * 0.12;
            double vx = Math.cos(angle) * horizontal - Math.sin(angle) * tangent;
            double vz = Math.sin(angle) * horizontal + Math.cos(angle) * tangent;
            double vy = 0.12 + random.nextDouble() * 0.18 + strength * 0.035;
            world.spawnParticles(fragment, x, center.y + 0.025, z, 0, vx, vy, vz, 1.0);
        }
    }

    /** Finds the nearest solid, dry block under a fragment's launch point. */
    private static BlockState terrain(ServerWorld world, BlockPos position) {
        for (int depth = 0; depth < 3; depth++) {
            BlockPos sample = position.down(depth);
            if (!world.isChunkLoaded(sample)) {
                continue;
            }
            BlockState state = world.getBlockState(sample);
            if (!state.isAir() && state.getFluidState().isEmpty() && state.isSolidBlock(world, sample)) {
                return state;
            }
        }
        return Blocks.DIRT.getDefaultState();
    }

    /** A burst of particles at a point. */
    public static void burst(ServerWorld world, Vec3d at, ParticleEffect particle, int base, double spread,
                             double speed) {
        world.spawnParticles(particle, at.x, at.y, at.z, WarriorConfig.get().particles(base), spread, spread, spread,
                speed);
    }
}
