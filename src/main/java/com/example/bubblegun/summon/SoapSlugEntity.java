package com.example.bubblegun.summon;

import com.example.bubblegun.ModEffects;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.entity.SoapPuddles;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The soap slug minion: crawls after its owner, chases targets along the ground leaving a trail of soap
 * blots behind it, and leaps at them, hitting hard and soaping them.
 */
public class SoapSlugEntity extends MinionEntity implements SquashingCreature {

    /** Chance per tick that a little soap bubble floats off the slime. */
    private static final float AMBIENT_BUBBLE_CHANCE = 0.06f;

    public static final float BASE_DAMAGE = 4.0f;
    /** Entity status sent to clients when the slug leaps, to squash and stretch its body. */
    private static final byte LEAP_STATUS = 4;
    private static final int LEAP_ANIMATION_TICKS = 16;
    private static final int LEAP_COOLDOWN_TICKS = 24;
    private static final int SOAK_TICKS = 80;
    private static final float KNOCKBACK = 0.4f;

    private static final double TARGET_RANGE = 14.0;
    private static final int RETARGET_INTERVAL_TICKS = 10;
    /** Paths are recomputed this often, which is plenty for a slug. */
    private static final int REPATH_INTERVAL_TICKS = 10;
    private static final double CHASE_SPEED = 1.3;
    private static final double FOLLOW_SPEED = 1.1;
    /** The slug stops following once this close to its owner. */
    private static final double FOLLOW_STOP_DISTANCE = 3.0;
    /** It leaps when the target is this close… */
    private static final double LEAP_DISTANCE = 2.5;
    /** …with this speed forward and up. */
    private static final double LEAP_SPEED = 0.5;
    private static final double LEAP_LIFT = 0.35;
    /** While chasing it leaves a soap blot this often. */
    private static final int TRAIL_INTERVAL_TICKS = 6;

    @Nullable
    private LivingEntity target;
    private int leapCooldown;
    /** Client only: ticks left of the leap animation. */
    private int leapAnimation;
    /** Client only: the squash of landing and the foam left while crawling. */
    private final SquashAnimation squashAnimation = new SquashAnimation();

    public SoapSlugEntity(EntityType<? extends SoapSlugEntity> type, World world) {
        super(type, world);
    }

    /** Attributes of the slug; it never takes damage, so health only matters for commands. */
    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, TARGET_RANGE * 2);
    }

    @Override
    protected float baseDamage() {
        return BASE_DAMAGE;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        PlayerEntity owner = getOwner();
        if (owner == null || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (leapCooldown > 0) {
            leapCooldown--;
        }
        if (!isValidTarget(owner, target, TARGET_RANGE) || age % RETARGET_INTERVAL_TICKS == 0) {
            target = findTarget(owner, TARGET_RANGE);
        }

        if (target != null) {
            getLookControl().lookAt(target, 30.0f, 30.0f);
            if (age % REPATH_INTERVAL_TICKS == 0) {
                getNavigation().startMovingTo(target, CHASE_SPEED);
            }
            if (isOnGround() && age % TRAIL_INTERVAL_TICKS == 0) {
                SoapPuddles.placeTrail(world, getBlockPos());
            }
            if (leapCooldown == 0 && isOnGround() && squaredDistanceTo(target) <= LEAP_DISTANCE * LEAP_DISTANCE) {
                leap(world, owner, target);
            }
        } else if (squaredDistanceTo(owner) > FOLLOW_STOP_DISTANCE * FOLLOW_STOP_DISTANCE) {
            if (age % REPATH_INTERVAL_TICKS == 0) {
                getNavigation().startMovingTo(owner, FOLLOW_SPEED);
            }
        } else {
            getNavigation().stop();
        }
    }

    private void leap(ServerWorld world, PlayerEntity owner, LivingEntity victim) {
        Vec3d toward = victim.getPos().subtract(getPos());
        Vec3d flat = new Vec3d(toward.x, 0.0, toward.z);
        Vec3d forward = flat.lengthSquared() > 1.0e-6 ? flat.normalize() : Vec3d.ZERO;
        setVelocity(forward.multiply(LEAP_SPEED).add(0.0, LEAP_LIFT, 0.0));
        velocityDirty = true;

        victim.damage(world.getDamageSources().mobProjectile(this, owner), hitDamage(owner));
        victim.addStatusEffect(new StatusEffectInstance(ModEffects.SOAKED, SOAK_TICKS, 0, false, true, true), owner);
        victim.takeKnockback(KNOCKBACK, -forward.x, -forward.z);
        leapCooldown = LEAP_COOLDOWN_TICKS;
        world.sendEntityStatus(this, LEAP_STATUS);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, victim.getX(), victim.getBodyY(0.5), victim.getZ(),
                10, 0.3, 0.3, 0.3, 0.08);
        world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_SLIME_JUMP_SMALL,
                SoundCategory.PLAYERS, 0.8f, 1.2f);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            if (leapAnimation > 0) {
                leapAnimation--;
            }
            squashAnimation.tick(this);
            if (!isInvisible() && random.nextFloat() < AMBIENT_BUBBLE_CHANCE) {
                getWorld().addParticle(ModParticles.SOAP_BUBBLE, getParticleX(0.7), getY() + random.nextDouble() * 0.6,
                        getParticleZ(0.7), 0.0, 0.02, 0.0);
            }
        }
    }

    @Override
    public void handleStatus(byte status) {
        if (status == LEAP_STATUS) {
            leapAnimation = LEAP_ANIMATION_TICKS;
        } else {
            super.handleStatus(status);
        }
    }

    /** Client: progress of the leap squash-and-stretch, from 1 right after the leap down to 0. */
    public float getLeapStretch(float tickDelta) {
        return MathHelper.clamp((leapAnimation - tickDelta) / LEAP_ANIMATION_TICKS, 0.0f, 1.0f);
    }

    @Override
    public float squash(float tickDelta) {
        return squashAnimation.squash(tickDelta);
    }
}
