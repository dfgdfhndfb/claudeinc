package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.ActionAnimations;
import com.example.bubblegun.summon.AnimatedCreature;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Base of the wild bubble creatures that drop the summoner materials. It drives their animated models (attack
 * and special animations started by entity status bytes, hurt and death read from vanilla timers), plays the
 * creature's attack sound when a melee hit lands, and bursts into soap bubbles when it dies.
 */
public abstract class WildCreatureEntity extends PathAwareEntity implements AnimatedCreature {

    private static final int DEATH_BUBBLES = 18;

    /** Client only: the attack and special animations. */
    private final ActionAnimations animations = new ActionAnimations();

    protected WildCreatureEntity(EntityType<? extends WildCreatureEntity> type, World world) {
        super(type, world);
    }

    /** Sound of a landed melee hit, or {@code null} for none. */
    @Nullable
    protected SoundEvent attackSound() {
        return null;
    }

    /** Tells clients to play the attack animation. */
    protected void playAttackAnimation() {
        getWorld().sendEntityStatus(this, ActionAnimations.ATTACK_STATUS);
    }

    /** Tells clients to play the special animation. */
    protected void playSpecialAnimation() {
        getWorld().sendEntityStatus(this, ActionAnimations.SPECIAL_STATUS);
    }

    @Override
    public boolean tryAttack(Entity target) {
        boolean hit = super.tryAttack(target);
        if (hit) {
            playAttackAnimation();
            SoundEvent sound = attackSound();
            if (sound != null) {
                playSound(sound, 1.0f, 0.9f + random.nextFloat() * 0.2f);
            }
        }
        return hit;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            animations.tick();
        }
    }

    @Override
    public void handleStatus(byte status) {
        if (!animations.handleStatus(status)) {
            super.handleStatus(status);
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.5), getZ(), DEATH_BUBBLES,
                    getWidth() / 2, getHeight() / 2, getWidth() / 2, 0.1);
        }
    }

    @Override
    public float attackProgress(float tickDelta) {
        return animations.attack(tickDelta);
    }

    @Override
    public float specialProgress(float tickDelta) {
        return animations.special(tickDelta);
    }

    @Override
    public float hurtProgress(float tickDelta) {
        return ActionAnimations.hurt(hurtTime, tickDelta);
    }

    @Override
    public float deathProgress(float tickDelta) {
        return ActionAnimations.death(isDead(), deathTime, tickDelta);
    }
}
