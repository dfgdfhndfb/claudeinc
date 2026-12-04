package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.MinionProjectileEntity;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The Glow Jellyfish, summoned by the Jellyfish Lantern: a small slender jellyfish that stays at its owner's
 * side, zaps enemies with electric bubbles (a shock over time) and every few seconds flares its core, making all
 * monsters around glow so they can be seen through walls.
 */
public class GlowJellyfishEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(14.0f, 1.5f, 0.28f, 25, 12.0, 9.0, 1, 0.6f, MinionRole.SUPPORT);
    private static final int FLARE_INTERVAL_TICKS = 100;
    private static final int FLARE_GLOW_TICKS = 100;
    private static final float SHOT_SPEED = 0.8f;
    /** While fighting it stays this far from its owner, towards the target. */
    private static final double GUARD_DISTANCE = 2.5;

    /** Age at which the core may flare again (not saved: a reloaded jellyfish may flare right away). */
    private int nextFlareAge;

    public GlowJellyfishEntity(EntityType<? extends GlowJellyfishEntity> type, World world) {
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
        Vec3d toward = target.getPos().subtract(owner.getPos()).multiply(1.0, 0.0, 1.0);
        Vec3d direction = toward.lengthSquared() > 1.0e-4 ? toward.normalize() : Vec3d.ZERO;
        return owner.getPos().add(direction.multiply(GUARD_DISTANCE)).add(0.0, owner.getHeight() + 0.6, 0.0);
    }

    @Override
    protected boolean inAttackRange(LivingEntity victim) {
        return squaredDistanceTo(victim) <= stats().attackRange() * stats().attackRange();
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        if (!canSee(target)) {
            return false;
        }
        MinionShots.fire(world, this, owner, target, MinionProjectileEntity.Kind.SPARK, hitDamage(owner, false),
                0.0f, SHOT_SPEED);
        if (age >= nextFlareAge) {
            nextFlareAge = age + FLARE_INTERVAL_TICKS;
            flare(world, owner);
        }
        return true;
    }

    /** The special ability: the core flares and every monster around the owner starts to glow. */
    private void flare(ServerWorld world, PlayerEntity owner) {
        for (LivingEntity monster : world.getEntitiesByClass(LivingEntity.class,
                owner.getBoundingBox().expand(detectRange()), entity -> entity instanceof Monster && entity.isAlive())) {
            monster.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, FLARE_GLOW_TICKS, 0), owner);
        }
        world.spawnParticles(ParticleTypes.GLOW, getX(), getBodyY(0.5), getZ(), 16, 0.4, 0.4, 0.4, 0.05);
        world.playSound(null, getX(), getY(), getZ(), SummonerSounds.JELLYFISH_LANTERN_SUMMON,
                SoundCategory.PLAYERS, 0.5f, 1.5f);
        playSpecialAnimation();
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.GLOW_JELLYFISH_ZAP;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.GLOW_JELLYFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.GLOW_JELLYFISH_DEATH;
    }
}
