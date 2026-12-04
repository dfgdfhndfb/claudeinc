package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.ModParticles;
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
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The Astral Guardian, summoned by the Celestial Soap Core: a small round guardian of pearl film with a glowing
 * core, the summoner's mightiest minion. It fires heavy rainbow bolts, and every so often wraps its owner in a
 * protective bubble that soaks up a limited amount of damage (absorption hearts), with a cooldown of its own.
 * Takes three minion slots.
 */
public class AstralGuardianEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(45.0f, 11.0f, 0.3f, 30, 18.0, 14.0, 3, 1.2f, MinionRole.RANGED);
    private static final double KEEP_DISTANCE = 7.0;
    private static final float SHOT_SPEED = 1.0f;
    /** Ticks between shield bubbles. */
    public static final int SHIELD_COOLDOWN_TICKS = 600;
    private static final int SHIELD_TICKS = 300;
    /** Absorption level of the shield bubble: amplifier 1 soaks up 8 damage (4 hearts). */
    private static final int SHIELD_AMPLIFIER = 1;
    private static final int SHIELD_RING_POINTS = 28;

    /** Age at which it may shield its owner again (not saved). */
    private int nextShieldAge;

    public AstralGuardianEntity(EntityType<? extends AstralGuardianEntity> type, World world) {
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
        return standOff(target, KEEP_DISTANCE, 2.5);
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
        MinionShots.fire(world, this, owner, target, MinionProjectileEntity.Kind.RAINBOW, hitDamage(owner, false),
                0.0f, SHOT_SPEED);
        if (age >= nextShieldAge) {
            nextShieldAge = age + SHIELD_COOLDOWN_TICKS;
            shield(world, owner);
        }
        return true;
    }

    /** The special ability: a protective bubble around the owner that soaks up some damage. */
    private void shield(ServerWorld world, PlayerEntity owner) {
        owner.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, SHIELD_TICKS, SHIELD_AMPLIFIER),
                this);
        for (int i = 0; i < SHIELD_RING_POINTS; i++) {
            double angle = i * Math.PI * 2.0 / SHIELD_RING_POINTS;
            double height = (i % 4) * 0.5;
            world.spawnParticles(ModParticles.SOAP_BUBBLE, owner.getX() + Math.cos(angle) * 1.0,
                    owner.getY() + 0.2 + height, owner.getZ() + Math.sin(angle) * 1.0, 1, 0.0, 0.05, 0.0, 0.0);
        }
        world.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SummonerSounds.ASTRAL_GUARDIAN_SHIELD,
                SoundCategory.PLAYERS, 1.0f, 1.0f);
        playSpecialAnimation();
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.ASTRAL_GUARDIAN_SHOT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.ASTRAL_GUARDIAN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.ASTRAL_GUARDIAN_DEATH;
    }
}
