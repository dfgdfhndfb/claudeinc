package com.example.bubblegun.entity;

import com.example.bubblegun.ModEffects;
import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModParticles;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The soap zone a grenade leaves behind: for three seconds everybody inside it, on the ground or up in
 * the geyser column, takes a little damage twice a second and stays soaped. The thrower is spared.
 *
 * <p>The zone is invisible; the geyser emitter shows it by covering the whole area with bubbles,
 * and the server adds a few more bubbles while it lasts.
 */
public class SoapZoneEntity extends Entity {

    private static final String NBT_AGE = "ZoneAge";
    private static final String NBT_OWNER = "Owner";

    /** How long the zone lasts: three seconds. */
    public static final int LIFETIME_TICKS = 60;
    /** Horizontal radius in blocks, the same as the grenade splash. */
    public static final double RADIUS = 5.0;
    /** The zone reaches this high, so the geyser column itself hurts too. */
    private static final double HEIGHT = 6.0;
    /** Ticks between hits; equal to the game's hit cooldown, so every hit lands. */
    private static final int HIT_INTERVAL_TICKS = 10;
    private static final float HIT_DAMAGE = 1.0f;
    /** Soaking given with every hit, a bit longer than the interval so it never runs out inside the zone. */
    private static final int SOAK_TICKS = 40;
    private static final int BUBBLES_PER_TICK = 3;

    private int zoneAge;
    @Nullable
    private UUID ownerId;

    /** Constructor used by the entity type factory (and when the entity is loaded or synced). */
    public SoapZoneEntity(EntityType<? extends SoapZoneEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    /**
     * Creates a zone centred on the given point.
     *
     * @param owner whoever threw the grenade; never hurt by the zone
     */
    public SoapZoneEntity(World world, double x, double y, double z, @Nullable Entity owner) {
        this(ModEntities.SOAP_ZONE, world);
        setPosition(x, y, z);
        this.ownerId = owner == null ? null : owner.getUuid();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        // The zone has no synced data: clients only see the particles it causes.
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        zoneAge++;
        if (zoneAge > LIFETIME_TICKS) {
            discard();
            return;
        }
        world.spawnParticles(ModParticles.SETTLING_SOAP_BUBBLE, getX(), getY() + HEIGHT / 2, getZ(),
                BUBBLES_PER_TICK, RADIUS / 2, HEIGHT / 4, RADIUS / 2, 0.02);
        if (zoneAge % HIT_INTERVAL_TICKS == 0) {
            hitEverybodyInside(world);
        }
    }

    private void hitEverybodyInside(ServerWorld world) {
        Entity owner = ownerId == null ? null : world.getEntity(ownerId);
        Box area = new Box(getX() - RADIUS, getY() - 1.0, getZ() - RADIUS,
                getX() + RADIUS, getY() + HEIGHT, getZ() + RADIUS);
        double radiusSquared = RADIUS * RADIUS;
        List<LivingEntity> victims = world.getEntitiesByClass(LivingEntity.class, area, entity -> entity.isAlive()
                && entity != owner
                && entity.squaredDistanceTo(getX(), entity.getY(), getZ()) <= radiusSquared);
        for (LivingEntity victim : victims) {
            victim.damage(world.getDamageSources().thrown(this, owner), HIT_DAMAGE);
            victim.addStatusEffect(
                    new StatusEffectInstance(ModEffects.SOAKED, SOAK_TICKS, 0, false, true, true), owner);
            victim.extinguish();
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        zoneAge = nbt.getInt(NBT_AGE);
        ownerId = nbt.containsUuid(NBT_OWNER) ? nbt.getUuid(NBT_OWNER) : null;
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt(NBT_AGE, zoneAge);
        if (ownerId != null) {
            nbt.putUuid(NBT_OWNER, ownerId);
        }
    }
}
