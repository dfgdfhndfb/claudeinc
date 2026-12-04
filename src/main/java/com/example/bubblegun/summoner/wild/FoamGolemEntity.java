package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * The Foam Golem: a hulking lump of packed swamp foam that lumbers out of bogs at night. Slow and hard to push
 * around, it slams its fists down, knocking its victim back and up into the air. Drops dense foam.
 */
public class FoamGolemEntity extends WildCreatureEntity implements Monster {

    private static final double SLAM_LIFT = 0.4;
    private static final double SLAM_PUSH = 1.3;
    private static final int EXPERIENCE = 10;

    public FoamGolemEntity(EntityType<? extends FoamGolemEntity> type, World world) {
        super(type, world);
        this.experiencePoints = EXPERIENCE;
    }

    /** The golem's attributes. */
    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
                .add(EntityAttributes.GENERIC_ARMOR, 4.0)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.2)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.6)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.add(6, new WanderAroundFarGoal(this, 0.7));
        goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
        goalSelector.add(8, new LookAroundGoal(this));
        targetSelector.add(1, new RevengeGoal(this));
        targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public boolean tryAttack(Entity target) {
        boolean hit = super.tryAttack(target);
        if (hit) {
            if (target instanceof LivingEntity victim) {
                victim.takeKnockback(SLAM_PUSH, MathHelper.sin(getYaw() * MathHelper.RADIANS_PER_DEGREE),
                        -MathHelper.cos(getYaw() * MathHelper.RADIANS_PER_DEGREE));
            }
            target.addVelocity(0.0, SLAM_LIFT, 0.0);
            target.velocityModified = true;
            if (getWorld() instanceof ServerWorld world) {
                world.spawnParticles(ModParticles.SOAP_BUBBLE, target.getX(), target.getY(), target.getZ(), 16,
                        0.6, 0.1, 0.6, 0.1);
            }
        }
        return hit;
    }

    @Override
    public boolean isDisallowedInPeaceful() {
        return true;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.FOAM_GOLEM_SLAM;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SummonerSounds.FOAM_GOLEM_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.FOAM_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.FOAM_GOLEM_DEATH;
    }
}
