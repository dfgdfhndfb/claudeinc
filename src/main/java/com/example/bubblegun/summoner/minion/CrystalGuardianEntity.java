package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.MinionProjectileEntity;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The Crystal Guardian, summoned by the Crystal Soap Orb: a slow floating crystal golem that hangs back and fires
 * heavy energy bubbles, hitting hard and splashing everything around the hit. Takes two minion slots.
 */
public class CrystalGuardianEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(40.0f, 9.0f, 0.16f, 50, 16.0, 12.0, 2, 1.0f, MinionRole.RANGED);
    private static final double KEEP_DISTANCE = 7.0;
    private static final float SHOT_SPEED = 0.6f;
    private static final float SPLASH_SHARE = 0.45f;

    public CrystalGuardianEntity(EntityType<? extends CrystalGuardianEntity> type, World world) {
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
        float damage = hitDamage(owner, false);
        MinionShots.fire(world, this, owner, target, MinionProjectileEntity.Kind.CRYSTAL, damage,
                hitDamage(owner, true) * SPLASH_SHARE, SHOT_SPEED);
        return true;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.CRYSTAL_GUARDIAN_BLAST;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.CRYSTAL_GUARDIAN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.CRYSTAL_GUARDIAN_DEATH;
    }
}
