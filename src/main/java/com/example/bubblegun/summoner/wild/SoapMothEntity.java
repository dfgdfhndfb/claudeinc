package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The Soap Moth: a fluffy white moth with iridescent soap-film wings that flutters over forests and meadows on
 * clear nights. Weak but very agile: anyone who comes close gets a puff of shimmering bubbles in the face that
 * leaves them dizzy, while it darts away. Drops rainbow dust, and very rarely a celestial droplet.
 */
public class SoapMothEntity extends WildCreatureEntity {

    /** Closer than this a player scares it off. */
    private static final double SHY_DISTANCE = 5.0;
    private static final double WANDER_RANGE = 6.0;
    private static final double CRUISE_SPEED = 0.08;
    private static final double FLEE_SPEED = 0.24;
    private static final int PUFF_INTERVAL_TICKS = 60;
    private static final int CONFUSION_TICKS = 80;
    private static final double STEERING = 0.12;
    /** It keeps to at most this many blocks above the ground. */
    private static final int MAX_HEIGHT_ABOVE_GROUND = 6;

    @Nullable
    private Vec3d flightGoal;
    /** Age at which it may puff bubbles again (not saved). */
    private int nextPuffAge;

    public SoapMothEntity(EntityType<? extends SoapMothEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
    }

    /** The moth's attributes. */
    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 6.0)
                .add(EntityAttributes.GENERIC_FLYING_SPEED, 0.4)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        PlayerEntity scare = getWorld().getClosestPlayer(this, SHY_DISTANCE);
        boolean fleeing = scare != null && !scare.isSpectator() && !scare.isCreative();
        if (fleeing && age >= nextPuffAge && getWorld() instanceof ServerWorld world) {
            nextPuffAge = age + PUFF_INTERVAL_TICKS;
            puffBubbles(world, scare);
        }
        if (fleeing) {
            Vec3d away = getPos().subtract(scare.getPos()).multiply(1.0, 0.0, 1.0);
            Vec3d direction = away.lengthSquared() > 1.0e-4 ? away.normalize() : new Vec3d(1.0, 0.0, 0.0);
            flightGoal = getPos().add(direction.multiply(WANDER_RANGE)).add(0.0, 1.5, 0.0);
        } else if (flightGoal == null || flightGoal.squaredDistanceTo(getPos()) < 1.0 || random.nextInt(80) == 0) {
            flightGoal = pickWanderGoal();
        }
        steerTo(flightGoal, fleeing ? FLEE_SPEED : CRUISE_SPEED);
    }

    /** A puff of shimmering bubbles in the player's face that leaves them dizzy for a moment. */
    private void puffBubbles(ServerWorld world, PlayerEntity player) {
        world.spawnParticles(ModParticles.SOAP_BUBBLE, player.getX(), player.getEyeY(), player.getZ(), 16,
                0.4, 0.3, 0.4, 0.05);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, CONFUSION_TICKS, 0), this);
        playSound(SummonerSounds.SOAP_MOTH_HURT, 0.6f, 1.6f);
    }

    /** A random point around it, not too high above the ground. */
    private Vec3d pickWanderGoal() {
        double x = getX() + (random.nextDouble() - 0.5) * 2.0 * WANDER_RANGE;
        double z = getZ() + (random.nextDouble() - 0.5) * 2.0 * WANDER_RANGE;
        BlockPos column = BlockPos.ofFloored(x, getY(), z);
        int ground = getWorld().getTopY(Heightmap.Type.MOTION_BLOCKING, column.getX(),
                column.getZ());
        double y = MathHelper.clamp(getY() + (random.nextDouble() - 0.5) * 4.0, ground + 1.0,
                ground + MAX_HEIGHT_ABOVE_GROUND);
        return new Vec3d(x, y, z);
    }

    private void steerTo(Vec3d goal, double speed) {
        Vec3d toGoal = goal.subtract(getPos());
        Vec3d wanted = toGoal.lengthSquared() > 1.0e-4 ? toGoal.normalize().multiply(speed) : Vec3d.ZERO;
        // A little flutter up and down on top of the flight.
        Vec3d flutter = new Vec3d(0.0, MathHelper.sin(age * 0.5f) * 0.02, 0.0);
        setVelocity(getVelocity().add(wanted.subtract(getVelocity()).multiply(STEERING)).add(flutter));
        if (getVelocity().horizontalLengthSquared() > 1.0e-5) {
            float yaw = (float) (MathHelper.atan2(getVelocity().z, getVelocity().x) * MathHelper.DEGREES_PER_RADIAN)
                    - 90.0f;
            setYaw(yaw);
            setBodyYaw(yaw);
            setHeadYaw(yaw);
        }
    }

    @Override
    public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource damageSource) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SummonerSounds.SOAP_MOTH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.SOAP_MOTH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.SOAP_MOTH_DEATH;
    }
}
