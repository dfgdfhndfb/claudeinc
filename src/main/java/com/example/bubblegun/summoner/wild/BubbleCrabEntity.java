package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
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
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;

/**
 * The Bubble Crab: a little blue shore crab whose shell is a cluster of joined bubbles, with bubble crystals
 * growing in the biggest. It scuttles sideways along beaches and rivers and minds its own business; hit, it
 * defends itself with its claws, puffing little bubbles with every pinch, and spits small bubbles at enemies that
 * keep their distance. Drops bubble crystals.
 */
public class BubbleCrabEntity extends WildCreatureEntity {

    private static final double SHOOT_MIN_DISTANCE = 3.0;
    private static final double SHOOT_MAX_DISTANCE = 8.0;
    private static final int SHOT_INTERVAL_TICKS = 50;
    private static final float SHOT_DAMAGE = 2.0f;

    /** Age at which it may spit a bubble again (not saved). */
    private int nextShotAge;

    public BubbleCrabEntity(EntityType<? extends BubbleCrabEntity> type, World world) {
        super(type, world);
    }

    /** The crab's attributes. */
    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 12.0)
                .add(EntityAttributes.GENERIC_ARMOR, 4.0)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new MeleeAttackGoal(this, 1.25, false));
        goalSelector.add(4, new WanderAroundFarGoal(this, 0.8));
        goalSelector.add(5, new LookAtEntityGoal(this, PlayerEntity.class, 6.0f));
        goalSelector.add(6, new LookAroundGoal(this));
        targetSelector.add(1, new RevengeGoal(this).setGroupRevenge());
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        LivingEntity target = getTarget();
        if (target == null || age < nextShotAge || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        double distance = distanceTo(target);
        if (distance >= SHOOT_MIN_DISTANCE && distance <= SHOOT_MAX_DISTANCE && canSee(target)) {
            nextShotAge = age + SHOT_INTERVAL_TICKS;
            WildShots.bubble(world, this, target, SHOT_DAMAGE, 0.15);
            playAttackAnimation();
            playSound(SummonerSounds.BUBBLELING_SHOOT, 0.8f, 1.3f);
        }
    }

    @Override
    public boolean tryAttack(Entity target) {
        boolean hit = super.tryAttack(target);
        if (hit && getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ModParticles.SOAP_BUBBLE, target.getX(), target.getBodyY(0.4), target.getZ(), 8,
                    0.3, 0.2, 0.3, 0.08);
        }
        return hit;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.BUBBLE_CRAB_PINCH;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SummonerSounds.BUBBLE_CRAB_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.BUBBLE_CRAB_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.BUBBLE_CRAB_DEATH;
    }
}
