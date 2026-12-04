package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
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
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;

/**
 * The Bubble Crab: a little shore crab carrying a big soap bubble on its back, with bubble crystals growing in
 * it. It scuttles sideways along beaches and rivers, minds its own business, and pinches back hard when hit.
 * Drops bubble crystals.
 */
public class BubbleCrabEntity extends WildCreatureEntity {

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
