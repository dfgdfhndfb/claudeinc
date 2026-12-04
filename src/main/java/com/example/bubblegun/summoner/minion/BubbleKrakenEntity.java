package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * The Bubble Kraken, hatched from the Abyssal Bubble Egg: a little floating kraken that seizes enemies with its
 * tentacles. A grab catches up to two enemies close to it, hurts them and holds them in front of it for a moment,
 * then flings them away. Big creatures are only slowed while held, not dragged. Takes two minion slots.
 */
public class BubbleKrakenEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(36.0f, 7.0f, 0.3f, 60, 14.0, 1.5, 2, 0.8f, MinionRole.CONTROL);
    private static final TrackedData<Boolean> HOLDING =
            DataTracker.registerData(BubbleKrakenEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final int MAX_HELD = 2;
    private static final double GRAB_RADIUS = 3.0;
    private static final int HOLD_TICKS = 30;
    /** Creatures with more health than this are too big to drag. */
    private static final float DRAGGABLE_HEALTH = 60.0f;
    private static final double HOLD_DISTANCE = 1.6;
    private static final double HOLD_PULL = 0.35;
    private static final double THROW_STRENGTH = 1.4;
    private static final double THROW_LIFT = 0.45;
    /** Client: how fast the arms curl around held prey, per tick. */
    private static final float HOLD_ANIMATION_SPEED = 0.25f;

    private final List<LivingEntity> held = new ArrayList<>();
    private int holdLeft;
    private float hold;
    private float lastHold;

    public BubbleKrakenEntity(EntityType<? extends BubbleKrakenEntity> type, World world) {
        super(type, world);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(HOLDING, false);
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
        if (!held.isEmpty()) {
            return false;
        }
        List<LivingEntity> caught = new ArrayList<>();
        caught.add(target);
        for (LivingEntity enemy : enemiesAround(owner, getPos(), GRAB_RADIUS)) {
            if (caught.size() >= MAX_HELD) {
                break;
            }
            if (enemy != target) {
                caught.add(enemy);
            }
        }
        float damage = hitDamage(owner, false);
        for (LivingEntity prey : caught) {
            if (hurt(world, owner, prey, damage) && prey.isAlive()) {
                held.add(prey);
            }
        }
        if (held.isEmpty()) {
            return false;
        }
        holdLeft = HOLD_TICKS;
        dataTracker.set(HOLDING, true);
        world.spawnParticles(ParticleTypes.SQUID_INK, getX(), getBodyY(0.3), getZ(), 6, 0.4, 0.3, 0.4, 0.02);
        return true;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (held.isEmpty() || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        PlayerEntity owner = getOwner();
        held.removeIf(prey -> !prey.isAlive() || prey.getWorld() != getWorld());
        Vec3d facing = Vec3d.fromPolar(0.0f, getYaw());
        Vec3d holdPoint = getPos().add(facing.multiply(HOLD_DISTANCE)).add(0.0, -0.3, 0.0);
        for (LivingEntity prey : held) {
            prey.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 5, 3), owner);
            if (prey.getMaxHealth() <= DRAGGABLE_HEALTH) {
                Vec3d pull = holdPoint.subtract(prey.getPos()).multiply(HOLD_PULL);
                prey.setVelocity(pull);
                prey.velocityModified = true;
            }
        }
        if (--holdLeft <= 0 || held.isEmpty()) {
            release(world);
        }
    }

    /** Flings the held prey away and lets go. */
    private void release(ServerWorld world) {
        for (LivingEntity prey : held) {
            if (prey.getMaxHealth() <= DRAGGABLE_HEALTH) {
                Vec3d away = prey.getPos().subtract(getPos());
                prey.takeKnockback(THROW_STRENGTH, -away.x, -away.z);
                prey.addVelocity(0.0, THROW_LIFT, 0.0);
                prey.velocityModified = true;
            }
            world.spawnParticles(ModParticles.SOAP_BUBBLE, prey.getX(), prey.getBodyY(0.5), prey.getZ(), 10,
                    0.3, 0.3, 0.3, 0.1);
        }
        if (!held.isEmpty()) {
            world.playSound(null, getX(), getY(), getZ(), SummonerSounds.BUBBLE_KRAKEN_THROW, SoundCategory.PLAYERS,
                    0.8f, 1.0f);
        }
        held.clear();
        dataTracker.set(HOLDING, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            lastHold = hold;
            boolean holding = dataTracker.get(HOLDING);
            hold = holding ? Math.min(1.0f, hold + HOLD_ANIMATION_SPEED) : Math.max(0.0f, hold - HOLD_ANIMATION_SPEED);
        }
    }

    /** How tightly the arms hold prey, 0..1 (used by the model in place of a special). */
    @Override
    public float specialProgress(float tickDelta) {
        return lastHold + (hold - lastHold) * tickDelta;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.BUBBLE_KRAKEN_GRAB;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.BUBBLE_KRAKEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.BUBBLE_KRAKEN_DEATH;
    }
}
