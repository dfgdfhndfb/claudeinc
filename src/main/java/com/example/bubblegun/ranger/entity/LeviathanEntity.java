package com.example.bubblegun.ranger.entity;

import com.example.bubblegun.ranger.core.LeviathanPath;
import com.example.bubblegun.ranger.core.LeviathanPhase;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ranger.special.LeviathanTide;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The sea dragon of the Divine Tidebreaker's Leviathan Tide ({@link LeviathanTide}): its head is this entity, its
 * long body is worked out from the head's path ({@link LeviathanPath}, {@link LeviathanPath#SEGMENTS} segments
 * {@link LeviathanPath#SPACING} × {@link #SIZE} apart), so a body never costs more than one entity. It cannot be
 * hit, pushed or saved; the server moves it, and it discards itself as soon as its attack is gone (ended, its
 * shooter dead or gone, a chunk unloaded under it, a server restart) or after {@link #MAX_AGE} ticks.
 *
 * <p>Clients draw it from its tracked data: {@link #ATTACK_ID} (the special attack whose stages it belongs to),
 * {@link #OWNER} (the shooter's entity id), {@link #PHASE} ({@link LeviathanPhase#id()}), {@link #PHASE_START} (its
 * {@code age} when the phase began; animation time = {@link #phaseTicks(float)}) and {@link #SIZE}. Its yaw and
 * pitch face the way it swims. Each client records the head's drawn positions every tick into its own
 * {@link #path()} and lays the body along it with {@link #bodySegments()}.
 */
public class LeviathanEntity extends Entity {

    /** The head's box at size 1, blocks. */
    public static final float BASE_WIDTH = 1.6f;
    public static final float BASE_HEIGHT = 1.6f;
    /** No dragon lives longer than this, ticks, whatever happens to its attack. */
    public static final int MAX_AGE = LeviathanPhase.longestRun() + 40;
    /** {@link #OWNER} when the shooter is unknown. */
    public static final int NO_OWNER = -1;

    /** The special attack it belongs to (the {@code attack} of its {@code RangerSpecialPayload}s). */
    public static final TrackedData<Integer> ATTACK_ID =
            DataTracker.registerData(LeviathanEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** The shooter's entity id ({@link #NO_OWNER} if unknown). */
    public static final TrackedData<Integer> OWNER =
            DataTracker.registerData(LeviathanEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** What it is doing ({@link LeviathanPhase#id()}). */
    public static final TrackedData<Byte> PHASE =
            DataTracker.registerData(LeviathanEntity.class, TrackedDataHandlerRegistry.BYTE);
    /** Its {@code age} when the phase began. */
    public static final TrackedData<Integer> PHASE_START =
            DataTracker.registerData(LeviathanEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** Its size (1.0: a head {@link #BASE_HEIGHT} blocks tall, a body about 13 blocks long). */
    public static final TrackedData<Float> SIZE =
            DataTracker.registerData(LeviathanEntity.class, TrackedDataHandlerRegistry.FLOAT);

    /** The smallest and largest size a dragon may be given. */
    private static final float MIN_SIZE = 0.5f;
    private static final float MAX_SIZE = 3.0f;
    /** Ticks over which clients glide to a position the server sent. */
    private static final int LERP_STEPS = 3;
    private static final double RENDER_DISTANCE = 160.0;

    /** The attack driving it (server only; null on clients). */
    @Nullable
    private LeviathanTide special;
    private final LeviathanPath path = new LeviathanPath();
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private float lerpYaw;
    private float lerpPitch;

    public LeviathanEntity(EntityType<? extends LeviathanEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    /**
     * A dragon of an attack, ready to be spawned, forming at {@code head} and facing {@code facing}.
     *
     * @param size its size (1.0 the usual)
     */
    public static LeviathanEntity create(ServerWorld world, LeviathanTide special, int attackId,
                                         ServerPlayerEntity owner, float size, Vec3d head, Vec3d facing) {
        LeviathanEntity dragon = new LeviathanEntity(RangerEntities.LEVIATHAN, world);
        dragon.special = special;
        dragon.dataTracker.set(ATTACK_ID, attackId);
        dragon.dataTracker.set(OWNER, owner.getId());
        dragon.dataTracker.set(SIZE, MathHelper.clamp(size, MIN_SIZE, MAX_SIZE));
        dragon.calculateDimensions();
        dragon.refreshPositionAndAngles(head.x, head.y, head.z, yawOf(facing), pitchOf(facing));
        dragon.path.record(point(head));
        return dragon;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(ATTACK_ID, -1);
        builder.add(OWNER, NO_OWNER);
        builder.add(PHASE, (byte) LeviathanPhase.FORM.id());
        builder.add(PHASE_START, 0);
        builder.add(SIZE, 1.0f);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (SIZE.equals(data)) {
            calculateDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        return getType().getDimensions().scaled(size());
    }

    // ------------------------------------------------------------------------------------------- Tracked state.

    /** The special attack it belongs to. */
    public int attackId() {
        return dataTracker.get(ATTACK_ID);
    }

    /** The shooter's entity id, {@link #NO_OWNER} if unknown. */
    public int ownerId() {
        return dataTracker.get(OWNER);
    }

    /** What it is doing; {@link LeviathanPhase#SWIM} if the number is unknown. */
    public LeviathanPhase phase() {
        LeviathanPhase phase = LeviathanPhase.byId(dataTracker.get(PHASE));
        return phase == null ? LeviathanPhase.SWIM : phase;
    }

    /** Its {@code age} when the current phase began. */
    public int phaseStart() {
        return dataTracker.get(PHASE_START);
    }

    /** How long the current phase has run, ticks (fractions from {@code tickDelta}); never negative. */
    public float phaseTicks(float tickDelta) {
        return Math.max(0.0f, age - phaseStart() + tickDelta);
    }

    /** Its size. */
    public float size() {
        return dataTracker.get(SIZE);
    }

    /** The way its head has come (server: where it was moved; clients: where it was drawn). */
    public LeviathanPath path() {
        return path;
    }

    /** Where its body segments lie now, nearest the head first ({@link LeviathanPath#SEGMENTS} of them). */
    public List<Vec3d> bodySegments() {
        List<Vec3d> segments = new ArrayList<>(LeviathanPath.SEGMENTS);
        for (Point segment : path.segments(LeviathanPath.SEGMENTS, LeviathanPath.SPACING * size())) {
            segments.add(new Vec3d(segment.x(), segment.y(), segment.z()));
        }
        return segments;
    }

    /** Starts a phase (server side); starting the phase it is already in does nothing. */
    public void enter(LeviathanPhase phase) {
        if (phase() == phase && dataTracker.get(PHASE) == phase.id()) {
            return;
        }
        dataTracker.set(PHASE, (byte) phase.id());
        dataTracker.set(PHASE_START, age);
    }

    /** Moves its head (server side) to {@code at}, facing {@code facing}, and records the way. */
    public void moveHead(Vec3d at, Vec3d facing) {
        setPosition(at.x, at.y, at.z);
        if (facing.lengthSquared() > 1.0e-8) {
            setYaw(yawOf(facing));
            setPitch(pitchOf(facing));
        }
        path.record(point(at));
    }

    // ------------------------------------------------------------------------------------------------ Life.

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld)) {
            glide();
            path.record(point(getPos()));
            return;
        }
        LeviathanTide driver = special;
        if (driver == null || driver.ended() || age > MAX_AGE) {
            discard();
        }
    }

    /** Clients: glides towards the last position the server sent. */
    private void glide() {
        if (lerpSteps <= 0) {
            return;
        }
        double share = 1.0 / lerpSteps;
        setPosition(getX() + (lerpX - getX()) * share, getY() + (lerpY - getY()) * share,
                getZ() + (lerpZ - getZ()) * share);
        setYaw(getYaw() + MathHelper.wrapDegrees(lerpYaw - getYaw()) * (float) share);
        setPitch(getPitch() + (lerpPitch - getPitch()) * (float) share);
        lerpSteps--;
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch,
                                               int interpolationSteps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYaw = yaw;
        lerpPitch = pitch;
        lerpSteps = Math.max(1, Math.min(LERP_STEPS, interpolationSteps));
    }

    @Override
    public double getLerpTargetX() {
        return lerpSteps > 0 ? lerpX : getX();
    }

    @Override
    public double getLerpTargetY() {
        return lerpSteps > 0 ? lerpY : getY();
    }

    @Override
    public double getLerpTargetZ() {
        return lerpSteps > 0 ? lerpZ : getZ();
    }

    @Override
    public float getLerpTargetYaw() {
        return lerpSteps > 0 ? lerpYaw : getYaw();
    }

    @Override
    public float getLerpTargetPitch() {
        return lerpSteps > 0 ? lerpPitch : getPitch();
    }

    /** Its yaw facing {@code direction}, degrees (the game's convention). */
    private static float yawOf(Vec3d direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }

    /** Its pitch facing {@code direction}, degrees (the game's convention: positive looks down). */
    private static float pitchOf(Vec3d direction) {
        return (float) Math.toDegrees(-Math.atan2(direction.y, direction.horizontalLength()));
    }

    private static Point point(Vec3d vector) {
        return new Point(vector.x, vector.y, vector.z);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    public boolean hasNoGravity() {
        return true;
    }

    @Override
    public boolean canUsePortals(boolean allowVehicles) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < RENDER_DISTANCE * RENDER_DISTANCE;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // Never saved: a dragon does not outlive its attack.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // Never saved: a dragon does not outlive its attack.
    }
}
