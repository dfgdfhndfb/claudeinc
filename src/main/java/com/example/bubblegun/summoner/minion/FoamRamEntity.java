package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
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
 * The Foam Ram, summoned by the Foam Bell: a sturdy little ram of dense foam that trots after enemies, charges
 * when it gets close and butts them with its foamy forehead, throwing weaker ones back.
 */
public class FoamRamEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(24.0f, 5.0f, 0.3f, 30, 12.0, 0.5, 1, 0.8f, MinionRole.MELEE);
    /** Closer than this the ram charges. */
    private static final double CHARGE_DISTANCE = 6.0;
    private static final double CHARGE_SPEED = 1.7;
    private static final float KNOCKBACK = 1.2f;
    /** Only creatures with at most this much health are thrown back. */
    private static final float WEAK_HEALTH = 40.0f;

    public FoamRamEntity(EntityType<? extends FoamRamEntity> type, World world) {
        super(type, world);
    }

    @Override
    public MinionStats stats() {
        return STATS;
    }

    @Override
    protected boolean flies() {
        return false;
    }

    @Override
    protected double chaseSpeed(LivingEntity target) {
        return squaredDistanceTo(target) < CHARGE_DISTANCE * CHARGE_DISTANCE ? CHARGE_SPEED : 1.1;
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        if (!hurt(world, owner, target, hitDamage(owner, false))) {
            return false;
        }
        if (target.getMaxHealth() <= WEAK_HEALTH) {
            Vec3d away = target.getPos().subtract(getPos());
            target.takeKnockback(KNOCKBACK, -away.x, -away.z);
        }
        world.spawnParticles(ModParticles.SOAP_BUBBLE, target.getX(), target.getBodyY(0.5), target.getZ(), 12,
                0.3, 0.3, 0.3, 0.1);
        return true;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.FOAM_RAM_BUTT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.FOAM_RAM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.FOAM_RAM_DEATH;
    }
}
