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
import net.minecraft.world.WorldEvents;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What happens when a bubble pops: everybody around is doused with soapy water,
 * fires go out and the splash is shown with particles and sound.
 */
public final class SoapSplash {

    private static final double DROPLET_SPEED = 0.2;
    private static final double BUBBLE_SPEED = 0.15;
    private static final double SPREAD_HORIZONTAL = 0.3;
    private static final double SPREAD_VERTICAL = 0.25;
    private static final int POP_PARTICLES = 8;
    private static final float BASE_VOLUME = 0.5f;
    private static final float VOLUME_PER_BLOCK = 0.1f;

    private SoapSplash() {
    }

    /**
     * Splashes soapy water around {@code center}.
     *
     * @param profile      strength and size of the splash
     * @param source       the bubble itself (the cause of the damage)
     * @param owner        the shooter; never affected by their own splash
     * @param directTarget the creature the bubble hit directly, if any
     */
    public static void splash(ServerWorld world, Vec3d center, BubbleProfile profile, Entity source,
                              @Nullable Entity owner, @Nullable Entity directTarget) {
        soakCreatures(world, center, profile, source, owner, directTarget);
        extinguishFires(world, center, profile.splashRadius());
        showSplash(world, center, profile);
    }

    private static void soakCreatures(ServerWorld world, Vec3d center, BubbleProfile profile, Entity source,
                                      @Nullable Entity owner, @Nullable Entity directTarget) {
        Box area = new Box(center, center).expand(profile.splashRadius());
        List<LivingEntity> victims = world.getEntitiesByClass(
                LivingEntity.class, area, entity -> entity.isAlive() && entity != owner);

        for (LivingEntity victim : victims) {
            victim.addStatusEffect(
                    new StatusEffectInstance(ModEffects.SOAKED, ModEffects.SOAK_DURATION_TICKS, 0, false, true, true),
                    owner);
            victim.extinguish();

            if (profile.splashDamage() > 0.0f) {
                victim.damage(world.getDamageSources().thrown(source, owner), profile.splashDamage());
            }
            if (profile.knockback() > 0.0) {
                // The direction points to the pop; the game pushes the victim the opposite way.
                victim.takeKnockback(profile.knockback(), center.x - victim.getX(), center.z - victim.getZ());
            }
            if (profile.levitateEveryone() || victim == directTarget) {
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

    private static void showSplash(ServerWorld world, Vec3d center, BubbleProfile profile) {
        double radius = profile.splashRadius();
        double spreadXZ = radius * SPREAD_HORIZONTAL;
        double spreadY = radius * SPREAD_VERTICAL;

        // With a positive count the client gives every particle a random velocity, so they scatter.
        world.spawnParticles(ParticleTypes.SPLASH, center.x, center.y, center.z,
                profile.splashDroplets(), spreadXZ, spreadY, spreadXZ, DROPLET_SPEED);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, center.x, center.y, center.z,
                profile.splashBubbles(), spreadXZ, spreadY, spreadXZ, BUBBLE_SPEED);
        world.spawnParticles(ParticleTypes.BUBBLE_POP, center.x, center.y, center.z,
                POP_PARTICLES, 0.15, 0.15, 0.15, 0.02);

        float volume = BASE_VOLUME + (float) radius * VOLUME_PER_BLOCK;
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.ENTITY_GENERIC_SPLASH, SoundCategory.PLAYERS, volume, 1.1f);
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, SoundCategory.PLAYERS, volume, 1.2f);
    }
}
