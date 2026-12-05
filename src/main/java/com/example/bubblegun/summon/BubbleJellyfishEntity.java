package com.example.bubblegun.summon;

import com.example.bubblegun.ModEffects;
import com.example.bubblegun.ModParticles;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The stinging bubble jellyfish minion: floats over its owner's shoulder, drifts through walls like the bubble it is,
 * dives at targets and stings them with soapy tentacles (damage, a little knockback and the soaped effect),
 * then bounces back off for the next dive.
 */
public class BubbleJellyfishEntity extends MinionEntity {

    /** Chance per tick that a little bubble (or spark) floats off the jellyfish. */
    private static final float AMBIENT_PARTICLE_CHANCE = 0.08f;

    public static final float BASE_DAMAGE = 3.0f;
    /** Entity status sent to clients when the jellyfish stings, to play the tentacle flare. */
    private static final byte STING_STATUS = 4;
    private static final int STING_ANIMATION_TICKS = 14;
    private static final int STING_COOLDOWN_TICKS = 16;
    private static final int SOAK_TICKS = 60;
    private static final float KNOCKBACK = 0.3f;

    private static final double TARGET_RANGE = 16.0;
    private static final int RETARGET_INTERVAL_TICKS = 10;
    /** Idle hovering: circling above the owner's shoulder. */
    private static final double HOVER_RADIUS = 1.2;
    private static final double HOVER_HEIGHT = 0.6;
    private static final double HOVER_TURN_SPEED = 0.05;
    /** Steering: velocity kept per tick, and pull towards the goal while idle and while diving. */
    private static final double DRAG = 0.8;
    private static final double IDLE_PULL = 0.06;
    private static final double DIVE_PULL = 0.14;
    private static final double MAX_IDLE_SPEED = 0.5;
    private static final double MAX_DIVE_SPEED = 0.75;
    /** After a sting the jellyfish bounces away with this speed. */
    private static final double BOUNCE_SPEED = 0.4;
    private static final double BOUNCE_LIFT = 0.2;
    /** Extra reach of the sting around the jellyfish's own box. */
    private static final double STING_REACH = 0.4;

    @Nullable
    private LivingEntity target;
    private int stingCooldown;
    /** Client only: ticks left of the tentacle flare animation. */
    private int stingAnimation;

    public BubbleJellyfishEntity(EntityType<? extends BubbleJellyfishEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
        this.noClip = true;
    }

    /** Attributes of the jellyfish; it never takes damage, so health only matters for commands. */
    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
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
        if (owner == null) {
            return;
        }
        if (stingCooldown > 0) {
            stingCooldown--;
        }
        if (!isReady()) {
            target = null;
        } else if (!isValidTarget(owner, target, TARGET_RANGE) || age % RETARGET_INTERVAL_TICKS == 0) {
            target = findTarget(owner, TARGET_RANGE);
        }

        Vec3d goal;
        double pull;
        double maxSpeed;
        if (target != null) {
            goal = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
            pull = DIVE_PULL;
            maxSpeed = MAX_DIVE_SPEED;
        } else {
            // Each jellyfish circles at its own phase, so several of them do not stack on one spot.
            double angle = age * HOVER_TURN_SPEED + getId();
            goal = owner.getPos().add(Math.cos(angle) * HOVER_RADIUS, owner.getHeight() + HOVER_HEIGHT,
                    Math.sin(angle) * HOVER_RADIUS);
            pull = IDLE_PULL;
            maxSpeed = MAX_IDLE_SPEED;
        }
        Vec3d toGoal = goal.subtract(getPos());
        double distance = toGoal.length();
        Vec3d velocity = getVelocity().multiply(DRAG);
        if (distance > 1.0e-3) {
            velocity = velocity.add(toGoal.multiply(Math.min(distance, 1.0) * pull / distance));
        }
        if (velocity.length() > maxSpeed) {
            velocity = velocity.normalize().multiply(maxSpeed);
        }
        setVelocity(velocity);

        if (target != null && stingCooldown == 0
                && getBoundingBox().expand(STING_REACH).intersects(target.getBoundingBox())) {
            strike(owner, target);
        }
    }

    /** What the jellyfish is diving at, or {@code null} while it hovers by its owner (server). */
    @Nullable
    protected LivingEntity diveTarget() {
        return target;
    }

    /** Whether the jellyfish can attack right now; while not, it just hovers by its owner. */
    protected boolean isReady() {
        return true;
    }

    /** Hits {@code victim} once it has been reached: a sting, then a bounce back for the next dive. */
    protected void strike(PlayerEntity owner, LivingEntity victim) {
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        victim.damage(world.getDamageSources().mobProjectile(this, owner), hitDamage(owner));
        victim.addStatusEffect(new StatusEffectInstance(ModEffects.SOAKED, SOAK_TICKS, 0, false, true, true), owner);
        Vec3d away = getPos().subtract(victim.getPos());
        victim.takeKnockback(KNOCKBACK, away.x, away.z);
        Vec3d bounce = away.lengthSquared() > 1.0e-6 ? away.normalize() : new Vec3d(0.0, 1.0, 0.0);
        setVelocity(bounce.multiply(BOUNCE_SPEED).add(0.0, BOUNCE_LIFT, 0.0));
        stingCooldown = STING_COOLDOWN_TICKS;
        world.sendEntityStatus(this, STING_STATUS);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, victim.getX(), victim.getBodyY(0.6), victim.getZ(),
                8, 0.3, 0.3, 0.3, 0.08);
        world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PUFFER_FISH_STING,
                SoundCategory.PLAYERS, 0.6f, 1.4f);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            if (stingAnimation > 0) {
                stingAnimation--;
            }
            if (!isInvisible() && random.nextFloat() < AMBIENT_PARTICLE_CHANCE) {
                getWorld().addParticle(ambientParticle(), getParticleX(0.6), getY() + 0.3 + random.nextDouble() * 0.5,
                        getParticleZ(0.6), 0.0, 0.02, 0.0);
            }
        }
    }

    /** What floats off the jellyfish now and then: soap bubbles. */
    protected ParticleEffect ambientParticle() {
        return ModParticles.SOAP_BUBBLE;
    }

    @Override
    public void handleStatus(byte status) {
        if (status == STING_STATUS) {
            stingAnimation = STING_ANIMATION_TICKS;
        } else {
            super.handleStatus(status);
        }
    }

    /** Client: how far the tentacles are flared by a sting, from 1 right after it down to 0. */
    public float getStingFlare(float tickDelta) {
        return MathHelper.clamp((stingAnimation - tickDelta) / STING_ANIMATION_TICKS, 0.0f, 1.0f);
    }
}
