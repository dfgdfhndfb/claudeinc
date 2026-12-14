package com.example.bubblegun.ranger.entity;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.RangerHits.HitSource;
import com.example.bubblegun.ranger.RangerSounds;
import com.example.bubblegun.ranger.RangerSummons;
import com.example.bubblegun.ranger.core.CritterKind;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.RangerLimits;
import com.example.bubblegun.ranger.core.SplitBudget;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A little bubble creature a ranger shot turned into: a bee, a foam hound, a jellyfish, a soap worm, a mimic, a
 * hydra head, the Bubble Beast, or a small energy copy of the weapon. A light entity with simple steering (no mob
 * pathfinding): it picks the nearest enemy, flies, hops or crawls to it and attacks by its {@link CritterKind},
 * then pops. The server runs it; clients draw it by its tracked {@link #kind()}, {@link #element()},
 * {@link #targetId()}, {@link #attached()} and {@link #weaponId()}.
 *
 * <p>Each player may have {@link RangerLimits#MAX_CRITTERS} at once (the oldest pops first). A critter pops when
 * its owner leaves or dies, cannot be hurt, and is never saved.
 */
public class RangerCritterEntity extends ProjectileEntity implements RangerSummons.Poppable {

    private static final TrackedData<Integer> KIND =
            DataTracker.registerData(RangerCritterEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> ELEMENT =
            DataTracker.registerData(RangerCritterEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> TARGET =
            DataTracker.registerData(RangerCritterEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> ATTACHED =
            DataTracker.registerData(RangerCritterEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<String> WEAPON =
            DataTracker.registerData(RangerCritterEntity.class, TrackedDataHandlerRegistry.STRING);

    private static final double SEEK_RANGE = 16.0;
    private static final int RETARGET_TICKS = 10;
    private static final double REACH = 0.7;
    private static final double GRAVITY = 0.08;
    private static final double HOP_UP = 0.42;
    private static final double CRAWL_STEP_UP = 0.3;
    private static final double GROUND_FRICTION = 0.6;
    private static final double AIR_DRAG = 0.9;
    private static final double FLY_STEER = 0.25;
    private static final int HOP_COOLDOWN_TICKS = 10;
    private static final double ARSENAL_RANGE = 16.0;
    private static final double ARSENAL_SHOT_SPEED = 1.6;
    private static final int ARSENAL_SHOT_LIFETIME = 20;
    private static final double ARSENAL_HOVER_HEIGHT = 1.2;
    private static final float CRITTER_KNOCKBACK = 0.15f;

    private float shotDamage;
    private int attacksLeft;
    private int attackCooldown;
    private int hopCooldown;
    private int lastTargetHit = -1;
    private int lastTargetHitAge = -1000;
    @Nullable
    private Vec3d home;

    public RangerCritterEntity(EntityType<? extends RangerCritterEntity> type, World world) {
        super(type, world);
    }

    /**
     * Makes a critter and counts it against its owner's limit.
     *
     * @param velocity   its starting velocity (the shot's)
     * @param shotDamage damage of the shot that made it (its attacks are shares of this)
     * @param index      which of several made at once (they spread out a little)
     * @return the critter, or {@code null} if its owner already made as many as they may this second
     */
    @Nullable
    public static RangerCritterEntity spawn(ServerWorld world, ServerPlayerEntity owner, CritterKind kind, Vec3d at,
                                            Vec3d velocity, float shotDamage, Element element, String weapon,
                                            int index) {
        if (!RangerSummons.allowCritter(owner.getUuid(), world.getServer().getTicks())) {
            return null;
        }
        RangerCritterEntity critter = new RangerCritterEntity(RangerEntities.CRITTER, world);
        critter.setOwner(owner);
        critter.shotDamage = Float.isFinite(shotDamage) ? Math.max(0.0f, shotDamage) : 0.0f;
        critter.attacksLeft = kind.attacks();
        critter.dataTracker.set(KIND, kind.ordinal());
        critter.dataTracker.set(ELEMENT, element.ordinal());
        critter.dataTracker.set(WEAPON, weapon);
        double angle = index * 2.4;
        Vec3d spread = new Vec3d(Math.cos(angle), 0.4, Math.sin(angle)).multiply(index == 0 ? 0.0 : 0.25);
        critter.setPosition(at.add(spread.multiply(2.0)));
        critter.setVelocity(velocity.add(spread));
        if (kind.movement() == CritterKind.Movement.HOVER) {
            critter.home = at.add(spread.multiply(4.0)).add(0.0, ARSENAL_HOVER_HEIGHT, 0.0);
        }
        world.spawnEntity(critter);
        RangerSummons.add(owner.getUuid(), RangerSummons.Kind.CRITTER, critter);
        VisualFx.burst(world, critter.getPos(), BubbleParticles.IRIDESCENT_BUBBLE, 6, 0.2, 0.05);
        return critter;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(KIND, CritterKind.BEE.ordinal());
        builder.add(ELEMENT, Element.NONE.ordinal());
        builder.add(TARGET, -1);
        builder.add(ATTACHED, false);
        builder.add(WEAPON, "");
    }

    /** Which critter it is. */
    public CritterKind kind() {
        CritterKind kind = CritterKind.byIndex(dataTracker.get(KIND));
        return kind == null ? CritterKind.BEE : kind;
    }

    /** Its element (colour). */
    public Element element() {
        return Element.byIndex(dataTracker.get(ELEMENT));
    }

    /** Entity id of the creature it goes after, or -1 (for the client to turn it that way). */
    public int targetId() {
        return dataTracker.get(TARGET);
    }

    /** Whether it clings to its target (a jellyfish stinging). */
    public boolean attached() {
        return dataTracker.get(ATTACHED);
    }

    /** Id of the weapon whose shot made it (without the namespace). */
    public String weaponId() {
        return dataTracker.get(WEAPON);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (!(getOwner() instanceof ServerPlayerEntity owner) || owner.isRemoved() || !owner.isAlive()
                || owner.getWorld() != world) {
            discard();
            return;
        }
        CritterKind kind = kind();
        if (age >= kind.lifetimeTicks() || attacksLeft <= 0) {
            end(world, owner);
            return;
        }
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        if (hopCooldown > 0) {
            hopCooldown--;
        }
        LivingEntity target = target(world, owner);
        if (attached()) {
            if (target == null) {
                dataTracker.set(ATTACHED, false);
            } else {
                setPosition(target.getPos().add(0.0, target.getHeight() * 0.8, 0.0));
                setVelocity(Vec3d.ZERO);
                attack(world, owner, target);
                return;
            }
        }
        if (kind == CritterKind.ARSENAL_GUN) {
            hover();
            if (target != null) {
                shoot(world, owner, target);
            }
            move(MovementType.SELF, getVelocity());
            return;
        }
        switch (kind.movement()) {
            case FLY -> fly(target, kind.speed());
            case HOVER -> hover();
            case HOP -> hop(target, kind.speed());
            case CRAWL -> crawl(target, kind.speed());
        }
        move(MovementType.SELF, getVelocity());
        if (target != null && closeTo(target)) {
            attack(world, owner, target);
        }
    }

    @Nullable
    private LivingEntity target(ServerWorld world, ServerPlayerEntity owner) {
        Entity current = targetId() >= 0 ? world.getEntityById(targetId()) : null;
        boolean valid = current instanceof LivingEntity living && RangerHits.isFoe(owner, living)
                && living.squaredDistanceTo(this) < SEEK_RANGE * SEEK_RANGE * 4;
        if (age % RETARGET_TICKS != 0 || attached() && valid) {
            // Between searches it keeps its target, or waits without one.
            return valid ? (LivingEntity) current : null;
        }
        List<LivingEntity> near = RangerHits.targets(world, owner, getPos(), SEEK_RANGE);
        LivingEntity best = near.isEmpty() ? null : near.get(0);
        dataTracker.set(TARGET, best == null ? -1 : best.getId());
        return best;
    }

    private boolean closeTo(LivingEntity target) {
        Vec3d nearest = RangerHits.closestPoint(target.getBoundingBox(), getPos());
        return nearest.squaredDistanceTo(getPos()) <= REACH * REACH;
    }

    private static Vec3d center(LivingEntity target) {
        return target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
    }

    private void fly(@Nullable LivingEntity target, double speed) {
        Vec3d velocity = getVelocity().multiply(AIR_DRAG);
        if (target != null) {
            Vec3d wanted = center(target).subtract(getPos());
            if (wanted.lengthSquared() > 1.0e-6) {
                velocity = velocity.add(wanted.normalize().multiply(speed * FLY_STEER));
            }
        } else {
            velocity = velocity.add(0.0, Math.sin(age * 0.3) * 0.01, 0.0);
        }
        setVelocity(capped(velocity, speed));
    }

    private void hover() {
        Vec3d anchor = home != null ? home : getPos();
        Vec3d toHome = anchor.add(0.0, Math.sin(age * 0.2) * 0.1, 0.0).subtract(getPos());
        setVelocity(getVelocity().multiply(0.6).add(toHome.multiply(0.2)));
    }

    private void hop(@Nullable LivingEntity target, double speed) {
        Vec3d velocity = getVelocity();
        if (isOnGround()) {
            velocity = velocity.multiply(GROUND_FRICTION, 1.0, GROUND_FRICTION);
            if (target != null && hopCooldown == 0) {
                Vec3d flat = target.getPos().subtract(getPos()).multiply(1.0, 0.0, 1.0);
                if (flat.lengthSquared() > 1.0e-6) {
                    velocity = flat.normalize().multiply(speed).add(0.0, HOP_UP, 0.0);
                    hopCooldown = HOP_COOLDOWN_TICKS;
                }
            }
        }
        setVelocity(velocity.add(0.0, -GRAVITY, 0.0));
    }

    private void crawl(@Nullable LivingEntity target, double speed) {
        Vec3d velocity = getVelocity().multiply(GROUND_FRICTION, 1.0, GROUND_FRICTION);
        if (target != null) {
            Vec3d flat = target.getPos().subtract(getPos()).multiply(1.0, 0.0, 1.0);
            if (flat.lengthSquared() > 1.0e-6) {
                Vec3d step = flat.normalize().multiply(speed);
                velocity = new Vec3d(step.x, velocity.y, step.z);
            }
        }
        if (horizontalCollision && isOnGround()) {
            velocity = velocity.add(0.0, CRAWL_STEP_UP, 0.0);
        }
        setVelocity(velocity.add(0.0, -GRAVITY, 0.0));
    }

    private static Vec3d capped(Vec3d velocity, double speed) {
        double length = velocity.length();
        return length > speed ? velocity.multiply(speed / length) : velocity;
    }

    private HitSource source(ServerWorld world, ServerPlayerEntity owner) {
        return new HitSource(world, owner, this, getPos(), weaponId(),
                ProjectileTraits.builder().element(element()).build(), CRITTER_KNOCKBACK);
    }

    private void attack(ServerWorld world, ServerPlayerEntity owner, LivingEntity target) {
        CritterKind kind = kind();
        if (attackCooldown > 0) {
            return;
        }
        if (target.getId() == lastTargetHit && age - lastTargetHitAge < RangerLimits.REHIT_TICKS) {
            return;
        }
        if (kind.burstRadius() > 0.0f) {
            // Hounds and the beast burst against their target.
            attacksLeft = 0;
            end(world, owner);
            return;
        }
        if (kind == CritterKind.JELLYFISH) {
            dataTracker.set(ATTACHED, true);
        }
        RangerHits.strike(source(world, owner), target, shotDamage * kind.attackShare(), false);
        RangerHits.play(world, getPos(), RangerSounds.critter(kind), 0.6f);
        lastTargetHit = target.getId();
        lastTargetHitAge = age;
        attacksLeft--;
        attackCooldown = Math.max(kind.attackIntervalTicks(), RangerLimits.REHIT_TICKS);
        if (kind.movement() == CritterKind.Movement.HOP || kind.movement() == CritterKind.Movement.FLY) {
            // Bounces back off what it bit, to come at it again.
            setVelocity(getPos().subtract(center(target)).normalize().multiply(0.3).add(0.0, 0.2, 0.0));
        }
    }

    /** An arsenal copy fires one of its bubbles. */
    private void shoot(ServerWorld world, ServerPlayerEntity owner, LivingEntity target) {
        CritterKind kind = kind();
        if (attackCooldown > 0 || target.squaredDistanceTo(this) > ARSENAL_RANGE * ARSENAL_RANGE) {
            return;
        }
        Vec3d aim = center(target).subtract(getPos());
        if (aim.lengthSquared() < 1.0e-6) {
            return;
        }
        RangerProjectileEntity.launch(world, owner, getPos(), aim.normalize().multiply(ARSENAL_SHOT_SPEED),
                new RangerProjectileEntity.Launch(weaponId(), null, shotDamage * kind.attackShare(), 0.0f,
                        ProjectileTraits.builder().element(element()).build(), ProjectileVisual.MINI_BUBBLE, 0.5f,
                        ARSENAL_SHOT_LIFETIME, 0.05f, 1.0f, SplitBudget.none(), 1), null);
        RangerHits.play(world, getPos(), RangerSounds.critter(kind), 0.5f);
        attacksLeft--;
        attackCooldown = kind.attackIntervalTicks();
    }

    /** It ends: hounds and the beast burst into a soap cloud, the rest just pop. */
    private void end(ServerWorld world, ServerPlayerEntity owner) {
        CritterKind kind = kind();
        if (kind.burstRadius() > 0.0f) {
            RangerHits.explode(source(world, owner), getPos(), kind.burstRadius(), shotDamage * kind.attackShare(),
                    null);
        }
        popEarly();
    }

    @Override
    public void popEarly() {
        if (getWorld() instanceof ServerWorld world) {
            VisualFx.burst(world, getPos(), BubbleParticles.BUBBLE_POP, 6, 0.2, 0.0);
            VisualFx.burst(world, getPos(), BubbleParticles.GLOWING_BUBBLE.of(element().color()), 4, 0.2, 0.08);
        }
        discard();
    }

    @Override
    protected boolean canHit(Entity entity) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 96.0 * 96.0;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A critter is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A critter is never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
