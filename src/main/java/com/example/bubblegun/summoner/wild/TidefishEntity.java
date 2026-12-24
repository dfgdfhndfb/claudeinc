package com.example.bubblegun.summoner.wild;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;

/** Test creature for the mesh, texture, animation and water-FX pipeline. */
public final class TidefishEntity extends WildCreatureEntity {
    private boolean wasOnGround;
    private int wetTicks;

    public TidefishEntity(EntityType<? extends TidefishEntity> type, World world) {
        super(type, world);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 8.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.18)
                .add(EntityAttributes.GENERIC_WATER_MOVEMENT_EFFICIENCY, 1.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 12.0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(5, new WanderAroundFarGoal(this, 1.0));
        goalSelector.add(6, new LookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (isTouchingWater()) {
            setAir(getMaxAir());
            wasOnGround = false;
            return;
        }
        if (!isOnGround()) {
            wasOnGround = false;
            return;
        }
        if (!wasOnGround && getWorld() instanceof ServerWorld world) {
            wetTicks = 28;
            world.spawnParticles(ParticleTypes.SPLASH, getX(), getY() + 0.12, getZ(),
                    12, 0.2, 0.08, 0.2, 0.1);
            world.spawnParticles(ParticleTypes.BUBBLE, getX(), getY() + 0.1, getZ(),
                    6, 0.16, 0.04, 0.16, 0.025);
        }
        wasOnGround = true;
        if (getWorld().isClient()) return;
        if (wetTicks > 0) {
            wetTicks--;
            if (wetTicks % 3 == 0 && getWorld() instanceof ServerWorld world) {
                world.spawnParticles(ParticleTypes.FALLING_WATER, getX(), getY() + getHeight() * 0.65,
                        getZ(), 2, 0.18, 0.12, 0.18, 0.015);
            }
        }
        if (age % 8 == 0) {
            double side = (random.nextDouble() - 0.5) * 0.12;
            setVelocity(getVelocity().x * 0.72 + side, 0.12 + random.nextDouble() * 0.08,
                    getVelocity().z * 0.72 - side);
            setYaw(getYaw() + (random.nextFloat() - 0.5f) * 24.0f);
        }
    }

    @Override
    public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource damageSource) {
        return false;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (isTouchingWater()) {
            PlayerEntity player = getWorld().getClosestPlayer(this, 8.0);
            if (player != null && !player.isSpectator()) {
                getLookControl().lookAt(player, 20.0f, 20.0f);
            }
        }
    }
}
