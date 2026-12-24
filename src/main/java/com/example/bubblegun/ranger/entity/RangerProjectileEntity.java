package com.example.bubblegun.ranger.entity;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.OceanicCataclysm;
import com.example.bubblegun.ranger.RangerCombat;
import com.example.bubblegun.ranger.RangerHits.HitSource;
import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.RangerNetworking;
import com.example.bubblegun.ranger.RangerSounds;
import com.example.bubblegun.ranger.SoapCraters;
import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ImpactKind;
import com.example.bubblegun.ranger.core.ProjectileTraits.CritterSpawn;
import com.example.bubblegun.ranger.core.ProjectileTraits.FieldSpawn;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.RangerLimits;
import com.example.bubblegun.ranger.core.SplitBudget;
import com.example.bubblegun.ranger.core.SpreadModel;
import com.example.bubblegun.ranger.net.RangerImpactPayload;
import com.example.bubblegun.ultimate.world.Spills;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A ranger projectile in flight: an arrow, bolt, bubble, pearl, harpoon, star or energy bolt. The server moves it
 * and acts on its {@link ProjectileTraits} (piercing, ricochets, homing, splitting, sticking, explosions that never
 * break blocks, chains, fields, critters, starfall, portal dives, harpoon pulls); clients only draw it, by the
 * tracked {@link #visual()}, {@link #element()}, {@link #scale()}, {@link #weaponId()}, {@link #ammoId()},
 * {@link #power()} and {@link #stuck()}.
 *
 * <p>Rules every projectile keeps: it strikes one creature at most once every
 * {@link com.example.bubblegun.ranger.core.RangerLimits#REHIT_TICKS} ticks, everything it splits into is paid
 * from its shot's {@link SplitBudget}, it pops when its owner leaves, dies or changes world, and it is never saved.
 */
public class RangerProjectileEntity extends ProjectileEntity {

    private static final TrackedData<Integer> VISUAL =
            DataTracker.registerData(RangerProjectileEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> ELEMENT =
            DataTracker.registerData(RangerProjectileEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> SCALE =
            DataTracker.registerData(RangerProjectileEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<String> WEAPON =
            DataTracker.registerData(RangerProjectileEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> AMMO =
            DataTracker.registerData(RangerProjectileEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Float> POWER =
            DataTracker.registerData(RangerProjectileEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Boolean> STUCK =
            DataTracker.registerData(RangerProjectileEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    /** Hitbox half-size of a projectile of scale 1, blocks. */
    private static final double HIT_RADIUS = 0.15;
    /** A portal-diving projectile looks for its target after this many ticks. */
    private static final int PORTAL_DIVE_TICKS = 3;
    private static final double PORTAL_RANGE = 64.0;
    private static final double PORTAL_CONE_COS = Math.cos(Math.toRadians(12.0));
    private static final double PORTAL_EXIT_DISTANCE = 2.2;
    private static final float BACKSTAB_DAMAGE = 1.25f;
    private static final int PORTAL_VISUAL_TICKS = 10;
    private static final int HOMING_RETARGET_TICKS = 4;
    private static final float CONVERGE_TURN = 2.5f;
    private static final double CONVERGE_DONE_DISTANCE = 2.0;
    private static final double CONVERGE_MAX_DISTANCE = 40.0;
    private static final int MAX_PHANTOM_WALLS = 2;
    private static final double BOUNCE_KEEP = 0.8;
    /** A struck body this many blocks wide or tall looks struck like a boss to clients. */
    private static final float BIG_BODY = 2.5f;
    /** Spilled soap: puddle cells per square block of a soaking projectile's radius. */
    private static final float SPILL_PER_SQUARE = 7.0f;
    private static final double SPLIT_SPEED = 1.2;
    private static final int SPLIT_LIFETIME = 24;
    private static final double SPLIT_SEEK_RANGE = 10.0;
    private static final double MINI_SPEED = 0.8;
    private static final int MINI_LIFETIME = 30;
    private static final double MINI_SEEK_RANGE = 8.0;
    private static final double STAR_HEIGHT = 14.0;
    private static final double STAR_SPEED = 1.8;
    private static final int STAR_LIFETIME = 20;
    private static final float CHILD_KNOCKBACK = 0.05f;
    private static final float HARPOON_PULL_MAX_HEALTH = 20.0f;
    private static final double HARPOON_PULL_SPEED = 1.4;
    private static final double HARPOON_LIFT = 0.35;
    private static final double HARPOON_REEL_MAX = 2.2;

    // Server-side state; none of it is saved.
    private String weapon = "";
    @Nullable
    private AmmoKind ammo;
    private float damage;
    private ProjectileTraits traits = ProjectileTraits.NONE;
    private float gravity;
    private int lifetime = 1;
    private SplitBudget budget = SplitBudget.none();
    private int generation;
    private int pierceLeft;
    private int bouncesLeft;
    private float knockback;
    private int phantomWalls;
    private final Map<Integer, Integer> lastHit = new HashMap<>();
    private int stuckTo = -1;
    private Vec3d stuckOffset = Vec3d.ZERO;
    private int fuseLeft;
    private int homingTarget = -1;
    @Nullable
    private Vec3d convergePoint;
    private boolean dived;
    private boolean impacted;

    public RangerProjectileEntity(EntityType<? extends RangerProjectileEntity> type, World world) {
        super(type, world);
    }

    /**
     * How a projectile is launched.
     *
     * @param weaponId   the weapon that fired it
     * @param ammo       the ammunition it was fired with, or {@code null} for an extra projectile
     * @param damage     damage of a hit (everything but marks, set bonuses and critical hits already in)
     * @param gravity    blocks per tick squared
     * @param traits     what it does
     * @param visual     what it looks like
     * @param scale      its size
     * @param lifetime   ticks before it pops
     * @param knockback  knockback of a hit
     * @param power      draw or charge 0..1, for the client's glow
     * @param budget     its shot's budget for extra projectiles
     * @param generation how many splits deep it is (0 for the shot's own)
     */
    public record Launch(String weaponId, @Nullable AmmoKind ammo, float damage, float gravity,
                         ProjectileTraits traits, ProjectileVisual visual, float scale, int lifetime,
                         float knockback, float power, SplitBudget budget, int generation) {
    }

    /**
     * Fires a projectile from {@code from} with {@code velocity} (blocks per tick).
     *
     * @param aimPoint where the shooter aims (side arrows of a volley bend back to it), or {@code null}
     */
    public static RangerProjectileEntity launch(ServerWorld world, ServerPlayerEntity owner, Vec3d from,
                                                Vec3d velocity, Launch launch, @Nullable Vec3d aimPoint) {
        RangerProjectileEntity projectile = new RangerProjectileEntity(RangerEntities.PROJECTILE, world);
        projectile.setOwner(owner);
        projectile.weapon = launch.weaponId();
        projectile.ammo = launch.ammo();
        projectile.damage = launch.damage();
        projectile.traits = launch.traits();
        projectile.gravity = launch.gravity();
        projectile.lifetime = Math.max(1, launch.lifetime());
        projectile.budget = launch.budget();
        projectile.generation = launch.generation();
        projectile.pierceLeft = launch.traits().pierce();
        projectile.bouncesLeft = launch.traits().bounces();
        projectile.knockback = launch.knockback();
        projectile.convergePoint = launch.traits().converge() ? aimPoint : null;
        projectile.dataTracker.set(VISUAL, launch.visual().ordinal());
        projectile.dataTracker.set(ELEMENT, launch.traits().element().ordinal());
        projectile.dataTracker.set(SCALE, launch.scale());
        projectile.dataTracker.set(WEAPON, launch.weaponId());
        projectile.dataTracker.set(AMMO, launch.ammo() == null ? "" : launch.ammo().id());
        projectile.dataTracker.set(POWER, launch.power());
        projectile.setPosition(from);
        projectile.setVelocity(velocity);
        projectile.faceVelocity();
        world.spawnEntity(projectile);
        return projectile;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(VISUAL, ProjectileVisual.BUBBLE.ordinal());
        builder.add(ELEMENT, Element.NONE.ordinal());
        builder.add(SCALE, 1.0f);
        builder.add(WEAPON, "");
        builder.add(AMMO, "");
        builder.add(POWER, 1.0f);
        builder.add(STUCK, false);
    }

    /** What it looks like. */
    public ProjectileVisual visual() {
        return ProjectileVisual.byIndex(dataTracker.get(VISUAL));
    }

    /** Its element (its colour). */
    public Element element() {
        return Element.byIndex(dataTracker.get(ELEMENT));
    }

    /** Its size. */
    public float scale() {
        return dataTracker.get(SCALE);
    }

    /** Id of the weapon that fired it (without the namespace). */
    public String weaponId() {
        return dataTracker.get(WEAPON);
    }

    /** Id of its ammunition (without the namespace), empty for extra projectiles. */
    public String ammoId() {
        return dataTracker.get(AMMO);
    }

    /** Draw or charge 0..1 of the shot. */
    public float power() {
        return dataTracker.get(POWER);
    }

    /** Whether it is stuck to a creature or a wall, waiting to go off. */
    public boolean stuck() {
        return dataTracker.get(STUCK);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            if (!stuck()) {
                Vec3d velocity = getVelocity();
                setPosition(getX() + velocity.x, getY() + velocity.y, getZ() + velocity.z);
            }
            return;
        }
        if (!(getOwner() instanceof ServerPlayerEntity owner) || owner.isRemoved() || !owner.isAlive()
                || owner.getWorld() != world) {
            discard();
            return;
        }
        if (stuck()) {
            tickStuck(world, owner);
            return;
        }
        if (age >= lifetime) {
            RangerNetworking.impact(this, ImpactKind.EXPIRE, getPos(), getVelocity(), null, 0);
            pop(world);
            return;
        }
        ProjectileTraits.Split flight = traits.flightSplit();
        if (flight != null && age >= traits.flightSplitDelay()) {
            splitInFlight(world, owner, flight);
            return;
        }
        if (traits.turnsIntoCritters() && age >= critterDelay()) {
            hatch(world, owner, getPos(), true);
            RangerNetworking.impact(this, ImpactKind.TRANSFORM, getPos(), getVelocity(), null, 0);
            discard();
            return;
        }
        if (traits.portalDive() && !dived && age >= PORTAL_DIVE_TICKS) {
            dive(world, owner);
        }
        steer(world, owner);
        if (gravity > 0.0f) {
            setVelocity(getVelocity().add(0.0, -gravity, 0.0));
        }
        move(world, owner);
    }

    private int critterDelay() {
        int delay = Integer.MAX_VALUE;
        for (CritterSpawn critter : traits.critters()) {
            if (critter.delayTicks() > 0) {
                delay = Math.min(delay, critter.delayTicks());
            }
        }
        return delay;
    }

    // ------------------------------------------------------------------------------------------------- Flight.

    private void steer(ServerWorld world, ServerPlayerEntity owner) {
        Vec3d velocity = getVelocity();
        if (traits.homingTurn() > 0.0f) {
            LivingEntity target = homingTarget(world, owner, velocity);
            if (target != null) {
                Vec3d wanted = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0).subtract(getPos());
                velocity = turnTowards(velocity, wanted, traits.homingTurn());
            }
        }
        if (convergePoint != null) {
            Vec3d toPoint = convergePoint.subtract(getPos());
            if (toPoint.length() < CONVERGE_DONE_DISTANCE || toPoint.dotProduct(velocity) <= 0.0) {
                convergePoint = null;
            } else {
                velocity = turnTowards(velocity, toPoint, CONVERGE_TURN);
            }
        }
        setVelocity(velocity);
    }

    @Nullable
    private LivingEntity homingTarget(ServerWorld world, ServerPlayerEntity owner, Vec3d velocity) {
        Entity current = homingTarget >= 0 ? world.getEntityById(homingTarget) : null;
        boolean valid = current instanceof LivingEntity living && RangerHits.isFoe(owner, living);
        if (age % HOMING_RETARGET_TICKS != 0) {
            // Between searches it keeps its target, or flies on without one.
            return valid ? (LivingEntity) current : null;
        }
        double cos = Math.cos(Math.toRadians(traits.homingCone()));
        Vec3d direction = velocity.lengthSquared() < 1.0e-8 ? owner.getRotationVec(1.0f) : velocity.normalize();
        LivingEntity best = null;
        for (LivingEntity candidate : RangerHits.targets(world, owner, getPos(), traits.homingRange())) {
            Vec3d to = candidate.getPos().add(0.0, candidate.getHeight() * 0.5, 0.0).subtract(getPos());
            if (to.lengthSquared() < 1.0e-6 || to.normalize().dotProduct(direction) >= cos) {
                best = candidate;
                break;
            }
        }
        homingTarget = best == null ? -1 : best.getId();
        return best;
    }

    /** {@code velocity} turned towards {@code wanted} by at most {@code maxDegrees}, keeping its speed. */
    static Vec3d turnTowards(Vec3d velocity, Vec3d wanted, float maxDegrees) {
        double speed = velocity.length();
        if (speed < 1.0e-8 || wanted.lengthSquared() < 1.0e-8) {
            return velocity;
        }
        Vec3d direction = velocity.multiply(1.0 / speed);
        Vec3d target = wanted.normalize();
        double cos = MathHelper.clamp(direction.dotProduct(target), -1.0, 1.0);
        double angle = Math.acos(cos);
        double max = Math.toRadians(maxDegrees);
        if (angle <= max) {
            return target.multiply(speed);
        }
        Vec3d perpendicular = target.subtract(direction.multiply(cos));
        if (perpendicular.lengthSquared() < 1.0e-10) {
            return velocity;
        }
        Vec3d turned = direction.multiply(Math.cos(max)).add(perpendicular.normalize().multiply(Math.sin(max)));
        return turned.multiply(speed);
    }

    private void move(ServerWorld world, ServerPlayerEntity owner) {
        Vec3d from = getPos();
        Vec3d velocity = getVelocity();
        Vec3d to = from.add(velocity);
        BlockHitResult block = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, this));
        Vec3d end = block.getType() == HitResult.Type.MISS ? to : block.getPos();
        if (strikeAlong(world, owner, from, end)) {
            return;
        }
        if (block.getType() != HitResult.Type.MISS) {
            if (traits.phantom() && phantomWalls < MAX_PHANTOM_WALLS && passThrough(world, block, velocity)) {
                return;
            }
            hitBlock(world, owner, block);
            return;
        }
        setPosition(to);
        faceVelocity();
    }

    /** Through a wall one block thick: placed on its far side, true; a thicker wall stops it, false. */
    private boolean passThrough(ServerWorld world, BlockHitResult block, Vec3d velocity) {
        Vec3d beyond = block.getPos().add(velocity.normalize().multiply(1.05));
        BlockPos pos = BlockPos.ofFloored(beyond);
        if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) {
            return false;
        }
        phantomWalls++;
        setPosition(beyond);
        VisualFx.burst(world, block.getPos(), ParticleTypes.SOUL, 6, 0.2, 0.05);
        return true;
    }

    /** Strikes creatures along the way from {@code from} to {@code to}, nearest first; true if it stopped. */
    private boolean strikeAlong(ServerWorld world, ServerPlayerEntity owner, Vec3d from, Vec3d to) {
        double radius = HIT_RADIUS * scale();
        Box swept = new Box(from, to).expand(radius + 1.0);
        List<Entity> candidates = world.getOtherEntities(this, swept,
                entity -> entity instanceof LivingEntity && RangerHits.canHurt(owner, entity) && mayHit(entity));
        if (candidates.isEmpty()) {
            return false;
        }
        List<Map.Entry<LivingEntity, Vec3d>> hits = new ArrayList<>();
        for (Entity entity : candidates) {
            Box box = entity.getBoundingBox().expand(radius);
            Optional<Vec3d> point = box.contains(from) ? Optional.of(from) : box.raycast(from, to);
            point.ifPresent(at -> hits.add(Map.entry((LivingEntity) entity, at)));
        }
        hits.sort(Comparator.comparingDouble(entry -> entry.getValue().squaredDistanceTo(from)));
        for (Map.Entry<LivingEntity, Vec3d> hit : hits) {
            if (hitCreature(world, owner, hit.getKey(), hit.getValue())) {
                if (!isRemoved() && !stuck()) {
                    setPosition(hit.getValue());
                }
                return true;
            }
        }
        return false;
    }

    private boolean mayHit(Entity entity) {
        Integer last = lastHit.get(entity.getId());
        return last == null || age - last >= RangerLimits.REHIT_TICKS;
    }

    // ------------------------------------------------------------------------------------------------- Hits.

    private HitSource source(ServerWorld world, ServerPlayerEntity owner, Vec3d at) {
        return new HitSource(world, owner, this, at.subtract(getVelocity()), weapon, traits, knockback);
    }

    /** A creature is struck; true if the projectile stops (or sticks) there. */
    private boolean hitCreature(ServerWorld world, ServerPlayerEntity owner, LivingEntity target, Vec3d at) {
        lastHit.put(target.getId(), age);
        if (traits.sticky()) {
            stickTo(target, at);
            return true;
        }
        HitSource source = source(world, owner, at);
        if (RangerHits.strike(source, target, damage, true)) {
            for (LivingEntity chained : RangerHits.chain(source, target, damage)) {
                // Lightning already struck it; flying on, the projectile leaves it for the next ten ticks.
                lastHit.put(chained.getId(), age);
            }
        }
        if (traits.harpoon()) {
            reelIn(owner, target);
            impact(world, owner, at, target);
            return true;
        }
        if (pierceLeft > 0) {
            pierceLeft--;
            damage *= 1.0f - traits.pierceFalloff();
            RangerNetworking.impact(this, ImpactKind.PIERCE, at, getVelocity(), target, 0);
            return false;
        }
        impact(world, owner, at, target);
        return true;
    }

    private void hitBlock(ServerWorld world, ServerPlayerEntity owner, BlockHitResult block) {
        if (traits.harpoon()) {
            reelTo(owner, block.getPos());
            impact(world, owner, block.getPos(), null);
            return;
        }
        if (bouncesLeft > 0) {
            bouncesLeft--;
            Direction side = block.getSide();
            Vec3d normal = new Vec3d(side.getOffsetX(), side.getOffsetY(), side.getOffsetZ());
            Vec3d velocity = getVelocity();
            Vec3d reflected = velocity.subtract(normal.multiply(2.0 * velocity.dotProduct(normal)))
                    .multiply(BOUNCE_KEEP);
            setPosition(block.getPos().add(normal.multiply(0.05)));
            setVelocity(reflected);
            faceVelocity();
            RangerNetworking.impact(this, ImpactKind.RICOCHET, block.getPos(), normal, null, 0);
            VisualFx.burst(world, block.getPos(), BubbleParticles.TINY_BUBBLE, 4, 0.1, 0.05);
            RangerHits.play(world, block.getPos(), RangerSounds.HIT, 0.3f);
            return;
        }
        if (traits.sticky()) {
            setPosition(block.getPos());
            setVelocity(Vec3d.ZERO);
            stuckTo = -1;
            fuseLeft = traits.fuseTicks();
            dataTracker.set(STUCK, true);
            return;
        }
        impact(world, owner, block.getPos(), null);
    }

    private void stickTo(LivingEntity target, Vec3d at) {
        stuckTo = target.getId();
        stuckOffset = at.subtract(target.getPos());
        fuseLeft = traits.fuseTicks();
        setPosition(at);
        setVelocity(Vec3d.ZERO);
        dataTracker.set(STUCK, true);
    }

    private void tickStuck(ServerWorld world, ServerPlayerEntity owner) {
        if (stuckTo >= 0) {
            Entity target = world.getEntityById(stuckTo);
            if (target != null && target.isAlive()) {
                setPosition(target.getPos().add(stuckOffset));
            } else {
                stuckTo = -1;
            }
        }
        if (--fuseLeft <= 0) {
            impact(world, owner, getPos(), null);
        }
    }

    // ------------------------------------------------------------------------------------------------- Harpoon.

    /** A harpooned creature small enough is reeled in to the shooter. */
    private static void reelIn(ServerPlayerEntity owner, LivingEntity target) {
        if (!target.isAlive() || target.getMaxHealth() > HARPOON_PULL_MAX_HEALTH) {
            return;
        }
        Vec3d toOwner = owner.getPos().subtract(target.getPos());
        if (toOwner.lengthSquared() < 1.0) {
            return;
        }
        target.setVelocity(toOwner.normalize().multiply(HARPOON_PULL_SPEED).add(0.0, HARPOON_LIFT, 0.0));
        target.velocityModified = true;
    }

    /** A harpoon in a wall pulls the shooter to it. */
    private static void reelTo(ServerPlayerEntity owner, Vec3d anchor) {
        Vec3d toAnchor = anchor.subtract(owner.getEyePos());
        double distance = toAnchor.length();
        if (distance < 1.0) {
            return;
        }
        double speed = Math.min(HARPOON_REEL_MAX, distance * 0.25);
        owner.setVelocity(toAnchor.multiply(speed / distance).add(0.0, HARPOON_LIFT, 0.0));
        owner.velocityModified = true;
        RangerCombat.protectFromFall(owner);
    }

    // -------------------------------------------------------------------------------------- Portal dive.

    private void dive(ServerWorld world, ServerPlayerEntity owner) {
        dived = true;
        Vec3d velocity = getVelocity();
        if (velocity.lengthSquared() < 1.0e-8) {
            return;
        }
        Vec3d direction = velocity.normalize();
        LivingEntity best = null;
        double bestCos = PORTAL_CONE_COS;
        Vec3d exit = null;
        for (LivingEntity candidate : RangerHits.targets(world, owner, getPos(), PORTAL_RANGE)) {
            Vec3d to = candidate.getPos().add(0.0, candidate.getHeight() * 0.5, 0.0).subtract(getPos());
            double cos = to.lengthSquared() < 1.0e-6 ? 1.0 : to.normalize().dotProduct(direction);
            if (cos <= bestCos || !owner.canSee(candidate)) {
                continue;
            }
            Vec3d candidateExit = portalExit(world, owner, candidate, direction);
            if (candidateExit != null) {
                bestCos = cos;
                best = candidate;
                exit = candidateExit;
            }
        }
        if (best == null || exit == null) {
            return;
        }
        Vec3d center = best.getPos().add(0.0, best.getHeight() * 0.5, 0.0);
        RangerFieldEntity.open(world, owner, new FieldSpawn(FieldKind.PORTAL, 0.8f, PORTAL_VISUAL_TICKS, 0.0f),
                getPos(), 0.0f, element(), weapon, null);
        RangerFieldEntity.open(world, owner, new FieldSpawn(FieldKind.PORTAL, 0.8f, PORTAL_VISUAL_TICKS, 0.0f),
                exit, 0.0f, element(), weapon, null);
        setPosition(exit);
        setVelocity(center.subtract(exit).normalize().multiply(velocity.length()));
        faceVelocity();
        damage *= BACKSTAB_DAMAGE;
    }

    /**
     * Where the second portal opens behind {@code target}: above and beyond it as seen from the shooter, in open air
     * with a clear line to the target; {@code null} if there is no such place (the target stands against a wall).
     */
    @Nullable
    private Vec3d portalExit(ServerWorld world, ServerPlayerEntity owner, LivingEntity target, Vec3d direction) {
        Vec3d away = target.getPos().subtract(owner.getPos()).multiply(1.0, 0.0, 1.0);
        Vec3d behind = away.lengthSquared() < 1.0e-6 ? direction.multiply(1.0, 0.0, 1.0) : away.normalize();
        Vec3d exit = target.getPos().add(behind.multiply(PORTAL_EXIT_DISTANCE))
                .add(0.0, target.getHeight() * 0.8 + 0.6, 0.0);
        BlockPos block = BlockPos.ofFloored(exit);
        if (!world.getBlockState(block).getCollisionShape(world, block).isEmpty()) {
            return null;
        }
        Vec3d center = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
        HitResult line = world.raycast(new RaycastContext(exit, center, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, this));
        return line.getType() == HitResult.Type.MISS ? exit : null;
    }

    // ------------------------------------------------------------------------------- Splits and impacts.

    private Launch childLaunch(float childDamage, ProjectileTraits childTraits, ProjectileVisual visual,
                               float childScale, int childLifetime, int childGeneration) {
        return new Launch(weapon, ammo, childDamage, 0.0f, childTraits, visual, childScale, childLifetime,
                CHILD_KNOCKBACK, power(), budget, childGeneration);
    }

    private void splitInFlight(ServerWorld world, ServerPlayerEntity owner, ProjectileTraits.Split split) {
        int count = budget.grant(generation + 1, split.count());
        ProjectileTraits childTraits = traits.forChildren();
        Vec3d velocity = getVelocity();
        float yaw = (float) Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(velocity.y, velocity.horizontalLength()));
        double speed = velocity.length();
        for (int i = 0; i < count; i++) {
            float offset = SpreadModel.fanOffset(i, count, split.fanDegrees());
            Vec3d direction = Vec3d.fromPolar(pitch, yaw + offset);
            RangerProjectileEntity child = launch(world, owner, getPos(), direction.multiply(speed),
                    childLaunch(damage * split.share(), childTraits, visual(), scale() * 0.8f,
                            Math.max(1, lifetime - age), generation + 1), null);
            child.lastHit.putAll(lastHit);
        }
        VisualFx.burst(world, getPos(), BubbleParticles.IRIDESCENT_BUBBLE, 8, 0.2, 0.1);
        RangerNetworking.impact(this, ImpactKind.SPLIT, getPos(), velocity, null, 0);
        discard();
    }

    /**
     * The projectile lands, at a creature or a wall (or its fuse ran out): its explosion, fields, critters, falling
     * stars, splits, mini bubbles and inner shots, then it pops. Happens once.
     */
    private void impact(ServerWorld world, ServerPlayerEntity owner, Vec3d at, @Nullable LivingEntity struck) {
        if (impacted) {
            return;
        }
        impacted = true;
        int flags = (traits.explosionRadius() > 0.0f ? RangerImpactPayload.EXPLODED : 0)
                | (traits.hitSplit() != null ? RangerImpactPayload.SPLIT : 0);
        RangerNetworking.impact(this, impactKind(world, at, struck), at, getVelocity(), struck, flags);
        HitSource source = source(world, owner, at);
        if (traits.explosionRadius() > 0.0f) {
            // A sticky charge did no damage on contact, so its blast spares no one.
            RangerHits.explode(source, at, traits.explosionRadius(), damage * traits.explosionShare(),
                    traits.sticky() ? null : struck);
        }
        for (FieldSpawn field : traits.fields()) {
            if (field.kind() == FieldKind.TIME_MARK && struck == null) {
                continue;
            }
            RangerFieldEntity.open(world, owner, field, at, damage * field.share(), traits.element(), weapon,
                    field.kind() == FieldKind.TIME_MARK ? struck : null);
        }
        if (!dig(world, owner, at)) {
            soak(world, at);
        }
        if (traits.cataclysm() && generation == 0) {
            OceanicCataclysm.start(world, owner, at, damage, weapon, traits);
        }
        hatch(world, owner, at, false);
        starfall(world, owner, at, struck);
        splitOnHit(world, owner, at, struck);
        miniBubbles(world, owner, at, struck);
        innerShots(world, owner, at, struck);
        pop(world);
    }

    /**
     * Blows a crater where the shot's own projectile lands on the ground, if it has one ({@code traits.crater()});
     * the ground is soaked with soap once the crater is finished, so the puddles settle on its new floor.
     *
     * @return whether it dug (and so soaks later); false if it has no crater or landed with no ground right under
     */
    private boolean dig(ServerWorld world, ServerPlayerEntity owner, Vec3d at) {
        float radius = traits.crater();
        if (radius <= 0.0f || generation != 0) {
            return false;
        }
        return SoapCraters.blow(world, owner, at, radius, getUuid().getLeastSignificantBits(), () -> soak(world, at));
    }

    /**
     * Floods the ground round where it landed with soap: the mod's own puddles, and for the first projectile of a
     * shot a spill that runs out over the floor (never uphill, hollows first) and dries like any puddle.
     */
    private void soak(ServerWorld world, Vec3d at) {
        float radius = traits.soak();
        if (radius <= 0.0f) {
            return;
        }
        SoapPuddles.spread(world, at, radius);
        if (generation == 0) {
            Spills.spill(world, at.add(0.0, 0.5, 0.0), Math.round(radius * radius * SPILL_PER_SQUARE),
                    radius * 2.2);
        }
    }

    /**
     * What a landing looks like to clients: a creature (a big one counts as a boss: a boss, or any body of
     * {@link #BIG_BODY} blocks or more), water or lava, or a block.
     */
    private static ImpactKind impactKind(ServerWorld world, Vec3d at, @Nullable LivingEntity struck) {
        if (struck != null) {
            boolean boss = struck instanceof EnderDragonEntity || struck instanceof WitherEntity
                    || Math.max(struck.getWidth(), struck.getHeight()) >= BIG_BODY;
            return boss ? ImpactKind.BOSS : ImpactKind.ENTITY;
        }
        return world.getFluidState(BlockPos.ofFloored(at)).isEmpty() ? ImpactKind.BLOCK : ImpactKind.LIQUID;
    }

    /**
     * Makes the critters of its traits: in flight ({@code inFlight}) those it turns into; on a hit all of them
     * (those it would have turned into later as well, since it never will now).
     */
    private void hatch(ServerWorld world, ServerPlayerEntity owner, Vec3d at, boolean inFlight) {
        for (CritterSpawn critter : traits.critters()) {
            if (!inFlight || critter.delayTicks() > 0) {
                int count = budget.grantCritters(critter.count());
                for (int i = 0; i < count; i++) {
                    RangerCritterEntity.spawn(world, owner, critter.kind(), at, getVelocity().multiply(0.5), damage,
                            traits.element(), weapon, i);
                }
            }
        }
    }

    private void starfall(ServerWorld world, ServerPlayerEntity owner, Vec3d at, @Nullable LivingEntity struck) {
        int stars = budget.grantExtra(traits.starfall());
        Vec3d target = struck != null ? struck.getPos().add(0.0, struck.getHeight() * 0.5, 0.0) : at;
        ProjectileTraits starTraits = ProjectileTraits.builder().element(Element.CELESTIAL).build();
        for (int i = 0; i < stars; i++) {
            Vec3d from = target.add((random.nextDouble() - 0.5) * 3.0, STAR_HEIGHT, (random.nextDouble() - 0.5) * 3.0);
            launch(world, owner, from, target.subtract(from).normalize().multiply(STAR_SPEED),
                    childLaunch(damage * traits.starfallShare(), starTraits, ProjectileVisual.STAR, 1.0f,
                            STAR_LIFETIME, generation + 1), null);
        }
    }

    private void splitOnHit(ServerWorld world, ServerPlayerEntity owner, Vec3d at, @Nullable LivingEntity struck) {
        ProjectileTraits.Split split = traits.hitSplit();
        if (split == null) {
            return;
        }
        int count = budget.grant(generation + 1, split.count());
        List<LivingEntity> targets = seekTargets(world, owner, at, SPLIT_SEEK_RANGE, struck, count);
        ProjectileTraits childTraits = traits.forChildren();
        for (int i = 0; i < count; i++) {
            Vec3d direction = i < targets.size()
                    ? targets.get(i).getPos().add(0.0, targets.get(i).getHeight() * 0.5, 0.0).subtract(at).normalize()
                    : randomDirection();
            RangerProjectileEntity child = launch(world, owner, at, direction.multiply(SPLIT_SPEED),
                    childLaunch(damage * split.share(), childTraits, splitVisual(), scale() * 0.6f, SPLIT_LIFETIME,
                            generation + 1), null);
            if (struck != null) {
                child.lastHit.put(struck.getId(), child.age);
            }
        }
    }

    private void miniBubbles(ServerWorld world, ServerPlayerEntity owner, Vec3d at, @Nullable LivingEntity struck) {
        int count = budget.grantExtra(traits.miniBubbles());
        List<LivingEntity> targets = seekTargets(world, owner, at, MINI_SEEK_RANGE, struck, count);
        ProjectileTraits miniTraits = ProjectileTraits.builder().element(traits.element())
                .homing(12.0f, (float) MINI_SEEK_RANGE, 180.0f).build();
        for (int i = 0; i < count; i++) {
            Vec3d direction = i < targets.size()
                    ? targets.get(i).getPos().add(0.0, targets.get(i).getHeight() * 0.5, 0.0).subtract(at).normalize()
                    : randomDirection();
            RangerProjectileEntity mini = launch(world, owner, at, direction.multiply(MINI_SPEED),
                    childLaunch(damage * traits.miniShare(), miniTraits, ProjectileVisual.MINI_BUBBLE, 0.5f,
                            MINI_LIFETIME, generation + 1), null);
            if (struck != null) {
                mini.lastHit.put(struck.getId(), mini.age);
            }
        }
    }

    private void innerShots(ServerWorld world, ServerPlayerEntity owner, Vec3d at, @Nullable LivingEntity struck) {
        int count = budget.grantExtra(traits.innerShots());
        Vec3d velocity = getVelocity().lengthSquared() < 1.0e-6 ? owner.getRotationVec(1.0f) : getVelocity();
        for (int i = 0; i < count; i++) {
            RangerProjectileEntity inner = launch(world, owner, at.add(velocity.normalize().multiply(0.3)), velocity,
                    childLaunch(damage * traits.innerShare(), traits.forChildren(), ProjectileVisual.BUBBLE,
                            scale() * 0.7f, Math.max(1, lifetime - age), generation + 1), null);
            // It flies on past the creature its bubble burst on.
            if (struck != null) {
                inner.lastHit.put(struck.getId(), inner.age);
            }
        }
    }

    private ProjectileVisual splitVisual() {
        return switch (visual()) {
            case ARROW, BOLT, FOAM_BOLT, DRAGON_BOLT, STAR -> visual();
            // The spear's burst throws large bubbles, each with a small water core; they burst again.
            case TIDEBREAKER_SPEAR -> ProjectileVisual.GIANT_BUBBLE;
            default -> ProjectileVisual.MINI_BUBBLE;
        };
    }

    /** Up to {@code count} creatures near a point, nearest first, leaving one out. */
    private static List<LivingEntity> seekTargets(ServerWorld world, ServerPlayerEntity owner, Vec3d at,
                                                  double range, @Nullable LivingEntity except, int count) {
        List<LivingEntity> found = new ArrayList<>();
        for (LivingEntity candidate : RangerHits.targets(world, owner, at, range)) {
            if (candidate != except && found.size() < count) {
                found.add(candidate);
            }
        }
        return found;
    }

    private Vec3d randomDirection() {
        Vec3d direction = new Vec3d(random.nextDouble() - 0.5, random.nextDouble() * 0.6, random.nextDouble() - 0.5);
        return direction.lengthSquared() < 1.0e-6 ? new Vec3d(0.0, 1.0, 0.0) : direction.normalize();
    }

    /** The projectile bursts: bubbles in its element's colour and its ammunition's sound, then it is gone. */
    private void pop(ServerWorld world) {
        int color = element().color();
        VisualFx.burst(world, getPos(), BubbleParticles.GLOWING_BUBBLE.of(color), 4, 0.15, 0.08);
        VisualFx.burst(world, getPos(), BubbleParticles.BUBBLE_POP, 3, 0.1, 0.0);
        if (ammo != null && ammo.isSpecial()) {
            RangerHits.play(world, getPos(), RangerSounds.ammoHit(ammo), 0.6f);
        }
        discard();
    }

    private void faceVelocity() {
        Vec3d velocity = getVelocity();
        if (velocity.lengthSquared() < 1.0e-8) {
            return;
        }
        setYaw((float) Math.toDegrees(Math.atan2(velocity.x, velocity.z)));
        setPitch((float) Math.toDegrees(Math.atan2(velocity.y, velocity.horizontalLength())));
        prevYaw = getYaw();
        prevPitch = getPitch();
    }

    @Override
    protected boolean canHit(Entity entity) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 128.0 * 128.0;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A projectile in flight is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A projectile in flight is never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
