package com.example.bubblegun.ultimate.entity;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ultimate.Ultimates;
import com.example.bubblegun.ultimate.core.UltimateKind;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * A bubble of an ultimate's cascade, flying out of a burst: a large one (tier 1) from the main blast, a small one
 * (tier 2) from a large one's burst. It flies on its own arc, bursts on the first foe, block or after
 * {@link #LIFETIME} ticks, and the running cast ({@link Ultimates}) decides what its burst does: damage, a little
 * crater, puddles, and the next level of the cascade if the cast's budget allows.
 *
 * <p>Clients draw it from its tracked tier, look and size; it is never saved (a cascade does not outlive the
 * server session that started it).
 */
public class CascadeBubbleEntity extends ProjectileEntity {

    /** The longest a bubble flies before it bursts anyway, ticks. */
    public static final int LIFETIME = 100;

    private static final TrackedData<Byte> TIER =
            DataTracker.registerData(CascadeBubbleEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Byte> VARIANT =
            DataTracker.registerData(CascadeBubbleEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Byte> KIND =
            DataTracker.registerData(CascadeBubbleEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Float> SIZE =
            DataTracker.registerData(CascadeBubbleEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private int castId = -1;
    private double gravity = 0.035;
    private boolean burst;

    public CascadeBubbleEntity(EntityType<? extends CascadeBubbleEntity> type, World world) {
        super(type, world);
        this.noClip = false;
    }

    /**
     * A bubble of a cast.
     *
     * @param tier    1 (large) or 2 (small)
     * @param variant which of the looks it wears (0 to 3)
     * @param size    how big it is drawn, blocks across
     * @param gravity how fast it falls, blocks per tick per tick
     */
    public static CascadeBubbleEntity create(ServerWorld world, ServerPlayerEntity owner, int castId,
                                             UltimateKind kind, int tier, int variant, float size, double gravity,
                                             Vec3d at, Vec3d velocity) {
        CascadeBubbleEntity bubble = new CascadeBubbleEntity(UltimateEntities.CASCADE_BUBBLE, world);
        bubble.setOwner(owner);
        bubble.castId = castId;
        bubble.gravity = gravity;
        bubble.dataTracker.set(TIER, (byte) tier);
        bubble.dataTracker.set(VARIANT, (byte) variant);
        bubble.dataTracker.set(KIND, (byte) kind.ordinal());
        bubble.dataTracker.set(SIZE, size);
        bubble.setPosition(at);
        bubble.setVelocity(velocity);
        return bubble;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(TIER, (byte) 1);
        builder.add(VARIANT, (byte) 0);
        builder.add(KIND, (byte) 0);
        builder.add(SIZE, 1.0f);
    }

    /** 1 (a large bubble of the first cascade) or 2 (a small one of the second). */
    public int tier() {
        return dataTracker.get(TIER);
    }

    /** Which look it wears, 0 to 3. */
    public int variant() {
        return dataTracker.get(VARIANT);
    }

    /** The ultimate it belongs to. */
    public UltimateKind kind() {
        UltimateKind kind = UltimateKind.byIndex(dataTracker.get(KIND));
        return kind == null ? UltimateKind.BUBBLE_APOCALYPSE : kind;
    }

    /** How big it is drawn, blocks across. */
    public float size() {
        return dataTracker.get(SIZE);
    }

    /** The cast it belongs to (server side only; -1 on clients). */
    public int castId() {
        return castId;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            Vec3d velocity = getVelocity();
            setPosition(getX() + velocity.x, getY() + velocity.y, getZ() + velocity.z);
            return;
        }
        if (burst) {
            return;
        }
        if (!(getOwner() instanceof ServerPlayerEntity owner) || owner.isRemoved() || owner.getWorld() != world) {
            discard();
            return;
        }
        if (age >= LIFETIME) {
            burst(world, getPos(), new Vec3d(0.0, 1.0, 0.0), null);
            return;
        }
        setVelocity(getVelocity().multiply(0.99).add(0.0, -gravity, 0.0));
        Vec3d from = getPos();
        Vec3d to = from.add(getVelocity());
        BlockHitResult block = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.ANY, this));
        Vec3d end = block.getType() == HitResult.Type.MISS ? to : block.getPos();
        LivingEntity struck = firstFoe(world, owner, from, end);
        if (struck != null) {
            burst(world, struck.getPos().add(0.0, struck.getHeight() * 0.5, 0.0), getVelocity().negate(), struck);
            return;
        }
        if (block.getType() != HitResult.Type.MISS) {
            Vec3d normal = Vec3d.of(block.getSide().getVector());
            burst(world, block.getPos().add(normal.multiply(0.1)), normal, null);
            return;
        }
        setPosition(to);
    }

    /** The nearest foe of the owner the bubble meets on its way this tick, or null. */
    @Nullable
    private LivingEntity firstFoe(ServerWorld world, ServerPlayerEntity owner, Vec3d from, Vec3d to) {
        double radius = Math.max(0.2, size() * 0.4);
        LivingEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (Entity entity : world.getOtherEntities(this, new Box(from, to).expand(radius + 1.0),
                candidate -> RangerHits.isFoe(owner, candidate))) {
            Box body = entity.getBoundingBox().expand(radius);
            Optional<Vec3d> hit = body.contains(from) ? Optional.of(from) : body.raycast(from, to);
            if (hit.isPresent() && hit.get().squaredDistanceTo(from) < best) {
                best = hit.get().squaredDistanceTo(from);
                nearest = (LivingEntity) entity;
            }
        }
        return nearest;
    }

    private void burst(ServerWorld world, Vec3d at, Vec3d normal, @Nullable LivingEntity struck) {
        burst = true;
        Ultimates.burst(this, world, at, normal, struck);
        discard();
    }

    @Override
    protected boolean canHit(Entity entity) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 160.0 * 160.0;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // Never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // Never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
