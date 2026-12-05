package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summon.SquashAnimation;
import com.example.bubblegun.summon.SquashingCreature;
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
 * The Foam Slime Bomber, summoned by the Foam Cauldron: a big round foam slime that hops after its owner, keeps
 * to middle distance and lobs globs of foam in high arcs. The globs splash on landing, hurting and slowing
 * everything around. Takes two minion slots.
 */
public class FoamSlimeBomberEntity extends CombatMinionEntity implements SquashingCreature {

    public static final MinionStats STATS =
            new MinionStats(34.0f, 5.0f, 0.25f, 40, 14.0, 10.0, 2, 1.0f, MinionRole.AREA);
    private static final double KEEP_DISTANCE = 6.0;
    private static final double LOB_SPEED = 0.45;
    /** Share of the hit's damage the splash deals to everything around. */
    private static final float SPLASH_SHARE = 0.7f;

    /** Client only: the squash of landing and the foam left while hopping about. */
    private final SquashAnimation squashAnimation = new SquashAnimation();

    public FoamSlimeBomberEntity(EntityType<? extends FoamSlimeBomberEntity> type, World world) {
        super(type, world);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            squashAnimation.tick(this);
        }
    }

    @Override
    public float squash(float tickDelta) {
        return squashAnimation.squash(tickDelta);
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
    protected Vec3d combatGoal(PlayerEntity owner, LivingEntity target) {
        return standOff(target, KEEP_DISTANCE, 0.0);
    }

    @Override
    protected boolean inAttackRange(LivingEntity victim) {
        return squaredDistanceTo(victim) <= stats().attackRange() * stats().attackRange();
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        MinionProjectileEntity glob = new MinionProjectileEntity(world, this, owner,
                MinionProjectileEntity.Kind.FOAM_GLOB, hitDamage(owner, false), hitDamage(owner, true) * SPLASH_SHARE);
        glob.setPosition(getX(), getBodyY(1.0) + 0.2, getZ());
        glob.lobAt(target.getPos().add(0.0, target.getHeight() * 0.3, 0.0), LOB_SPEED);
        world.spawnEntity(glob);
        return true;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.FOAM_SLIME_BOMBER_LOB;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.FOAM_SLIME_BOMBER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.FOAM_SLIME_BOMBER_DEATH;
    }
}
