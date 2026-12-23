package com.example.bubblegun.ultimate.entity;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ultimate.AbyssHands;
import com.example.bubblegun.ultimate.core.HandAction;
import com.example.bubblegun.ultimate.core.HandRole;
import com.example.bubblegun.visual.VisualFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * A giant hand of dark liquid of a Hands of the Abyss cast ({@link AbyssHands}): a non-living entity with a real
 * hitbox ({@link #BASE_WIDTH} × {@link #BASE_HEIGHT} blocks times its {@link #SCALE}), no gravity, moved by the
 * server only. It reaches for foes through its interaction area ({@link #interactionBox()}) and only in sight
 * (never through solid blocks). Players, mobs and projectiles can hurt it; at 0 health it breaks, lets go and
 * dissolves.
 *
 * <p>Clients draw it from its tracked data ({@link #CAST_ID}, {@link #ROLE}, {@link #ACTION},
 * {@link #ACTION_START}, {@link #TARGET}, {@link #SCALE}): the model plays the action's animation from
 * {@link #actionTicks(float)}. It is never saved, and a hand whose cast is gone (ended, its caster left, a server
 * restart) discards itself on its next tick.
 */
public class AbyssHandEntity extends Entity {

    /** The hand's box at scale 1, blocks. */
    public static final float BASE_WIDTH = 1.8f;
    public static final float BASE_HEIGHT = 5.0f;
    /** The palm is this share of the hand's height over its base. */
    public static final double PALM_SHARE = 0.8;
    /** How far beyond its box a hand reaches when it grabs, blocks (sideways; half that up and down). */
    public static final double GRAB_REACH = 1.2;
    /** {@link #TARGET} when the hand holds or reaches for no one. */
    public static final int NO_TARGET = -1;
    /** No hand lives longer than this, ticks, whatever happens to its cast. */
    public static final int MAX_AGE = 20 * 120;

    /** The cast it belongs to. */
    public static final TrackedData<Integer> CAST_ID =
            DataTracker.registerData(AbyssHandEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** Its role ({@link HandRole#id()}). */
    public static final TrackedData<Byte> ROLE =
            DataTracker.registerData(AbyssHandEntity.class, TrackedDataHandlerRegistry.BYTE);
    /** What it is doing ({@link HandAction#id()}). */
    public static final TrackedData<Byte> ACTION =
            DataTracker.registerData(AbyssHandEntity.class, TrackedDataHandlerRegistry.BYTE);
    /** Its {@code age} when the action began. */
    public static final TrackedData<Integer> ACTION_START =
            DataTracker.registerData(AbyssHandEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** The entity id it holds or reaches for, {@link #NO_TARGET} for none. */
    public static final TrackedData<Integer> TARGET =
            DataTracker.registerData(AbyssHandEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** Its size (1.0 is about {@link #BASE_HEIGHT} blocks tall). */
    public static final TrackedData<Float> SCALE =
            DataTracker.registerData(AbyssHandEntity.class, TrackedDataHandlerRegistry.FLOAT);

    /** Hits on a hand splash this many droplets (before the client's particle setting). */
    private static final int HIT_SPLASH = 8;
    /** A breaking hand bursts into this many droplets. */
    private static final int BREAK_SPLASH = 30;
    /** The smallest and largest size a hand may be given. */
    private static final float MIN_SCALE = 0.25f;
    private static final float MAX_SCALE = 4.0f;
    /** Ticks over which clients glide to a position the server sent. */
    private static final int LERP_STEPS = 3;

    /** The cast driving it (server only; null on clients, or after the server lost it). */
    @Nullable
    private AbyssHands cast;
    private float health = 1.0f;
    private boolean broken;
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private float lerpYaw;

    public AbyssHandEntity(EntityType<? extends AbyssHandEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    /**
     * A hand of a cast, ready to be spawned.
     *
     * @param cast   the cast driving it
     * @param role   its part in the cast
     * @param scale  its size (1.0 is about {@link #BASE_HEIGHT} blocks tall)
     * @param at     where it stands: the middle of its base
     * @param yaw    which way it faces, degrees
     * @param health how much hurt it takes to break
     */
    public static AbyssHandEntity create(ServerWorld world, AbyssHands cast, HandRole role, float scale, Vec3d at,
                                         float yaw, float health) {
        AbyssHandEntity hand = new AbyssHandEntity(UltimateEntities.ABYSS_HAND, world);
        hand.cast = cast;
        hand.health = Math.max(1.0f, health);
        hand.dataTracker.set(CAST_ID, cast.castId());
        hand.dataTracker.set(ROLE, (byte) role.id());
        hand.dataTracker.set(SCALE, MathHelper.clamp(scale, MIN_SCALE, MAX_SCALE));
        hand.calculateDimensions();
        hand.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0.0f);
        return hand;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(CAST_ID, -1);
        builder.add(ROLE, (byte) HandRole.GRIP.id());
        builder.add(ACTION, (byte) HandAction.EMERGE.id());
        builder.add(ACTION_START, 0);
        builder.add(TARGET, NO_TARGET);
        builder.add(SCALE, 1.0f);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (SCALE.equals(data)) {
            calculateDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        return getType().getDimensions().scaled(scale());
    }

    // ------------------------------------------------------------------------------------------- Tracked state.

    /** The cast it belongs to. */
    public int castId() {
        return dataTracker.get(CAST_ID);
    }

    /** Its role; {@link HandRole#GRIP} if the byte is unknown. */
    public HandRole role() {
        HandRole role = HandRole.byId(dataTracker.get(ROLE));
        return role == null ? HandRole.GRIP : role;
    }

    /** What it is doing; {@link HandAction#IDLE} if the byte is unknown. */
    public HandAction action() {
        HandAction action = HandAction.byId(dataTracker.get(ACTION));
        return action == null ? HandAction.IDLE : action;
    }

    /** Its {@code age} when the current action began. */
    public int actionStart() {
        return dataTracker.get(ACTION_START);
    }

    /** How long the current action has run, ticks (fractions from {@code tickDelta}); never negative. */
    public float actionTicks(float tickDelta) {
        return Math.max(0.0f, age - actionStart() + tickDelta);
    }

    /** The entity id it holds or reaches for, {@link #NO_TARGET} for none. */
    public int targetId() {
        return dataTracker.get(TARGET);
    }

    /** Its size (1.0 is about {@link #BASE_HEIGHT} blocks tall). */
    public float scale() {
        return dataTracker.get(SCALE);
    }

    /** Whether it has broken (it lets go and dissolves). */
    public boolean broken() {
        return broken;
    }

    /** How much hurt it can still take, server side. */
    public float health() {
        return health;
    }

    /**
     * Starts an action (server side). Starting the action it is already doing does nothing unless {@code restart}.
     */
    public void act(HandAction action, boolean restart) {
        if (!restart && action() == action) {
            return;
        }
        dataTracker.set(ACTION, (byte) action.id());
        dataTracker.set(ACTION_START, age);
    }

    /** Sets what it holds or reaches for (server side); null for no one. */
    public void reachFor(@Nullable Entity target) {
        dataTracker.set(TARGET, target == null ? NO_TARGET : target.getId());
    }

    /** Moves it (server side) to stand at {@code at}, facing {@code yaw} degrees. */
    public void place(Vec3d at, float yaw) {
        setPosition(at.x, at.y, at.z);
        setYaw(yaw);
    }

    // ------------------------------------------------------------------------------------------------ Reach.

    /** The middle of its palm. */
    public Vec3d palm() {
        return getPos().add(0.0, getHeight() * PALM_SHARE, 0.0);
    }

    /** Where it can take hold of things: its box, {@link #GRAB_REACH} wider each side and half that up and down. */
    public Box interactionBox() {
        return getBoundingBox().expand(GRAB_REACH, GRAB_REACH * 0.5, GRAB_REACH);
    }

    /**
     * Whether it can take hold of a creature now: the creature is in its interaction area and in sight of its palm
     * (or, for a creature right inside the hand, of its wrist), never through solid blocks.
     */
    public boolean canReach(LivingEntity creature) {
        if (creature.isRemoved() || creature.getWorld() != getWorld()
                || !interactionBox().intersects(creature.getBoundingBox())) {
            return false;
        }
        Vec3d to = creature.getPos().add(0.0, creature.getHeight() * 0.5, 0.0);
        return inSight(palm(), to) || inSight(getPos().add(0.0, getHeight() * 0.35, 0.0), to);
    }

    private boolean inSight(Vec3d from, Vec3d to) {
        if (from.squaredDistanceTo(to) < 1.0e-4) {
            return true;
        }
        HitResult hit = getWorld().raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, this));
        return hit.getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------------------------------------ Life.

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld)) {
            glide();
            return;
        }
        if (cast == null || cast.ended() || age > MAX_AGE) {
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
        lerpSteps--;
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch,
                                               int interpolationSteps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYaw = yaw;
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
    public boolean damage(DamageSource source, float amount) {
        if (!(getWorld() instanceof ServerWorld world) || broken || isRemoved() || isInvulnerableTo(source)
                || !(amount > 0.0f) || !Float.isFinite(amount)) {
            return false;
        }
        AbyssHands driver = cast;
        if (driver == null || driver.ended() || !driver.mayHurtHand(source)) {
            return false;
        }
        health -= amount;
        Vec3d middle = getPos().add(0.0, getHeight() * 0.5, 0.0);
        Vec3d from = source.getPosition();
        // The splash shows on the side of the hand the blow came from.
        Vec3d at = from == null ? middle : RangerHits.closestPoint(getBoundingBox(), from);
        VisualFx.burst(world, at, ParticleTypes.SPLASH, HIT_SPLASH, 0.3, 0.1);
        if (health <= 0.0f) {
            breakApart();
            driver.onHandBroken(this);
        }
        return true;
    }

    /**
     * Breaks the hand (server side): it lets go and plays {@link HandAction#BREAK}; its cast discards it once that
     * is over. Hurting it to 0 health does this, and so does a boss tearing free of it.
     */
    public void breakApart() {
        if (broken || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        health = 0.0f;
        broken = true;
        reachFor(null);
        act(HandAction.BREAK, true);
        VisualFx.burst(world, getPos().add(0.0, getHeight() * 0.5, 0.0), ParticleTypes.SPLASH, BREAK_SPLASH,
                getWidth() * 0.5, 0.2);
    }

    @Override
    public boolean canHit() {
        return !isRemoved() && !broken;
    }

    @Override
    public boolean isAttackable() {
        return true;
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
        return distance < 160.0 * 160.0;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // Never saved: a hand does not outlive its cast.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // Never saved: a hand does not outlive its cast.
    }
}
