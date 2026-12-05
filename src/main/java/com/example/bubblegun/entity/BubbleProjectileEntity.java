package com.example.bubblegun.entity;

import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * A slow, floaty soap bubble. It pops on any impact or after a short time and douses
 * everything around the pop point with soapy water (see {@link SoapSplash}).
 * Subclasses change the behaviour by returning another {@link BubbleProfile}.
 */
public class BubbleProjectileEntity extends ThrownItemEntity {

    private static final String NBT_LIFE_TICKS = "LifeTicks";
    /** Chance per tick that a flying bubble sheds a tiny bubble behind it (client side). */
    private static final float TRAIL_CHANCE = 0.6f;

    private int lifeTicks;

    /** The creature this bubble hit directly; it additionally levitates. Not saved: bubbles are short lived. */
    @Nullable
    private Entity directTarget;

    /** Constructor used by the entity type factory (and when the entity is loaded or synced). */
    public BubbleProjectileEntity(EntityType<? extends BubbleProjectileEntity> type, World world) {
        super(type, world);
    }

    /** Constructor used when a living entity fires a bubble. */
    public BubbleProjectileEntity(EntityType<? extends BubbleProjectileEntity> type, World world, LivingEntity owner) {
        super(type, owner, world);
    }

    /** Convenience constructor for the normal bubble. */
    public BubbleProjectileEntity(World world, LivingEntity owner) {
        this(ModEntities.BUBBLE_PROJECTILE, world, owner);
    }

    /** Strength and size of this bubble. */
    protected BubbleProfile getProfile() {
        return BubbleProfile.SMALL;
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.BUBBLE_SHOT;
    }

    @Override
    protected double getGravity() {
        return getProfile().gravity();
    }

    @Override
    public void tick() {
        super.tick();

        World world = getWorld();
        if (world.isClient) {
            if (VisualConfig.get().trails() && random.nextFloat() < TRAIL_CHANCE) {
                world.addParticle(BubbleParticles.TINY_BUBBLE, prevX, prevY, prevZ, 0.0, 0.01, 0.0);
            }
            return;
        }
        if (isRemoved()) {
            return;
        }

        lifeTicks++;
        if (lifeTicks >= getProfile().maxLifetimeTicks()) {
            pop(getPos());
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
        directTarget = target;

        float damage = getProfile().directDamage();
        if (damage > 0.0f) {
            target.damage(getDamageSources().thrown(this, getOwner()), damage);
        }
    }

    @Override
    protected void onCollision(HitResult hitResult) {
        super.onCollision(hitResult);
        if (!getWorld().isClient) {
            pop(hitResult.getPos());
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

    /** Splashes soapy water around {@code at} and removes the bubble. */
    private void pop(Vec3d at) {
        if (isRemoved()) {
            return;
        }
        if (getWorld() instanceof ServerWorld serverWorld) {
            SoapSplash.splash(serverWorld, at, getProfile().splash(), this, getOwner(), directTarget);
        }
        discard();
    }
}
