package com.example.bubblegun.entity;

import com.example.bubblegun.ModEffects;
import com.example.bubblegun.ModParticles;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.WorldEvents;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What happens when a bubble pops or a grenade explodes: everybody around is doused with soapy
 * water, fires go out and the splash is shown with particles and sound.
 */
public final class SoapSplash {

    private static final double DROPLET_SPEED = 0.2;
    private static final double BUBBLE_SPEED = 0.15;
    private static final double SPREAD_HORIZONTAL = 0.3;
    private static final double SPREAD_VERTICAL = 0.25;
    private static final int POP_PARTICLES = 8;
    private static final float BASE_VOLUME = 0.5f;
    private static final float VOLUME_PER_BLOCK = 0.1f;

    /** Fountain bubbles fly mostly upwards: the vertical part of the direction is never below this. */
    private static final double FOUNTAIN_MIN_LIFT = 0.3;
    private static final double FOUNTAIN_LIFT = 1.2;
    private static final double FOUNTAIN_MIN_SPEED = 0.25;
    private static final double FOUNTAIN_SPEED_RANGE = 0.4;

    private SoapSplash() {
    }

    /**
     * Splashes soapy water around {@code center}.
     *
     * @param profile      strength and size of the splash
     * @param source       the bubble or grenade itself (the cause of the damage)
     * @param owner        the shooter; never affected by their own splash
     * @param directTarget the creature the bubble hit directly, if any
     */
    public static void splash(ServerWorld world, Vec3d center, SplashProfile profile, Entity source,
                              @Nullable Entity owner, @Nullable Entity directTarget) {
        soakCreatures(world, center, profile, source, owner, directTarget);
        extinguishFires(world, center, profile.radius());
        showSplash(world, center, profile);
        if (profile.puddleRadius() > 0.0) {
            SoapPuddles.spread(world, center, profile.puddleRadius());
        }
        SoapPuddles.launchBlobs(world, center, profile.blobs(), owner);
    }

    /**
     * Throws a cloud of soap bubbles into the air: every bubble gets its own random direction
     * (mostly upwards) and speed, so they scatter and rise.
     *
     * @param count number of bubbles; 0 does nothing
     */
    public static void fountain(ServerWorld world, Vec3d center, int count) {
        Random random = world.getRandom();
        for (int i = 0; i < count; i++) {
            double dx = random.nextGaussian();
            double dy = Math.abs(random.nextGaussian()) * FOUNTAIN_LIFT + FOUNTAIN_MIN_LIFT;
            double dz = random.nextGaussian();
            // dy is at least FOUNTAIN_MIN_LIFT, so the length is never zero.
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double speed = FOUNTAIN_MIN_SPEED + random.nextDouble() * FOUNTAIN_SPEED_RANGE;

            // With a count of 0 the "offset" is the direction of the one particle that is spawned.
            world.spawnParticles(ModParticles.SOAP_BUBBLE, center.x, center.y, center.z,
                    0, dx / length, dy / length, dz / length, speed);
        }
    }

    private static void soakCreatures(ServerWorld world, Vec3d center, SplashProfile profile, Entity source,
                                      @Nullable Entity owner, @Nullable Entity directTarget) {
        Box area = new Box(center, center).expand(profile.radius());
        List<LivingEntity> victims = world.getEntitiesByClass(
                LivingEntity.class, area, entity -> entity.isAlive() && entity != owner);

        for (LivingEntity victim : victims) {
            victim.addStatusEffect(
                    new StatusEffectInstance(ModEffects.SOAKED, ModEffects.SOAK_DURATION_TICKS, 0, false, true, true),
                    owner);
            victim.extinguish();

            if (profile.damage() > 0.0f) {
                victim.damage(world.getDamageSources().thrown(source, owner), profile.damage());
            }
            if (profile.knockback() > 0.0) {
                // The direction points to the centre; the game pushes the victim the opposite way.
                victim.takeKnockback(profile.knockback(), center.x - victim.getX(), center.z - victim.getZ());
            }
            if (profile.levitationTicks() > 0 && (profile.levitateEveryone() || victim == directTarget)) {
                victim.addStatusEffect(
                        new StatusEffectInstance(StatusEffects.LEVITATION, profile.levitationTicks(), 0, false, false, true),
                        owner);
            }
        }
    }

    private static void extinguishFires(ServerWorld world, Vec3d center, double radius) {
        int reach = (int) Math.ceil(radius);
        double maxDistanceSquared = radius * radius;
        BlockPos origin = BlockPos.ofFloored(center);

        for (BlockPos pos : BlockPos.iterate(origin.add(-reach, -reach, -reach), origin.add(reach, reach, reach))) {
            if (pos.getSquaredDistanceFromCenter(center.x, center.y, center.z) > maxDistanceSquared) {
                continue;
            }
            if (world.getBlockState(pos).isIn(BlockTags.FIRE)) {
                BlockPos burning = pos.toImmutable();
                world.removeBlock(burning, false);
                world.syncWorldEvent(WorldEvents.FIRE_EXTINGUISHED, burning, 0);
            }
        }
    }

    private static void showSplash(ServerWorld world, Vec3d center, SplashProfile profile) {
        double radius = profile.radius();
        double spreadXZ = radius * SPREAD_HORIZONTAL;
        double spreadY = radius * SPREAD_VERTICAL;

        // With a positive count the client gives every particle a random velocity, so they scatter.
        world.spawnParticles(ParticleTypes.SPLASH, center.x, center.y, center.z,
                profile.droplets(), spreadXZ, spreadY, spreadXZ, DROPLET_SPEED);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, center.x, center.y, center.z,
                profile.bubbles(), spreadXZ, spreadY, spreadXZ, BUBBLE_SPEED);
        world.spawnParticles(ParticleTypes.BUBBLE_POP, center.x, center.y, center.z,
                POP_PARTICLES, 0.15, 0.15, 0.15, 0.02);

        float volume = BASE_VOLUME + (float) radius * VOLUME_PER_BLOCK;
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.ENTITY_GENERIC_SPLASH, SoundCategory.PLAYERS, volume, 1.1f);
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, SoundCategory.PLAYERS, volume, 1.2f);
    }
}
