package com.example.bubblegun.entity;

import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

/**
 * A slow, floaty soap bubble. It pops on any impact or after a short time,
 * and on a hit it damages the target slightly, extinguishes it and lifts it for a moment.
 */
public class BubbleProjectileEntity extends ThrownItemEntity {

    private static final String NBT_LIFE_TICKS = "LifeTicks";

    private static final int MAX_LIFETIME_TICKS = 40;
    private static final float DAMAGE = 1.0f;
    private static final int LEVITATION_TICKS = 20;
    /** Much lower than the 0.03 of snowballs: bubbles drift instead of dropping. */
    private static final double GRAVITY = 0.01;

    private int lifeTicks;

    /** Constructor used by the entity type factory (and when the entity is loaded or synced). */
    public BubbleProjectileEntity(EntityType<? extends BubbleProjectileEntity> type, World world) {
        super(type, world);
    }

    /** Constructor used when a living entity fires a bubble. */
    public BubbleProjectileEntity(World world, LivingEntity owner) {
        super(ModEntities.BUBBLE_PROJECTILE, owner, world);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.BUBBLE_SHOT;
    }

    @Override
    protected double getGravity() {
        return GRAVITY;
    }

    @Override
    public void tick() {
        super.tick();

        World world = getWorld();
        if (world.isClient || isRemoved()) {
            return;
        }

        lifeTicks++;
        if (lifeTicks >= MAX_LIFETIME_TICKS) {
            pop();
        } else if (world instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(ParticleTypes.BUBBLE, getX(), getY(), getZ(), 1, 0.05, 0.05, 0.05, 0.0);
        }
    }

    @Override
    protected void onEntityHit(EntityHitResult hitResult) {
        super.onEntityHit(hitResult);
        if (getWorld().isClient) {
            return;
        }

        Entity target = hitResult.getEntity();
        Entity owner = getOwner();

        target.damage(getDamageSources().thrown(this, owner), DAMAGE);
        target.extinguish();
        if (target instanceof LivingEntity living) {
            living.addStatusEffect(
                    new StatusEffectInstance(StatusEffects.LEVITATION, LEVITATION_TICKS, 0, false, false, true),
                    owner);
        }
    }

    @Override
    protected void onCollision(HitResult hitResult) {
        super.onCollision(hitResult);
        if (!getWorld().isClient) {
            pop();
        }
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt(NBT_LIFE_TICKS, lifeTicks);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        lifeTicks = nbt.getInt(NBT_LIFE_TICKS);
    }

    /** Spawns the pop effect on the server and removes the bubble. */
    private void pop() {
        if (getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(ParticleTypes.BUBBLE_POP, getX(), getY(), getZ(), 8, 0.15, 0.15, 0.15, 0.02);
            serverWorld.playSound(null, getX(), getY(), getZ(),
                    SoundEvents.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, SoundCategory.PLAYERS, 0.5f, 1.2f);
        }
        discard();
    }
}
