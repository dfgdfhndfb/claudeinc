package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Foam Bubbler, summoned by the Foam Cauldron: a sturdy little pot on legs that guards its owner. It stays
 * between its owner and enemies that come near, boils over to scald and slow everything around it, and every few
 * seconds clangs its handles to draw onto itself the monsters that go for its owner or their minions. Its iron
 * pot takes a quarter less damage. Takes two minion slots.
 */
public class FoamBubblerEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(50.0f, 4.0f, 0.22f, 40, 10.0, 2.0, 2, 1.2f, MinionRole.DEFENSE);
    private static final double BOIL_RADIUS = 3.0;
    private static final int BOIL_SLOW_TICKS = 40;
    private static final double BOIL_PUSH = 0.5;
    /** Enemies farther than this from the owner are not chased: the bubbler blocks their way instead. */
    private static final double GUARD_RANGE = 6.0;
    private static final double GUARD_DISTANCE = 2.5;
    private static final double TAUNT_RADIUS = 10.0;
    private static final int TAUNT_INTERVAL_TICKS = 120;
    /** Share of incoming damage the pot lets through. */
    private static final float ARMOR = 0.75f;

    /** Age at which it may taunt again (not saved). */
    private int nextTauntAge;

    public FoamBubblerEntity(EntityType<? extends FoamBubblerEntity> type, World world) {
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
    protected Vec3d combatGoal(PlayerEntity owner, LivingEntity target) {
        Vec3d toward = target.getPos().subtract(owner.getPos()).multiply(1.0, 0.0, 1.0);
        if (toward.lengthSquared() <= GUARD_RANGE * GUARD_RANGE) {
            return target.getPos();
        }
        return owner.getPos().add(toward.normalize().multiply(GUARD_DISTANCE));
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        PlayerEntity owner = getOwner();
        if (owner != null && getCombatTarget() != null && age >= nextTauntAge
                && getWorld() instanceof ServerWorld world && !isDead()) {
            nextTauntAge = age + TAUNT_INTERVAL_TICKS;
            taunt(world, owner);
        }
    }

    /** Monsters around that go for the owner or the owner's minions turn on the bubbler instead. */
    private void taunt(ServerWorld world, PlayerEntity owner) {
        List<MobEntity> monsters = world.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(TAUNT_RADIUS),
                mob -> mob instanceof Monster && mob.isAlive() && goesForOwnerSide(mob.getTarget(), owner));
        monsters.forEach(mob -> mob.setTarget(this));
        playSpecialAnimation();
        world.playSound(null, getX(), getY(), getZ(), SummonerSounds.FOAM_BUBBLER_TAUNT, SoundCategory.PLAYERS,
                0.9f, 1.0f);
        world.spawnParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getBodyY(1.0), getZ(), 3, 0.3, 0.2, 0.3, 0.0);
    }

    private static boolean goesForOwnerSide(LivingEntity victim, PlayerEntity owner) {
        return victim == owner || victim instanceof MinionEntity minion && minion.isOwnedBy(owner);
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        List<LivingEntity> scalded = enemiesAround(owner, getPos(), BOIL_RADIUS);
        if (scalded.isEmpty()) {
            return false;
        }
        float damage = hitDamage(owner, true);
        for (LivingEntity enemy : scalded) {
            hurt(world, owner, enemy, damage);
            enemy.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, BOIL_SLOW_TICKS, 1), owner);
            Vec3d away = enemy.getPos().subtract(getPos());
            if (away.horizontalLengthSquared() > 1.0e-4) {
                enemy.takeKnockback(BOIL_PUSH, -away.x, -away.z);
            }
        }
        world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.8), getZ(), 30, 1.2, 0.4, 1.2, 0.12);
        world.spawnParticles(ParticleTypes.CLOUD, getX(), getBodyY(0.9), getZ(), 10, 0.6, 0.2, 0.6, 0.05);
        world.spawnParticles(ParticleTypes.SPLASH, getX(), getBodyY(1.0), getZ(), 20, 1.0, 0.2, 1.0, 0.2);
        return true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return super.damage(source, amount * ARMOR);
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.FOAM_BUBBLER_BOIL;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.FOAM_BUBBLER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.FOAM_BUBBLER_DEATH;
    }
}
