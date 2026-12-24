package com.example.bubblegun.ranger.special;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.RangerNetworking;
import com.example.bubblegun.ranger.core.HitLedger;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.SpecialGeometry;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.core.VirtualFlight;
import com.example.bubblegun.ranger.net.RangerSpecialPayload;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * One special attack running on the server: what it does tick by tick, the stages it tells clients about, and the
 * damage it deals, each strike hurting a target at most once ({@link HitLedger}). It ends by itself, when its owner
 * dies, leaves or changes world, or after {@link #maxTicks()} at the latest; ending always tells clients.
 */
public abstract class ActiveSpecial {

    /** The most blocks a virtual projectile tests in one tick (a faster one is clamped). */
    private static final double MAX_STEP = 8.0;

    protected final ServerPlayerEntity owner;
    protected final ServerWorld world;
    protected final SpecialKind kind;
    protected final int attackId;
    /** The weapon's fully charged shot's damage: every blow of the attack is a share of it. */
    protected final float damage;
    protected final String weaponId;
    protected final ProjectileTraits traits;
    protected final long seed;
    protected final HitLedger ledger = new HitLedger();
    /** Ticks since the attack began (0 on its first tick). */
    protected int age = -1;
    private boolean ended;

    /**
     * An attack.
     *
     * @param damage the weapon's fully charged shot's damage
     * @param traits the weapon's traits (its element and marks ride along on the attack's blows)
     */
    protected ActiveSpecial(ServerPlayerEntity owner, SpecialKind kind, int attackId, float damage, String weaponId,
                            ProjectileTraits traits, long seed) {
        this.owner = owner;
        this.world = owner.getServerWorld();
        this.kind = kind;
        this.attackId = attackId;
        this.damage = Float.isFinite(damage) ? Math.max(0.0f, damage) : 0.0f;
        this.weaponId = weaponId;
        this.traits = traits;
        this.seed = seed;
    }

    /** The longest the attack may run, ticks. */
    protected abstract int maxTicks();

    /** Starts it: tells clients, sets anything up. */
    protected abstract void begin();

    /** One tick of it; true once it is done. */
    protected abstract boolean step();

    /** Advances it one tick; true once it has ended (and told clients). */
    public final boolean tick() {
        if (ended) {
            return true;
        }
        if (owner.isRemoved() || !owner.isAlive() || owner.getServerWorld() != world) {
            end();
            return true;
        }
        age++;
        if (age == 0) {
            begin();
        }
        if (step() || age >= maxTicks()) {
            end();
        }
        return ended;
    }

    /** Ends it now (the server stopping, the owner gone): tells clients once. */
    public final void end() {
        if (ended) {
            return;
        }
        ended = true;
        send(SpecialStage.END, owner.getPos(), Vec3d.ZERO, 0, 0.0f);
    }

    /** Whether it has ended. */
    public final boolean ended() {
        return ended;
    }

    /** Whose it is. */
    public final ServerPlayerEntity owner() {
        return owner;
    }

    /** Tells everyone who can see the owner about a stage. */
    protected final void send(SpecialStage stage, Vec3d at, Vec3d direction, int index, float value) {
        RangerNetworking.special(owner, new RangerSpecialPayload(attackId, kind.ordinal(), stage.ordinal(),
                owner.getId(), at.x, at.y, at.z, (float) direction.x, (float) direction.y, (float) direction.z,
                index, value));
    }

    /**
     * Strikes a foe with {@code share} of the weapon's charged damage, unless this {@code strike} already hit it.
     *
     * @param direct whether it is a direct hit (it can be critical and counts for the weapon's mechanics)
     * @return whether it landed
     */
    protected final boolean strike(int strike, LivingEntity target, float share, Vec3d from, boolean direct) {
        if (!RangerHits.isFoe(owner, target) || !ledger.first(strike, target.getId())) {
            return false;
        }
        return RangerHits.strike(source(from), target, damage * share, direct);
    }

    /** Strikes every foe within {@code radius} of a point once for this strike; returns how many it struck. */
    protected final int area(int strike, Vec3d centre, double radius, float share) {
        int struck = 0;
        for (LivingEntity target : RangerHits.around(world, owner, centre, radius)) {
            if (strike(strike, target, share, centre, false)) {
                struck++;
            }
        }
        return struck;
    }

    /** The source of the attack's blows from a point. */
    protected final RangerHits.HitSource source(Vec3d from) {
        return new RangerHits.HitSource(world, owner, null, from, weaponId, traits, 0.4f);
    }

    /** Where the owner's eyes are and which way they look, as the formations want them. */
    protected final SpecialGeometry.Point eye() {
        return point(owner.getEyePos());
    }

    /** What a virtual projectile met in one tick. */
    protected record Collision(Vec3d at, @Nullable LivingEntity entity, boolean block) {
    }

    /**
     * Moves a virtual projectile one tick and tests the way it went: the nearest foe within {@code radius} of it,
     * or the first solid block. Null if it met nothing. Its step is never longer than {@link #MAX_STEP}.
     */
    @Nullable
    protected final Collision fly(VirtualFlight flight, double radius) {
        SpecialGeometry.Point fromPoint = flight.advance();
        Vec3d from = vec(fromPoint);
        Vec3d to = vec(flight.position());
        Vec3d step = to.subtract(from);
        if (step.length() > MAX_STEP) {
            to = from.add(step.normalize().multiply(MAX_STEP));
        }
        BlockHitResult block = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, owner));
        Vec3d end = block.getType() == HitResult.Type.MISS ? to : block.getPos();
        LivingEntity nearest = null;
        Vec3d nearestAt = null;
        double best = Double.MAX_VALUE;
        Box sweep = new Box(from, end).expand(radius + 1.0);
        for (Entity entity : world.getOtherEntities(owner, sweep, candidate -> RangerHits.isFoe(owner, candidate))) {
            Optional<Vec3d> hit = entity.getBoundingBox().expand(radius).raycast(from, end);
            if (entity.getBoundingBox().expand(radius).contains(from)) {
                hit = Optional.of(from);
            }
            if (hit.isPresent() && hit.get().squaredDistanceTo(from) < best) {
                best = hit.get().squaredDistanceTo(from);
                nearest = (LivingEntity) entity;
                nearestAt = hit.get();
            }
        }
        if (nearest != null) {
            return new Collision(nearestAt, nearest, false);
        }
        if (block.getType() != HitResult.Type.MISS) {
            return new Collision(block.getPos(), null, true);
        }
        return null;
    }

    /** Every foe a virtual projectile passed through this tick (for a piercing streak), nearest first. */
    protected final List<LivingEntity> passedThrough(Vec3d from, Vec3d to, double radius) {
        List<LivingEntity> found = new ArrayList<>();
        Box sweep = new Box(from, to).expand(radius + 1.0);
        for (Entity entity : world.getOtherEntities(owner, sweep, candidate -> RangerHits.isFoe(owner, candidate))) {
            Box body = entity.getBoundingBox().expand(radius);
            if (body.contains(from) || body.raycast(from, to).isPresent()) {
                found.add((LivingEntity) entity);
            }
        }
        found.sort(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(from)));
        return found;
    }

    /** The point a player's view meets within {@code range}: a foe's middle, a block, or the end of the view. */
    protected final Vec3d aimPoint(double range) {
        Vec3d eye = owner.getEyePos();
        Vec3d look = owner.getRotationVec(1.0f);
        Vec3d end = eye.add(look.multiply(range));
        BlockHitResult block = world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, owner));
        Vec3d reach = block.getType() == HitResult.Type.MISS ? end : block.getPos();
        LivingEntity best = null;
        double nearest = Double.MAX_VALUE;
        for (Entity entity : world.getOtherEntities(owner, new Box(eye, reach).expand(1.5),
                candidate -> RangerHits.isFoe(owner, candidate))) {
            Optional<Vec3d> hit = entity.getBoundingBox().expand(0.6).raycast(eye, reach);
            if (hit.isPresent() && hit.get().squaredDistanceTo(eye) < nearest) {
                nearest = hit.get().squaredDistanceTo(eye);
                best = (LivingEntity) entity;
            }
        }
        return best != null ? best.getPos().add(0.0, best.getHeight() * 0.5, 0.0) : reach;
    }

    /** A game vector as a formation point. */
    protected static SpecialGeometry.Point point(Vec3d vector) {
        return new SpecialGeometry.Point(vector.x, vector.y, vector.z);
    }

    /** A formation point as a game vector. */
    protected static Vec3d vec(SpecialGeometry.Point point) {
        return new Vec3d(point.x(), point.y(), point.z());
    }

    /** How big a struck body is for clients: its larger side, blocks. */
    protected static float size(@Nullable LivingEntity entity) {
        return entity == null ? 0.0f : Math.max(entity.getWidth(), entity.getHeight());
    }
}
