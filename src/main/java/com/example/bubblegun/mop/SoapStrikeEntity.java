package com.example.bubblegun.mop;

import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.ModSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The charged soap bubble of a Soap Strike, torn off the mop head by the lunge. It flies straight in the
 * strike's direction and bursts on the first creature or block it touches (or after a short flight), hurting
 * and throwing back everything within its radius, less towards the edge, in a rainbow shock wave. Damage and
 * radius were fixed by the charge when it was launched.
 *
 * <p>The burst is drawn like a blown bubble's pop ({@link #popProgress}); the entity lingers for the fade-out.
 * Never saved.
 */
public class SoapStrikeEntity extends ProjectileEntity {

    /** Ticks from the burst until the visuals have faded and the entity goes away. */
    public static final int FADE_TICKS = 26;
    private static final int MAX_FLIGHT_TICKS = 40;
    private static final double DRAG = 0.98;
    private static final float EDGE_DAMAGE_SHARE = 0.5f;

    private static final TrackedData<Float> CHARGE =
            DataTracker.registerData(SoapStrikeEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Boolean> BURST =
            DataTracker.registerData(SoapStrikeEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Float> SHIMMER =
            DataTracker.registerData(SoapStrikeEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private float damage;
    private float radius;
    /** Age at which the burst happened on this side, or -1. */
    private int burstAge = -1;

    public SoapStrikeEntity(EntityType<? extends SoapStrikeEntity> type, World world) {
        super(type, world);
    }

    /** A strike bubble launched by {@code owner}. */
    public SoapStrikeEntity(World world, PlayerEntity owner, float charge, float damage, float radius,
                            float shimmer) {
        this(ModEntities.SOAP_STRIKE, world);
        setOwner(owner);
        this.damage = damage;
        this.radius = radius;
        dataTracker.set(CHARGE, charge);
        dataTracker.set(SHIMMER, shimmer);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(CHARGE, 0.0f);
        builder.add(BURST, false);
        builder.add(SHIMMER, 0.0f);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (BURST.equals(data) && dataTracker.get(BURST) && burstAge < 0) {
            burstAge = age;
            if (getWorld().isClient()) {
                spawnBurstParticles();
            }
        }
    }

    /** Charge of the strike 0..1. */
    public float getCharge() {
        return dataTracker.get(CHARGE);
    }

    /** Extra iridescence from the rainbow amulet. */
    public float getShimmer() {
        return dataTracker.get(SHIMMER);
    }

    /** Radius of the bubble as drawn, in blocks. */
    public float visualRadius() {
        return 0.35f + 0.65f * getCharge();
    }

    /** Ticks since the burst (with the partial tick), or a negative value while flying. */
    public float popProgress(float tickDelta) {
        return burstAge < 0 ? -1.0f : age - burstAge + tickDelta;
    }

    @Override
    public void tick() {
        super.tick();
        if (burstAge >= 0) {
            if (!getWorld().isClient() && age - burstAge >= FADE_TICKS) {
                discard();
            }
            return;
        }
        Vec3d velocity = getVelocity();
        if (!getWorld().isClient()) {
            HitResult hit = ProjectileUtil.getCollision(this, this::canHit);
            if (hit.getType() != HitResult.Type.MISS || age >= MAX_FLIGHT_TICKS) {
                Vec3d at = hit.getType() != HitResult.Type.MISS ? hit.getPos() : getPos();
                setPosition(at.x, at.y - getHeight() / 2.0, at.z);
                burst();
                return;
            }
        }
        setPosition(getX() + velocity.x, getY() + velocity.y, getZ() + velocity.z);
        setVelocity(velocity.multiply(DRAG));
        if (getWorld().isClient() && age % 2 == 0) {
            Vec3d center = getBoundingBox().getCenter();
            getWorld().addParticle(ModParticles.SOAP_BUBBLE, center.x, center.y, center.z,
                    -velocity.x * 0.1, 0.02, -velocity.z * 0.1);
        }
    }

    /** The burst on the server: area damage falling off towards the edge, knockback, sound. */
    private void burst() {
        burstAge = age;
        dataTracker.set(BURST, true);
        setVelocity(Vec3d.ZERO);
        Vec3d center = getBoundingBox().getCenter();
        Entity owner = getOwner();
        DamageSource source = owner instanceof PlayerEntity player
                ? getDamageSources().playerAttack(player)
                : getDamageSources().magic();
        Box area = new Box(center, center).expand(radius);
        for (LivingEntity target : getWorld().getEntitiesByClass(LivingEntity.class, area, LivingEntity::isAlive)) {
            if (owner instanceof PlayerEntity player && !MopCombat.isTarget(player, target)) {
                continue;
            }
            double distance = target.getBoundingBox().getCenter().distanceTo(center);
            if (distance > radius) {
                continue;
            }
            float share = 1.0f - EDGE_DAMAGE_SHARE * (float) (distance / Math.max(0.01f, radius));
            target.timeUntilRegen = 0;
            if (target.damage(source, damage * share)) {
                MopCombat.knockAway(target, center, 0.6 + 0.8 * getCharge());
            }
        }
        getWorld().playSound(null, center.x, center.y, center.z, ModSounds.BUBBLE_POP_GIANT, SoundCategory.PLAYERS,
                1.0f, 1.2f - 0.4f * getCharge());
        getWorld().playSound(null, center.x, center.y, center.z, ModSounds.BUBBLE_SHIMMER, SoundCategory.PLAYERS,
                0.8f, 1.3f);
        if (getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ParticleTypes.SPLASH, center.x, center.y, center.z, 20, radius * 0.3, 0.2,
                    radius * 0.3, 0.2);
        }
    }

    /** The client's share of the burst: a radial spray of bubbles sized to the radius. */
    private void spawnBurstParticles() {
        Vec3d center = getBoundingBox().getCenter();
        int count = Math.round((16 + 24 * getCharge()) * (1.0f + 0.5f * getShimmer()));
        for (int i = 0; i < count; i++) {
            double yaw = random.nextDouble() * Math.PI * 2.0;
            double pitch = (random.nextDouble() - 0.5) * Math.PI;
            double speed = 0.15 + random.nextDouble() * 0.35 * (0.5 + getCharge());
            getWorld().addParticle(ModParticles.SOAP_BUBBLE, center.x, center.y, center.z,
                    Math.cos(yaw) * Math.cos(pitch) * speed, Math.sin(pitch) * speed,
                    Math.sin(yaw) * Math.cos(pitch) * speed);
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // Never saved: the strike type disables saving.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // Never saved: the strike type disables saving.
    }
}
