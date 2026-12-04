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
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;

/**
 * The Abyssal Angler, hatched from the Abyssal Bubble Egg: a deep-sea hunter that swims through the air and
 * bites hard. Wounded prey (half health or less) takes much more from its bites, every bite heals it a little,
 * and every few seconds its lure flares and marks its prey: slowed and glowing, so it cannot get away. Takes two
 * minion slots.
 */
public class AbyssalAnglerEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(36.0f, 12.0f, 0.36f, 35, 16.0, 0.6, 2, 0.8f, MinionRole.MELEE);
    /** Prey at or under this share of its health is wounded. */
    private static final float WOUNDED_SHARE = 0.5f;
    private static final float WOUNDED_BONUS = 1.6f;
    /** Share of the bite's damage the angler heals. */
    private static final float LIFESTEAL = 0.3f;
    private static final int MARK_INTERVAL_TICKS = 140;
    private static final int MARK_TICKS = 60;

    /** Age at which it may mark its prey again (not saved). */
    private int nextMarkAge;

    public AbyssalAnglerEntity(EntityType<? extends AbyssalAnglerEntity> type, World world) {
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
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        float damage = hitDamage(owner, false);
        if (target.getHealth() <= target.getMaxHealth() * WOUNDED_SHARE) {
            damage *= WOUNDED_BONUS;
        }
        if (!hurt(world, owner, target, damage)) {
            return false;
        }
        heal(damage * LIFESTEAL);
        world.spawnParticles(ParticleTypes.BUBBLE_POP, target.getX(), target.getBodyY(0.6), target.getZ(), 10,
                0.3, 0.3, 0.3, 0.05);
        world.spawnParticles(ParticleTypes.SQUID_INK, target.getX(), target.getBodyY(0.6), target.getZ(), 4,
                0.2, 0.2, 0.2, 0.02);
        if (age >= nextMarkAge && target.isAlive()) {
            nextMarkAge = age + MARK_INTERVAL_TICKS;
            mark(world, owner, target);
        }
        return true;
    }

    /** The special ability: the lure flares and the prey is marked, slowed and glowing. */
    private void mark(ServerWorld world, PlayerEntity owner, LivingEntity prey) {
        prey.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, MARK_TICKS, 1), owner);
        prey.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, MARK_TICKS, 0), owner);
        world.spawnParticles(ParticleTypes.GLOW, getX(), getBodyY(1.0), getZ(), 8, 0.2, 0.2, 0.2, 0.02);
        world.playSound(null, getX(), getY(), getZ(), SummonerSounds.ABYSSAL_ANGLER_HURT, SoundCategory.PLAYERS,
                0.6f, 1.6f);
        playSpecialAnimation();
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.ABYSSAL_ANGLER_BITE;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.ABYSSAL_ANGLER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.ABYSSAL_ANGLER_DEATH;
    }
}
