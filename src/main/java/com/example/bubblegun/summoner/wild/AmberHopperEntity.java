package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.PounceAtTargetGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;

/**
 * The Amber Hopper: an orange frog-like blob of fizzing amber jelly with big back legs, from deserts, badlands
 * and savannas. It hops around and pounces at its prey, every landing sending out a ring of stinging bubbles, and
 * when it dies it bursts in a cloud of sticky fizz that slows everyone close by.
 * Drops amber essence.
 */
public class AmberHopperEntity extends WildCreatureEntity implements Monster {

    private static final float POUNCE = 0.45f;
    private static final double FIZZ_RADIUS = 2.5;
    private static final int FIZZ_SLOW_TICKS = 60;
    private static final int EXPERIENCE = 5;
    private static final int HOP_INTERVAL_TICKS = 10;
    private static final int RING_POINTS = 14;
    private static final double RING_RADIUS = 1.6;
    private static final float RING_DAMAGE = 2.0f;

    /** Whether it stood on the ground last tick, to notice take-offs. */
    private boolean wasOnGround = true;

    public AmberHopperEntity(EntityType<? extends AmberHopperEntity> type, World world) {
        super(type, world);
        this.experiencePoints = EXPERIENCE;
    }

    /** The hopper's attributes. */
    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 16.0)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_JUMP_STRENGTH, 0.6);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(2, new PounceAtTargetGoal(this, POUNCE));
        goalSelector.add(3, new MeleeAttackGoal(this, 1.1, false));
        goalSelector.add(6, new WanderAroundFarGoal(this, 0.9));
        goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
        goalSelector.add(8, new LookAroundGoal(this));
        targetSelector.add(1, new RevengeGoal(this));
        targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        // It never walks: on the move it keeps hopping, and every take-off plays its stretch.
        if (isOnGround() && getNavigation().isFollowingPath() && age % HOP_INTERVAL_TICKS == 0) {
            getJumpControl().setActive();
        }
        if (wasOnGround && !isOnGround() && getVelocity().y > 0.0) {
            playSpecialAnimation();
        }
        if (!wasOnGround && isOnGround() && getWorld() instanceof ServerWorld world) {
            landingRing(world);
        }
        wasOnGround = isOnGround();
    }

    /** Landing releases a ring of fizzing bubbles that stings players right next to it. */
    private void landingRing(ServerWorld world) {
        for (int i = 0; i < RING_POINTS; i++) {
            double angle = i * Math.PI * 2.0 / RING_POINTS;
            world.spawnParticles(ModParticles.SOAP_BUBBLE, getX() + Math.cos(angle) * RING_RADIUS, getY() + 0.2,
                    getZ() + Math.sin(angle) * RING_RADIUS, 1, 0.0, 0.05, 0.0, 0.02);
        }
        for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class,
                getBoundingBox().expand(RING_RADIUS, 0.5, RING_RADIUS), player -> !player.isSpectator())) {
            player.damage(getDamageSources().mobAttack(this), RING_DAMAGE);
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ParticleTypes.FALLING_HONEY, getX(), getBodyY(0.5), getZ(), 20, 1.0, 0.4, 1.0, 0.0);
            for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class,
                    getBoundingBox().expand(FIZZ_RADIUS), player -> !player.isSpectator())) {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, FIZZ_SLOW_TICKS, 0), this);
            }
        }
    }

    @Override
    public boolean isDisallowedInPeaceful() {
        return true;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.AMBER_HOPPER_HOP;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SummonerSounds.AMBER_HOPPER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.AMBER_HOPPER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.AMBER_HOPPER_DEATH;
    }
}
