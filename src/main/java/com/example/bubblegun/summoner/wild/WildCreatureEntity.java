package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.summon.ActionAnimations;
import com.example.bubblegun.summon.AnimatedCreature;
import com.example.bubblegun.summon.SpawnAnimation;
import com.example.bubblegun.summon.SpawningCreature;
import com.example.bubblegun.visual.CreatureFx;
import com.example.bubblegun.visual.CreatureVisuals;
import com.example.bubblegun.visual.VisualConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Base of the wild bubble creatures that drop the summoner materials. It drives their animated models (attack
 * and special animations started by entity status bytes, hurt and death read from vanilla timers), plays the
 * creature's attack sound when a melee hit lands, and bursts into soap bubbles when it dies.
 */
public abstract class WildCreatureEntity extends PathAwareEntity implements AnimatedCreature, SpawningCreature {

    /** Chance per client tick that a mote drifts off the creature. */
    private static final float AMBIENT_CHANCE = 0.04f;

    /** Client only: the attack and special animations. */
    private final ActionAnimations animations = new ActionAnimations();
    /** Client only: the appearance animation. */
    private final SpawnAnimation spawnAnimation = new SpawnAnimation();
    /** Server: the creature just spawned and its appearance is still to be shown (not saved). */
    private boolean appearancePending;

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

    /**
     * A fresh spawn (natural, spawner, egg, command; not world generation) shows its appearance on its first tick.
     */
    @Override
    public EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason spawnReason,
                                 @Nullable EntityData entityData) {
        appearancePending = spawnReason != SpawnReason.CHUNK_GENERATION && spawnReason != SpawnReason.STRUCTURE;
        return super.initialize(world, difficulty, spawnReason, entityData);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            animations.tick();
            spawnAnimation.tick();
            ambience();
        } else if (appearancePending && getWorld() instanceof ServerWorld world) {
            appearancePending = false;
            world.sendEntityStatus(this, SpawnAnimation.SPAWN_STATUS);
            CreatureFx.spawn(world, this, true);
        }
    }

    /** Client: now and then a mote of what the creature is made of drifts off it (the ambient setting). */
    private void ambience() {
        if (isAlive() && !isInvisible() && VisualConfig.get().ambient() && random.nextFloat() < AMBIENT_CHANCE) {
            getWorld().addParticle(CreatureFx.material(CreatureVisuals.own(this)), getParticleX(0.6),
                    getY() + random.nextDouble() * getHeight(), getParticleZ(0.6), 0.0, 0.01, 0.0);
        }
    }

    @Override
    public void handleStatus(byte status) {
        if (status == SpawnAnimation.SPAWN_STATUS) {
            spawnAnimation.start();
        } else if (!animations.handleStatus(status)) {
            super.handleStatus(status);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        boolean hurt = super.damage(source, amount);
        if (hurt && isAlive() && getWorld() instanceof ServerWorld world) {
            CreatureFx.hurt(world, this);
        }
        return hurt;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld world) {
            CreatureFx.deathStart(world, this);
        }
    }

    @Override
    protected void updatePostDeath() {
        super.updatePostDeath();
        if (deathTime == CreatureFx.FINAL_DEATH_TICK && getWorld() instanceof ServerWorld world) {
            CreatureFx.vanish(world, this);
        }
    }

    @Override
    public float spawnScale(float tickDelta) {
        return spawnAnimation.scale(tickDelta);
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
