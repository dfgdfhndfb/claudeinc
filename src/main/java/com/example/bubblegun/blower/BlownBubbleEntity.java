package com.example.bubblegun.blower;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModSounds;
import com.example.bubblegun.entity.SoapSplash;
import com.example.bubblegun.entity.SplashProfile;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A soap bubble blown with the bubble blower, floating freely.
 *
 * <p><b>Physics</b> (run on both sides from the same deterministic inputs, so the client stays smooth between
 * the server's position updates): released with a puff, the bubble first flies straight on, then rises towards a terminal speed, small bubbles faster; its
 * horizontal speed is pulled towards the slowly turning world wind, big bubbles more strongly (so small ones
 * keep their launch speed and big ones drift with the wind); it sways on its own little swirl; with the wind
 * amulet it follows its blower's crosshair. Bumping into blocks bounces it a few times; it squeezes through
 * anything without collision (grass, flowers, torches).
 *
 * <p><b>Popping</b> (decided by the server only and synced through {@link #POPPING}): when its time is up, after
 * too many bumps, on spiky or hot blocks ({@code #bubblegun:pops_bubbles}), in water or lava, when hit, or in a
 * chain reaction from a popping neighbour. A pop runs in phases, which the renderer draws from
 * {@link #popProgress}: a short omen ({@link #OMEN_TICKS}: shivering, squeezing), the burst (sound, particles,
 * flash, shock wave, film shreds) and a fade-out ({@link #FADE_TICKS}), after which the entity is removed.
 *
 * <p>Bubbles are never saved: they are gone after a chunk reload, a restart or a change of dimension.
 */
public class BlownBubbleEntity extends Entity {

    /** Ticks of the omen before the burst. */
    public static final int OMEN_TICKS = 5;
    /** Ticks from the burst until everything has faded. */
    public static final int FADE_TICKS = 26;
    /** Ticks the bubble needs to tear off the ring after release. */
    public static final int DETACH_TICKS = 6;
    /** Blocks that pop bubbles touching them. */
    public static final TagKey<Block> POPS_BUBBLES = TagKey.of(RegistryKeys.BLOCK,
            Identifier.of(BubbleGunMod.MOD_ID, "pops_bubbles"));

    private static final TrackedData<Float> RADIUS =
            DataTracker.registerData(BlownBubbleEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> OWNER =
            DataTracker.registerData(BlownBubbleEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> POPPING =
            DataTracker.registerData(BlownBubbleEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Float> SHIMMER =
            DataTracker.registerData(BlownBubbleEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private static final float DEFAULT_RADIUS = 0.1f;
    private static final int NO_OWNER = -1;
    /** Rising speed (blocks per tick) of the smallest and of the biggest bubbles. */
    private static final double SMALL_RISE = 0.045;
    private static final double BIG_RISE = 0.012;
    private static final double RISE_RESPONSE = 0.05;
    /** How quickly horizontal speed follows the wind, for the smallest and for the biggest bubbles. */
    private static final double SMALL_WIND_RESPONSE = 0.015;
    private static final double BIG_WIND_RESPONSE = 0.07;
    private static final double SWAY_FORCE = 0.0015;
    /** Ticks of straight flight after release, before buoyancy and wind fully take over. */
    private static final int FLIGHT_TICKS = 40;
    /** Air drag during the straight flight, per tick. */
    private static final double FLIGHT_DRAG = 0.02;
    private static final double STEERING_FORCE = 0.006;
    private static final double MAX_STEERING_DISTANCE = 48.0;
    private static final double BOUNCE_KEEP = 0.5;
    private static final double BUMP_TOLERANCE = 1.0E-4;
    /** Chance that a bump pops a bubble right away: base plus extra for big, fast bubbles. */
    private static final float BUMP_POP_BASE_CHANCE = 0.1f;
    private static final float BUMP_POP_BIG_FAST_CHANCE = 0.5f;
    private static final double FAST_SPEED = 0.15;
    private static final double OMEN_DRAG = 0.8;
    private static final double PUSH_APART = 0.01;
    private static final int NEIGHBOUR_CHECK_INTERVAL = 4;
    private static final int SHARP_CHECK_INTERVAL = 2;
    private static final int CHAIN_DELAY_TICKS = 2;
    /** Radius from which a pop counts as medium, and from which as giant. */
    public static final float MEDIUM_RADIUS = 0.3f;
    public static final float GIANT_RADIUS = 0.9f;
    /** Ticks after the burst at which a giant pop's chime echoes. */
    private static final int[] ECHO_TICKS = {6, 13};

    /** Ticks the bubble may float (server only). */
    private int lifetimeTicks;
    private int bumps;
    /** Age at which a chain reaction pops this bubble (server only), or -1. */
    private int scheduledPopAge = -1;
    /** Age at which the omen started on this side, or -1 while whole. */
    private int popStartAge = -1;

    public BlownBubbleEntity(EntityType<? extends BlownBubbleEntity> type, World world) {
        super(type, world);
        this.noClip = false;
    }

    /** A freshly released bubble of the given size, blown by {@code owner}. */
    public BlownBubbleEntity(World world, PlayerEntity owner, float radius, int lifetimeTicks, float shimmer) {
        this(ModEntities.BLOWN_BUBBLE, world);
        dataTracker.set(RADIUS, radius);
        dataTracker.set(OWNER, owner.getId());
        dataTracker.set(SHIMMER, shimmer);
        this.lifetimeTicks = Math.max(1, lifetimeTicks);
        calculateDimensions();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(RADIUS, DEFAULT_RADIUS);
        builder.add(OWNER, NO_OWNER);
        builder.add(POPPING, false);
        builder.add(SHIMMER, 0.0f);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (RADIUS.equals(data)) {
            calculateDimensions();
        } else if (POPPING.equals(data) && dataTracker.get(POPPING) && popStartAge < 0) {
            popStartAge = age;
        }
    }

    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        float diameter = 2.0f * getRadius();
        return EntityDimensions.changing(diameter, diameter);
    }

    @Override
    public Box getVisibilityBoundingBox() {
        // The shock wave and film shreds of a pop fly well past the bubble itself.
        return getBoundingBox().expand(getRadius() * 2.0f + 0.5f);
    }

    /** Radius in blocks. */
    public float getRadius() {
        return dataTracker.get(RADIUS);
    }

    /** Extra shimmer from the blower's rainbow amulet. */
    public float getShimmer() {
        return dataTracker.get(SHIMMER);
    }

    /** The player who blew this bubble, if still around. */
    @Nullable
    public PlayerEntity getOwner() {
        int id = dataTracker.get(OWNER);
        return id != NO_OWNER && getWorld().getEntityById(id) instanceof PlayerEntity player ? player : null;
    }

    /** Centre of the sphere. */
    public Vec3d getCenter() {
        return getPos().add(0.0, getRadius(), 0.0);
    }

    /** Whether the pop has started. */
    public boolean isPopping() {
        return popStartAge >= 0;
    }

    /**
     * Ticks since the pop started (with the partial tick), or a negative value while whole: 0 to
     * {@link #OMEN_TICKS} is the omen, then the burst and fade-out.
     */
    public float popProgress(float tickDelta) {
        return popStartAge < 0 ? -1.0f : age - popStartAge + tickDelta;
    }

    @Override
    public void tick() {
        super.tick();
        if (isPopping()) {
            tickPop();
            return;
        }
        World world = getWorld();
        if (!world.isClient()) {
            if (age >= lifetimeTicks || (scheduledPopAge >= 0 && age >= scheduledPopAge)
                    || isTouchingWater() || isInLava()
                    || (age % SHARP_CHECK_INTERVAL == 0 && touchesPoppingBlock())) {
                startPop();
                return;
            }
        }
        float radius = getRadius();
        double size = MathHelper.clamp(radius / BlowerConfig.get().maxRadius(), 0.0, 1.0);
        setVelocity(steer(drift(getVelocity(), size)));
        moveAndBounce(size);
        if (!world.isClient() && age % NEIGHBOUR_CHECK_INTERVAL == 0) {
            touchNeighbours();
        }
        if (world.isClient() && age == DETACH_TICKS) {
            BubbleEffects.spawnDetachSplash(this);
        }
    }

    /**
     * Buoyancy, wind and the bubble's own sway. Right after release the bubble flies on in a straight line;
     * over {@link #FLIGHT_TICKS} it slows down and gives in to buoyancy and wind.
     */
    private Vec3d drift(Vec3d velocity, double size) {
        World world = getWorld();
        double settle = Math.min(1.0, age / (double) FLIGHT_TICKS);
        settle *= settle;
        double rise = MathHelper.lerp(size, SMALL_RISE, BIG_RISE);
        double windResponse = MathHelper.lerp(size, SMALL_WIND_RESPONSE, BIG_WIND_RESPONSE) * settle
                + FLIGHT_DRAG * (1.0 - settle);
        long time = world.getTime();
        double windAngle = time * 0.0007 + 1.3 * Math.sin(time * 0.0011);
        double windSpeed = BlowerConfig.get().windSpeed();
        double windX = Math.cos(windAngle) * windSpeed;
        double windZ = Math.sin(windAngle) * windSpeed;
        double phase = getId() * 0.618 + age * 0.15 / (0.5 + getRadius());
        return new Vec3d(
                velocity.x + (windX - velocity.x) * windResponse + SWAY_FORCE * Math.sin(phase),
                velocity.y + (rise - velocity.y) * RISE_RESPONSE * settle + SWAY_FORCE * 0.6 * Math.sin(phase * 0.7),
                velocity.z + (windZ - velocity.z) * windResponse + SWAY_FORCE * Math.cos(phase * 1.3));
    }

    /** With the wind amulet the bubble drifts to where its blower looks, at its current distance. */
    private Vec3d steer(Vec3d velocity) {
        PlayerEntity owner = getOwner();
        if (owner == null) {
            return velocity;
        }
        double steering = owner.getAttributeValue(ModAttributes.BUBBLE_STEERING);
        Vec3d eye = owner.getEyePos();
        Vec3d center = getCenter();
        double distance = eye.distanceTo(center);
        if (steering <= 0.0 || distance > MAX_STEERING_DISTANCE || distance < 1.0E-3) {
            return velocity;
        }
        Vec3d target = eye.add(owner.getRotationVec(1.0f).multiply(distance));
        Vec3d toTarget = target.subtract(center);
        double length = toTarget.length();
        if (length < 1.0E-3) {
            return velocity;
        }
        double strength = STEERING_FORCE * steering * Math.min(1.0, length);
        return velocity.add(toTarget.multiply(strength / length));
    }

    /** Moves, bouncing off whatever blocks the way; the server pops it after too many bumps. */
    private void moveAndBounce(double size) {
        Vec3d wanted = getVelocity();
        Vec3d before = getPos();
        move(MovementType.SELF, wanted);
        Vec3d moved = getPos().subtract(before);
        boolean bumpX = Math.abs(moved.x - wanted.x) > BUMP_TOLERANCE;
        boolean bumpY = Math.abs(moved.y - wanted.y) > BUMP_TOLERANCE;
        boolean bumpZ = Math.abs(moved.z - wanted.z) > BUMP_TOLERANCE;
        if (!bumpX && !bumpY && !bumpZ) {
            return;
        }
        double speed = wanted.length();
        setVelocity(
                bumpX ? -wanted.x * BOUNCE_KEEP : wanted.x,
                bumpY ? -wanted.y * BOUNCE_KEEP : wanted.y,
                bumpZ ? -wanted.z * BOUNCE_KEEP : wanted.z);
        if (getWorld().isClient()) {
            return;
        }
        bumps++;
        float chance = BUMP_POP_BASE_CHANCE
                + BUMP_POP_BIG_FAST_CHANCE * (float) (size * Math.min(1.0, speed / FAST_SPEED));
        if (bumps > BlowerConfig.get().bouncesBeforePop() || random.nextFloat() < chance) {
            startPop();
        }
    }

    private boolean touchesPoppingBlock() {
        World world = getWorld();
        Box box = getBoundingBox();
        for (BlockPos pos : BlockPos.iterate(
                MathHelper.floor(box.minX), MathHelper.floor(box.minY), MathHelper.floor(box.minZ),
                MathHelper.floor(box.maxX), MathHelper.floor(box.maxY), MathHelper.floor(box.maxZ))) {
            BlockState state = world.getBlockState(pos);
            if (state.isIn(POPS_BUBBLES)) {
                return true;
            }
        }
        return false;
    }

    /** Pushes touching bubbles apart, and catches the pop of a touching one that is bursting. */
    private void touchNeighbours() {
        Vec3d center = getCenter();
        float radius = getRadius();
        List<BlownBubbleEntity> neighbours = getWorld().getEntitiesByClass(BlownBubbleEntity.class,
                getBoundingBox().expand(0.2), other -> other != this);
        for (BlownBubbleEntity other : neighbours) {
            Vec3d apart = center.subtract(other.getCenter());
            double distance = apart.length();
            if (distance > radius + other.getRadius()) {
                continue;
            }
            if (other.isPopping()) {
                schedulePop(CHAIN_DELAY_TICKS);
                return;
            }
            Vec3d push = distance < 1.0E-3 ? new Vec3d(0.0, PUSH_APART, 0.0) : apart.multiply(PUSH_APART / distance);
            addVelocity(push);
            velocityDirty = true;
        }
    }

    /** Pops the bubble after a delay unless it pops sooner by itself (server only). */
    public void schedulePop(int delayTicks) {
        int popAge = age + Math.max(0, delayTicks);
        if (!isPopping() && (scheduledPopAge < 0 || popAge < scheduledPopAge)) {
            scheduledPopAge = popAge;
        }
    }

    /** Starts the pop now (server only; clients follow through the tracked flag). */
    public void startPop() {
        if (getWorld().isClient() || isPopping()) {
            return;
        }
        popStartAge = age;
        dataTracker.set(POPPING, true);
    }

    private void tickPop() {
        int since = age - popStartAge;
        if (since < OMEN_TICKS) {
            // Slows down and shivers in place before it bursts.
            setVelocity(getVelocity().multiply(OMEN_DRAG));
            move(MovementType.SELF, getVelocity());
            return;
        }
        int sinceBurst = since - OMEN_TICKS;
        World world = getWorld();
        if (world.isClient()) {
            if (sinceBurst == 0) {
                BubbleEffects.spawnPopParticles(this);
            }
            return;
        }
        if (sinceBurst == 0) {
            burst();
        }
        if (getRadius() >= GIANT_RADIUS) {
            for (int echo = 0; echo < ECHO_TICKS.length; echo++) {
                if (sinceBurst == ECHO_TICKS[echo]) {
                    playPopSound(ModSounds.BUBBLE_SHIMMER, 0.5f / (echo + 1), 1.2f - 0.1f * echo);
                }
            }
        }
        if (sinceBurst >= FADE_TICKS) {
            discard();
        }
    }

    /** The burst on the server: the sound by size, and the chain reaction. */
    private void burst() {
        float radius = getRadius();
        Random random = getRandom();
        float volume = 0.5f + 0.5f * Math.min(1.0f, radius);
        if (radius < MEDIUM_RADIUS) {
            playPopSound(ModSounds.BUBBLE_POP_SMALL, volume, 1.3f + random.nextFloat() * 0.4f - radius);
        } else if (radius < GIANT_RADIUS) {
            playPopSound(ModSounds.BUBBLE_POP_MEDIUM, volume, 1.1f - 0.3f * radius + random.nextFloat() * 0.1f);
        } else {
            playPopSound(ModSounds.BUBBLE_POP_GIANT, volume, 1.0f - 0.15f * radius);
            playPopSound(ModSounds.BUBBLE_SHIMMER, 0.8f, 1.3f);
        }
        if (isTouchingWater()) {
            playPopSound(SoundEvents.ENTITY_GENERIC_SPLASH, 0.4f, 1.4f);
        }
        splashSoap(radius);
        double reach = (radius + 0.5) * BlowerConfig.get().chainReactionReach();
        Vec3d center = getCenter();
        for (BlownBubbleEntity other : getWorld().getEntitiesByClass(BlownBubbleEntity.class,
                getBoundingBox().expand(reach), other -> other != this && !other.isPopping())) {
            double gap = other.getCenter().distanceTo(center) - other.getRadius() - radius;
            if (gap < reach) {
                other.schedulePop(CHAIN_DELAY_TICKS + (int) Math.max(0.0, gap * 2.0));
            }
        }
    }

    /**
     * The soap of the burst lands around: like a grenade, on a smaller scale. Creatures nearby get soaped
     * (no damage), soap blobs fly out and leave blots and puddles where they land, droplets and a fountain of
     * little bubbles fly up; all of it more for bigger bubbles.
     */
    private void splashSoap(float radius) {
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        Vec3d center = getCenter();
        SplashProfile profile = new SplashProfile(1.0 + 2.0 * radius, 0.0f, 0, false, 0.0,
                Math.round(10 + 24 * radius), Math.round(16 + 40 * radius), 0.4 + 1.6 * radius,
                Math.round(2 + 7 * radius));
        SoapSplash.splash(world, center, profile, this, getOwner(), null);
        SoapSplash.fountain(world, center, Math.round(12 + 40 * radius));
    }

    private void playPopSound(SoundEvent sound, float volume, float pitch) {
        Vec3d center = getCenter();
        getWorld().playSound(null, center.x, center.y, center.z, sound, SoundCategory.PLAYERS, volume,
                Math.max(0.5f, pitch));
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (isInvulnerableTo(source)) {
            return false;
        }
        startPop();
        return true;
    }

    @Override
    public boolean canHit() {
        return !isPopping();
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean hasNoGravity() {
        return true;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // Never saved: the bubble type disables saving.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // Never saved: the bubble type disables saving.
    }
}
