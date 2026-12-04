package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.ModEffects;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.SummonerEffects;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.Set;

/**
 * The Storm Jellyfish, summoned by the Storm Bubble Staff: a dark blue jellyfish full of static. Between attacks
 * it rests, then gathers charge for a moment, crackling, and releases a chain wave of electricity that leaps from
 * its target to up to three more enemies nearby, weaker with each leap, shocking everything it hits. Soaped
 * enemies conduct it better and take half again as much. Takes two minion slots.
 */
public class StormJellyfishEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(26.0f, 6.0f, 0.26f, 50, 16.0, 10.0, 2, 0.6f, MinionRole.AREA);
    private static final double HOVER_HEIGHT = 3.0;
    /** The charge-up starts this many attack-cooldown points before the wave. */
    private static final int CHARGE_TICKS = 12;
    private static final int CHAIN_LEAPS = 3;
    private static final double CHAIN_RADIUS = 5.0;
    private static final float CHAIN_FALLOFF = 0.75f;
    private static final float SOAKED_BONUS = 1.5f;
    private static final int SHOCK_TICKS = 60;
    private static final int ARC_POINTS_PER_BLOCK = 5;
    private static final double ARC_JITTER = 0.18;

    private boolean charging;

    public StormJellyfishEntity(EntityType<? extends StormJellyfishEntity> type, World world) {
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
        return target.getPos().add(0.0, target.getHeight() + HOVER_HEIGHT, 0.0);
    }

    @Override
    protected boolean inAttackRange(LivingEntity victim) {
        return squaredDistanceTo(victim) <= stats().attackRange() * stats().attackRange();
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        LivingEntity target = getCombatTarget();
        if (target == null) {
            charging = false;
        }
        if (getWorld() instanceof ServerWorld world && target != null && !charging
                && attackCooldownLeft() <= CHARGE_TICKS && inAttackRange(target)) {
            charging = true;
            playSpecialAnimation();
            world.playSound(null, getX(), getY(), getZ(), SummonerSounds.STORM_JELLYFISH_CHARGE,
                    SoundCategory.PLAYERS, 0.7f, 1.0f);
        }
        if (charging && getWorld() instanceof ServerWorld world && age % 3 == 0) {
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getBodyY(0.5), getZ(), 3,
                    0.4, 0.4, 0.4, 0.05);
        }
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        if (!canSee(target)) {
            return false;
        }
        charging = false;
        Set<LivingEntity> struck = new HashSet<>();
        LivingEntity current = target;
        Vec3d from = new Vec3d(getX(), getBodyY(0.2), getZ());
        float damage = hitDamage(owner, true);
        for (int leap = 0; leap <= CHAIN_LEAPS && current != null; leap++) {
            Vec3d to = new Vec3d(current.getX(), current.getBodyY(0.5), current.getZ());
            arc(world, from, to);
            strike(world, owner, current, damage);
            struck.add(current);
            from = to;
            damage *= CHAIN_FALLOFF;
            current = enemiesAround(owner, current.getPos(), CHAIN_RADIUS).stream()
                    .filter(enemy -> !struck.contains(enemy)).findFirst().orElse(null);
        }
        return true;
    }

    private void strike(ServerWorld world, PlayerEntity owner, LivingEntity victim, float damage) {
        float amount = victim.hasStatusEffect(ModEffects.SOAKED) ? damage * SOAKED_BONUS : damage;
        hurt(world, owner, victim, amount);
        victim.addStatusEffect(new StatusEffectInstance(SummonerEffects.SHOCKED, SHOCK_TICKS, 0), owner);
    }

    /** A crooked line of sparks from one point to another. */
    private void arc(ServerWorld world, Vec3d from, Vec3d to) {
        Vec3d step = to.subtract(from);
        int points = Math.max(2, MathHelper.ceil(step.length() * ARC_POINTS_PER_BLOCK));
        for (int i = 0; i <= points; i++) {
            Vec3d at = from.add(step.multiply(i / (double) points));
            double jitter = i == 0 || i == points ? 0.0 : ARC_JITTER;
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, at.x + random.nextGaussian() * jitter,
                    at.y + random.nextGaussian() * jitter, at.z + random.nextGaussian() * jitter, 1,
                    0.0, 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.STORM_JELLYFISH_WAVE;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.STORM_JELLYFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.STORM_JELLYFISH_DEATH;
    }
}
