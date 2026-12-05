package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.warrior.WarriorFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * What Worldsplitter leaves behind, for a few seconds: a vast glowing cut standing in the air ahead of the wielder
 * and rainbow cracks running along the ground from their feet, both drawn by its client renderer. The cut opens in
 * an instant, burns, then slowly closes and the cracks fade: the world mends itself. It does nothing else (the
 * blow and the wave do the damage) and is never saved.
 *
 * <p>Its position is where the cracks start (the wielder's feet), its yaw the direction they run; {@link #length()}
 * is how far.
 */
public class RiftEntity extends Entity {

    /** Ticks until the cut is fully open, until it starts to close, and until everything is gone. */
    public static final int OPEN_TICKS = 4;
    public static final int CLOSE_START = 40;
    public static final int LIFETIME = 100;

    private static final TrackedData<Float> LENGTH =
            DataTracker.registerData(RiftEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final float DEFAULT_LENGTH = 12.0f;

    public RiftEntity(EntityType<? extends RiftEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    /** Opens a rift at the wielder's feet, running {@code length} blocks along {@code yaw} (degrees). */
    public static void open(ServerWorld world, Vec3d feet, float yaw, float length) {
        RiftEntity rift = new RiftEntity(WarriorWeapons.RIFT, world);
        rift.refreshPositionAndAngles(feet.x, feet.y, feet.z, yaw, 0.0f);
        rift.dataTracker.set(LENGTH, length);
        world.spawnEntity(rift);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(LENGTH, DEFAULT_LENGTH);
    }

    /** How far the cracks run, in blocks. */
    public float length() {
        return dataTracker.get(LENGTH);
    }

    /**
     * How open the cut is at a moment, 0..1: opening in an instant, held, then closing slowly.
     *
     * @param time ticks since it opened, with the fraction of the current tick
     */
    public static float openness(float time) {
        if (time < OPEN_TICKS) {
            return time / OPEN_TICKS;
        }
        if (time < CLOSE_START) {
            return 1.0f;
        }
        float closing = (time - CLOSE_START) / (LIFETIME - CLOSE_START);
        return MathHelper.clamp(1.0f - closing, 0.0f, 1.0f);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (age >= LIFETIME) {
            discard();
            return;
        }
        if (age % 4 == 0 && openness(age) > 0.2f) {
            // Sparks drifting up from the cracks.
            double yaw = Math.toRadians(getYaw());
            double along = world.random.nextDouble() * length();
            Vec3d at = getPos().add(-Math.sin(yaw) * along, 0.1, Math.cos(yaw) * along);
            world.spawnParticles(WarriorFx.rainbow(world.random.nextFloat(), 0.8f), at.x, at.y, at.z, 1, 0.2,
                    0.05, 0.2, 0.0);
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A rift is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A rift is never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
