package com.example.bubblegun.blower;

import com.example.bubblegun.ModParticles;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/**
 * Particles of the bubble blower, spawned on the client only (the calls are no-ops on a server world): tiny
 * bubbles escaping the blower while blowing, droplets where a released bubble tears off, and the spray of a
 * pop. Counts scale with the bubble size and stay under {@link BlowerConfig#maxPopParticles()}.
 */
public final class BubbleEffects {

    /** Chance per tick that a tiny bubble escapes the tube while blowing. */
    private static final float TUBE_BUBBLE_CHANCE = 0.3f;
    /** From this growth on, small bubbles break away from the big bubble's surface. */
    private static final double SHEDDING_FROM_GROWTH = 0.5;
    private static final float SHEDDING_CHANCE = 0.25f;
    private static final int DETACH_DROPLETS = 4;
    private static final int DETACH_BUBBLES = 5;

    private BubbleEffects() {
    }

    /** Effects of one tick of blowing: tiny bubbles out of the tube, and later bubbles shed by a big film. */
    public static void tickBlowing(PlayerEntity player, int heldTicks) {
        World world = player.getWorld();
        Random random = player.getRandom();
        double sizeMultiplier = BlowerMath.sizeMultiplier(player);
        double radius = BlowerMath.radius(heldTicks, sizeMultiplier);
        Vec3d mouth = BlowerMath.mouth(player, 1.0f);
        if (random.nextFloat() < TUBE_BUBBLE_CHANCE) {
            Vec3d side = randomDirection(random).multiply(0.02);
            world.addParticle(ModParticles.SOAP_BUBBLE, mouth.x, mouth.y, mouth.z, side.x, side.y + 0.01, side.z);
        }
        if (BlowerMath.growth(heldTicks, sizeMultiplier) >= SHEDDING_FROM_GROWTH
                && random.nextFloat() < SHEDDING_CHANCE) {
            Vec3d center = BlowerMath.bubbleCenter(player, radius, 1.0f);
            Vec3d direction = randomDirection(random);
            Vec3d at = center.add(direction.multiply(radius * 1.02));
            Vec3d velocity = direction.multiply(0.03);
            world.addParticle(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
        }
    }

    /** Droplets and tiny bubbles where the film between the ring and a released bubble snaps. */
    public static void spawnDetachSplash(BlownBubbleEntity bubble) {
        PlayerEntity owner = bubble.getOwner();
        Vec3d center = bubble.getCenter();
        Vec3d snap = owner == null ? center
                : center.add(BlowerMath.mouth(owner, 1.0f).subtract(center).normalize().multiply(bubble.getRadius()));
        World world = bubble.getWorld();
        Random random = bubble.getRandom();
        for (int i = 0; i < DETACH_DROPLETS; i++) {
            Vec3d velocity = randomDirection(random).multiply(0.05);
            world.addParticle(ParticleTypes.SPLASH, snap.x, snap.y, snap.z, velocity.x, velocity.y, velocity.z);
        }
        for (int i = 0; i < DETACH_BUBBLES; i++) {
            Vec3d velocity = randomDirection(random).multiply(0.04);
            world.addParticle(ModParticles.SOAP_BUBBLE, snap.x, snap.y, snap.z, velocity.x, velocity.y, velocity.z);
        }
    }

    /**
     * The spray of a burst: tiny bubbles flung out radially at mixed speeds (they then rise), soap droplets that
     * fall, small pop puffs on the shell, and under water a gush of real bubbles. More for bigger bubbles and
     * with the rainbow amulet, never more than the configured limit.
     */
    public static void spawnPopParticles(BlownBubbleEntity bubble) {
        World world = bubble.getWorld();
        Random random = bubble.getRandom();
        float radius = bubble.getRadius();
        Vec3d center = bubble.getCenter();
        int limit = BlowerConfig.get().maxPopParticles();
        int total = Math.min(limit, Math.round((6 + radius * 26) * (1.0f + 0.5f * bubble.getShimmer())));
        int bubbles = total * 2 / 3;
        int droplets = total / 5;
        int puffs = total - bubbles - droplets;
        double spread = 0.5 + 0.4 * radius;
        for (int i = 0; i < bubbles; i++) {
            Vec3d direction = randomDirection(random);
            Vec3d at = center.add(direction.multiply(radius * 0.9));
            Vec3d velocity = direction.multiply((0.06 + random.nextDouble() * 0.12) * spread);
            world.addParticle(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
        }
        for (int i = 0; i < droplets; i++) {
            Vec3d direction = randomDirection(random);
            Vec3d at = center.add(direction.multiply(radius));
            Vec3d velocity = direction.multiply((0.08 + random.nextDouble() * 0.1) * spread);
            world.addParticle(ParticleTypes.SPLASH, at.x, at.y, at.z, velocity.x, velocity.y + 0.05, velocity.z);
        }
        for (int i = 0; i < puffs; i++) {
            Vec3d at = center.add(randomDirection(random).multiply(radius));
            world.addParticle(ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, 0.0, 0.0, 0.0);
        }
        if (bubble.isTouchingWater()) {
            for (int i = 0; i < Math.min(limit, 8 + (int) (radius * 12)); i++) {
                Vec3d at = center.add(randomDirection(random).multiply(radius * random.nextDouble()));
                world.addParticle(ParticleTypes.BUBBLE, at.x, at.y, at.z, 0.0, 0.1, 0.0);
            }
        }
    }

    /** A uniformly random unit vector. */
    private static Vec3d randomDirection(Random random) {
        double y = random.nextDouble() * 2.0 - 1.0;
        double angle = random.nextDouble() * MathHelper.TAU;
        double ring = Math.sqrt(1.0 - y * y);
        return new Vec3d(ring * Math.cos(angle), y, ring * Math.sin(angle));
    }
}
