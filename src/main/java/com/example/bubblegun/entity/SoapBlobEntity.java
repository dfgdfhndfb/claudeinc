package com.example.bubblegun.entity;

import com.example.bubblegun.ModEffects;
import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.ModParticles;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * A blob of soap solution thrown out by a big pop or a grenade. It flies in an arc
 * and leaves a small splotch where it lands: on the floor, or on a wall it hits
 * (see {@link SoapPuddles#splatFloor} and {@link SoapPuddles#splatWall}).
 */
public class SoapBlobEntity extends ThrownItemEntity {

    /** Blobs that somehow never land (fell into the void, stuck) are removed after this many ticks. */
    private static final int MAX_AGE_TICKS = 100;
    /** Creatures hit by a blob get a short soaking. */
    private static final int HIT_SOAK_TICKS = 40;
    private static final float TRAIL_CHANCE = 0.6f;
    private static final int LANDING_DROPLETS = 6;
    private static final int LANDING_BUBBLES = 2;
    private static final float LANDING_VOLUME = 0.35f;

    /** Constructor used by the entity type factory (and when the entity is loaded or synced). */
    public SoapBlobEntity(EntityType<? extends SoapBlobEntity> type, World world) {
        super(type, world);
    }

    /** Creates a blob at the given point; set its velocity and owner before spawning it. */
    public SoapBlobEntity(World world, double x, double y, double z) {
        super(ModEntities.SOAP_BLOB, x, y, z, world);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.BUBBLE_SHOT;
    }

    @Override
    public void tick() {
        super.tick();
        World world = getWorld();
        if (isRemoved()) {
            return;
        }
        if (world.isClient()) {
            // Droplets dripping off the flying blob; client only, so it costs no network traffic.
            if (random.nextFloat() < TRAIL_CHANCE) {
                world.addParticle(ParticleTypes.FALLING_WATER, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
            }
            return;
        }
        if (age >= MAX_AGE_TICKS || isTouchingWater()) {
            discard();
        }
    }

    @Override
    protected void onEntityHit(EntityHitResult hitResult) {
        super.onEntityHit(hitResult);
        Entity target = hitResult.getEntity();
        if (!getWorld().isClient() && target != getOwner() && target instanceof LivingEntity living) {
            living.addStatusEffect(new StatusEffectInstance(ModEffects.SOAKED, HIT_SOAK_TICKS, 0, false, true, true),
                    getOwner());
            living.extinguish();
        }
    }

    @Override
    protected void onBlockHit(BlockHitResult hitResult) {
        super.onBlockHit(hitResult);
        if (getWorld() instanceof ServerWorld serverWorld) {
            // The empty cell in front of the face that was hit: on top of a floor, beside a wall, under a ceiling.
            Direction side = hitResult.getSide();
            BlockPos landing = hitResult.getBlockPos().offset(side);
            if (side.getAxis().isHorizontal()) {
                SoapPuddles.splatWall(serverWorld, landing, side.getOpposite(), hitResult.getPos());
            } else {
                // Soap that hits a ceiling drips down to the floor below.
                SoapPuddles.splatFloor(serverWorld, landing, hitResult.getPos());
            }
        }
    }

    @Override
    protected void onCollision(HitResult hitResult) {
        super.onCollision(hitResult);
        if (getWorld() instanceof ServerWorld serverWorld && !isRemoved()) {
            Vec3d at = hitResult.getPos();
            serverWorld.spawnParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, LANDING_DROPLETS, 0.2, 0.05, 0.2, 0.1);
            serverWorld.spawnParticles(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, LANDING_BUBBLES, 0.2, 0.05, 0.2, 0.05);
            serverWorld.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_SLIME_SQUISH_SMALL, SoundCategory.PLAYERS,
                    LANDING_VOLUME, 0.9f + random.nextFloat() * 0.4f);
            discard();
        }
    }
}
