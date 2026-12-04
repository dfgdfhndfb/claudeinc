package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Vector3f;

import java.util.List;

/**
 * The Rainbow Puppet, summoned by the Rainbow Marionette: a little jester marionette that holds enemies in
 * place rather than killing them. It casts rainbow strings at its target, which hurt a little and leave it slowed
 * and weakened; every few seconds it spins on its strings and tangles up to three enemies around its target so
 * tightly they can hardly move.
 */
public class RainbowPuppetEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(18.0f, 2.0f, 0.3f, 30, 14.0, 9.0, 1, 0.5f, MinionRole.CONTROL);
    private static final double KEEP_DISTANCE = 5.0;
    private static final int TETHER_TICKS = 60;
    private static final int TANGLE_INTERVAL_TICKS = 160;
    private static final double TANGLE_RADIUS = 5.0;
    private static final int TANGLE_TARGETS = 3;
    private static final int TANGLE_TICKS = 50;
    /** Slowness level of a tangle: so strong the enemy can barely move. */
    private static final int TANGLE_AMPLIFIER = 5;
    private static final int STRING_POINTS_PER_BLOCK = 4;
    private static final float STRING_PARTICLE_SIZE = 0.7f;

    /** Age at which it may tangle again (not saved). */
    private int nextTangleAge;

    public RainbowPuppetEntity(EntityType<? extends RainbowPuppetEntity> type, World world) {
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
        return standOff(target, KEEP_DISTANCE, 2.0);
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
        hurt(world, owner, target, hitDamage(owner, false));
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, TETHER_TICKS, 2), owner);
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, TETHER_TICKS, 0), owner);
        rainbowString(world, target);
        if (age >= nextTangleAge) {
            nextTangleAge = age + TANGLE_INTERVAL_TICKS;
            tangle(world, owner, target);
        }
        return true;
    }

    /** The special ability: up to three enemies around the target are tangled in place. */
    private void tangle(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        List<LivingEntity> caught = enemiesAround(owner, target.getPos(), TANGLE_RADIUS);
        for (LivingEntity enemy : caught.subList(0, Math.min(TANGLE_TARGETS, caught.size()))) {
            enemy.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, TANGLE_TICKS, TANGLE_AMPLIFIER),
                    owner);
            rainbowString(world, enemy);
        }
        playSpecialAnimation();
        world.playSound(null, getX(), getY(), getZ(), SummonerSounds.RAINBOW_PUPPET_STRING, SoundCategory.PLAYERS,
                0.8f, 0.7f);
    }

    /** A line of rainbow dust from the puppet to {@code to}, its colours running along it. */
    private void rainbowString(ServerWorld world, LivingEntity to) {
        Vec3d from = new Vec3d(getX(), getBodyY(0.5), getZ());
        Vec3d end = new Vec3d(to.getX(), to.getBodyY(0.6), to.getZ());
        Vec3d step = end.subtract(from);
        int points = Math.max(2, MathHelper.ceil(step.length() * STRING_POINTS_PER_BLOCK));
        for (int i = 0; i <= points; i++) {
            float along = i / (float) points;
            int rgb = MathHelper.hsvToRgb(MathHelper.fractionalPart(along + age * 0.02f), 0.6f, 1.0f);
            Vector3f colour = new Vector3f(((rgb >> 16) & 0xFF) / 255.0f, ((rgb >> 8) & 0xFF) / 255.0f,
                    (rgb & 0xFF) / 255.0f);
            Vec3d at = from.add(step.multiply(along));
            world.spawnParticles(new DustParticleEffect(colour, STRING_PARTICLE_SIZE), at.x, at.y, at.z, 1,
                    0.0, 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.RAINBOW_PUPPET_STRING;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.RAINBOW_PUPPET_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.RAINBOW_PUPPET_DEATH;
    }
}
