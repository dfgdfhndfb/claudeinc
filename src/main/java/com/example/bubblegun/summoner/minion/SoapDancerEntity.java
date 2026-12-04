package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The Soap Dancer, summoned by the Rainbow Marionette: a slender little dancer of soap film in a pearl mask. It
 * glides in circles around its target, landing a quick series of light palm strikes and kicks; every third blow
 * slows the target. It sometimes dodges a blow with a twirl and takes no damage.
 */
public class SoapDancerEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(20.0f, 2.5f, 0.42f, 12, 14.0, 1.0, 1, 0.6f, MinionRole.MELEE);
    private static final double CIRCLE_RADIUS = 1.6;
    /** Radians it moves around its target per tick. */
    private static final double CIRCLE_SPEED = 0.12;
    private static final int SLOWING_EVERY = 3;
    private static final int SLOW_TICKS = 40;
    private static final float DODGE_CHANCE = 0.25f;

    private int blows;

    public SoapDancerEntity(EntityType<? extends SoapDancerEntity> type, World world) {
        super(type, world);
    }

    @Override
    public MinionStats stats() {
        return STATS;
    }

    @Override
    protected boolean flies() {
        return true;
    }

    @Override
    protected Vec3d combatGoal(PlayerEntity owner, LivingEntity target) {
        double angle = age * CIRCLE_SPEED + getId();
        return target.getPos().add(Math.cos(angle) * CIRCLE_RADIUS, 0.3, Math.sin(angle) * CIRCLE_RADIUS);
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        if (!hurt(world, owner, target, hitDamage(owner, false))) {
            return false;
        }
        if (++blows % SLOWING_EVERY == 0) {
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, SLOW_TICKS, 1), owner);
            world.spawnParticles(ParticleTypes.NOTE, target.getX(), target.getBodyY(1.0), target.getZ(), 3,
                    0.4, 0.2, 0.4, 0.5);
        }
        world.spawnParticles(ModParticles.SOAP_BUBBLE, target.getX(), target.getBodyY(0.6), target.getZ(), 4,
                0.2, 0.2, 0.2, 0.08);
        return true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        Entity attacker = source.getAttacker();
        if (!getWorld().isClient() && attacker != null && !isDead() && random.nextFloat() < DODGE_CHANCE
                && !isInvulnerableTo(source) && getWorld() instanceof ServerWorld world) {
            playSpecialAnimation();
            world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.5), getZ(), 10, 0.4, 0.4, 0.4, 0.1);
            world.playSound(null, getX(), getY(), getZ(), SummonerSounds.SOAP_DANCER_DODGE, SoundCategory.PLAYERS,
                    0.8f, 1.0f + random.nextFloat() * 0.2f);
            return false;
        }
        return super.damage(source, amount);
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.SOAP_DANCER_STRIKE;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.SOAP_DANCER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.SOAP_DANCER_DEATH;
    }
}
