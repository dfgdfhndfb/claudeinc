package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Arm;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One of the Royal Chakrams away from the hand. Thrown, it flies out along a curve that bends to the side of the
 * hand that threw it, slowing as it reaches the end, then turns back and homes in on that hand, accelerating, in a
 * smooth arc, until the hand catches it. Sent into orbit, it circles the player, swinging out from the hand to its
 * radius, then flies back to the hand the same way. It spins all the while (drawn by its renderer) and cuts what it
 * passes: each creature once on the way out and once on the way back, and in orbit every half second at most.
 *
 * <p>The server moves it; clients only draw it. It never outlives its owner holding the chakrams, and is never
 * saved.
 */
public class ChakramEntity extends ProjectileEntity {

    /** What the chakram is doing. */
    public enum Phase {
        OUT, RETURN, ORBIT
    }

    private static final TrackedData<Boolean> OFF_HAND =
            DataTracker.registerData(ChakramEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Byte> PHASE =
            DataTracker.registerData(ChakramEntity.class, TrackedDataHandlerRegistry.BYTE);

    private static final int MAX_AGE = 400;
    private static final double CATCH_DISTANCE = 0.9;
    private static final double RETURN_ACCELERATION = 0.32;
    private static final double RETURN_MAX_SPEED = 1.7;
    private static final double RETURN_DRAG = 0.8;
    private static final double HIT_RADIUS = 0.6;
    private static final int ORBIT_REHIT_TICKS = 10;
    private static final int ORBIT_SWING_OUT_TICKS = 8;
    private static final double ORBIT_HEIGHT = 1.0;
    /** How far out the throw's curve bulges to the side, as a share of its length. */
    private static final double THROW_BEND = 0.3;

    @Nullable
    private WarriorWeaponItem weapon;
    private WarriorMove move = WarriorMove.COMBO_3;
    private float multiplier;
    private double knockback;
    // The throw: a quadratic curve from start through control to end.
    private Vec3d start = Vec3d.ZERO;
    private Vec3d control = Vec3d.ZERO;
    private Vec3d end = Vec3d.ZERO;
    private int outTicks = 1;
    // The orbit.
    private double orbitRadius;
    private double orbitSpeed;
    private double orbitAngle;
    private int orbitTicks;
    private int phaseAge;
    private final Map<UUID, Integer> struck = new HashMap<>();

    public ChakramEntity(EntityType<? extends ChakramEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    /**
     * Throws a chakram from the player's hand at what they look at.
     *
     * @param range      how far it flies before turning back, in blocks (less if it hits a wall)
     * @param ticks      how long the way out takes
     * @param multiplier its blows, in multiples of the weapon's damage
     */
    public static ChakramEntity toss(ServerWorld world, ServerPlayerEntity owner, WarriorWeaponItem weapon,
                                     WarriorMove move, boolean offHand, double range, int ticks, float multiplier,
                                     double knockback) {
        ChakramEntity chakram = create(world, owner, weapon, move, offHand, multiplier, knockback);
        Vec3d from = HandAnchor.hand(owner, offHand, 1.0f);
        Vec3d look = owner.getRotationVec(1.0f);
        Vec3d eye = owner.getEyePos();
        HitResult wall = world.raycast(new RaycastContext(eye, eye.add(look.multiply(range)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, owner));
        Vec3d to = wall.getType() == HitResult.Type.MISS ? eye.add(look.multiply(range))
                : wall.getPos().subtract(look.multiply(0.5));
        // Bend the curve out to the throwing hand's side, so the two chakrams fly apart and back.
        Vec3d right = new Vec3d(-look.z, 0.0, look.x).normalize();
        Vec3d side = right.multiply(offHand ? -1.0 : 1.0);
        if (owner.getMainArm() == Arm.LEFT) {
            side = side.negate();
        }
        double length = from.distanceTo(to);
        chakram.start = from;
        chakram.end = to;
        chakram.control = from.add(to).multiply(0.5).add(side.multiply(length * THROW_BEND));
        chakram.outTicks = Math.max(1, ticks);
        chakram.setPhase(Phase.OUT);
        world.spawnEntity(chakram);
        return chakram;
    }

    /**
     * Sends a chakram from the player's hand into orbit around them.
     *
     * @param radius     the orbit's radius
     * @param ticks      how long it circles before flying back
     * @param speed      radians per tick
     * @param angle      where on the circle it starts (radians, 0 = east)
     * @param multiplier its blows, in multiples of the weapon's damage
     */
    public static ChakramEntity orbit(ServerWorld world, ServerPlayerEntity owner, WarriorWeaponItem weapon,
                                      WarriorMove move, boolean offHand, double radius, int ticks, double speed,
                                      double angle, float multiplier, double knockback) {
        ChakramEntity chakram = create(world, owner, weapon, move, offHand, multiplier, knockback);
        chakram.orbitRadius = radius;
        chakram.orbitTicks = ticks;
        chakram.orbitSpeed = speed;
        chakram.orbitAngle = angle;
        chakram.setPhase(Phase.ORBIT);
        world.spawnEntity(chakram);
        return chakram;
    }

    private static ChakramEntity create(ServerWorld world, ServerPlayerEntity owner, WarriorWeaponItem weapon,
                                        WarriorMove move, boolean offHand, float multiplier, double knockback) {
        ChakramEntity chakram = new ChakramEntity(WarriorWeapons.CHAKRAM, world);
        chakram.setOwner(owner);
        chakram.weapon = weapon;
        chakram.move = move;
        chakram.multiplier = multiplier;
        chakram.knockback = knockback;
        chakram.dataTracker.set(OFF_HAND, offHand);
        Vec3d hand = HandAnchor.hand(owner, offHand, 1.0f);
        chakram.refreshPositionAndAngles(hand.x, hand.y, hand.z, owner.getYaw(), 0.0f);
        return chakram;
    }

    /**
     * Which of a player's chakrams are away from the hand: bit 0 the main hand's, bit 1 the off hand's.
     *
     * @param range how far around the player to look
     */
    public static int away(World world, PlayerEntity owner, double range) {
        int mask = 0;
        List<ChakramEntity> chakrams = world.getEntitiesByClass(ChakramEntity.class,
                owner.getBoundingBox().expand(range), chakram -> chakram.getOwner() == owner);
        for (ChakramEntity chakram : chakrams) {
            mask |= chakram.offHand() ? 2 : 1;
        }
        return mask;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(OFF_HAND, false);
        builder.add(PHASE, (byte) Phase.OUT.ordinal());
    }

    /** Whether this is the off hand's chakram. */
    public boolean offHand() {
        return dataTracker.get(OFF_HAND);
    }

    public Phase phase() {
        return Phase.values()[MathHelper.clamp(dataTracker.get(PHASE), 0, Phase.values().length - 1)];
    }

    private void setPhase(Phase phase) {
        dataTracker.set(PHASE, (byte) phase.ordinal());
        phaseAge = 0;
        struck.clear();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (!(getOwner() instanceof ServerPlayerEntity owner) || !owner.isAlive() || owner.getWorld() != world
                || weapon == null || owner.getMainHandStack().getItem() != weapon || age > MAX_AGE) {
            vanish(world);
            return;
        }
        Vec3d from = getPos();
        Vec3d to = switch (phase()) {
            case OUT -> flyOut(world);
            case RETURN -> flyBack(owner);
            case ORBIT -> circle(owner);
        };
        if (to == null) {
            catchIn(world, owner);
            return;
        }
        cut(world, owner, from, to);
        setVelocity(to.subtract(from));
        setPosition(to);
        phaseAge++;
        if (phase() == Phase.ORBIT && age % 2 == 0) {
            // The bubble vortex: bubbles thrown off the orbit, rising.
            world.spawnParticles(ModParticles.SOAP_BUBBLE, to.x, to.y, to.z, 1, 0.1, 0.1, 0.1, 0.03);
        }
    }

    /** The way out: along the curve, slowing at the end; turns back at the end or at a wall. */
    private Vec3d flyOut(ServerWorld world) {
        float t = Math.min(1.0f, (phaseAge + 1) / (float) outTicks);
        float eased = 1.0f - (1.0f - t) * (1.0f - t);
        Vec3d next = bezier(eased);
        HitResult wall = world.raycast(new RaycastContext(getPos(), next, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, this));
        if (wall.getType() != HitResult.Type.MISS) {
            // Glances off the wall and turns back.
            WarriorFx.burst(world, wall.getPos(), BubbleParticles.METAL_SPARK, 6, 0.1, 0.2);
            CombatWaves.send(world, CombatWaves.Kind.FLASH, wall.getPos(), getVelocity(), 0.35, 0xFFD76A, 0xFFFFFF,
                    0.8f);
            setPhase(Phase.RETURN);
            return getPos().add(getVelocity().multiply(-0.4));
        }
        if (t >= 1.0f) {
            setPhase(Phase.RETURN);
        }
        return next;
    }

    /** The way back: homing on the hand, accelerating, in a smooth arc; null once caught. */
    @Nullable
    private Vec3d flyBack(ServerPlayerEntity owner) {
        Vec3d hand = HandAnchor.hand(owner, offHand(), 1.0f);
        Vec3d toHand = hand.subtract(getPos());
        double distance = toHand.length();
        if (distance < CATCH_DISTANCE) {
            return null;
        }
        Vec3d velocity = getVelocity().multiply(RETURN_DRAG).add(toHand.multiply(RETURN_ACCELERATION / distance));
        double speed = velocity.length();
        if (speed > RETURN_MAX_SPEED) {
            velocity = velocity.multiply(RETURN_MAX_SPEED / speed);
        }
        if (velocity.length() >= distance) {
            return null;
        }
        return getPos().add(velocity);
    }

    /** The orbit: swinging out from the hand to the radius, circling, then flying back. */
    private Vec3d circle(ServerPlayerEntity owner) {
        orbitAngle += orbitSpeed;
        float swing = Math.min(1.0f, phaseAge / (float) ORBIT_SWING_OUT_TICKS);
        double radius = orbitRadius * (1.0 - (1.0 - swing) * (1.0 - swing));
        Vec3d center = owner.getPos().add(0.0, ORBIT_HEIGHT, 0.0);
        Vec3d onCircle = center.add(Math.cos(orbitAngle) * radius, Math.sin(orbitAngle * 2.0) * 0.2,
                Math.sin(orbitAngle) * radius);
        // Leaving the hand, it blends from the hand into the circle.
        Vec3d hand = HandAnchor.hand(owner, offHand(), 1.0f);
        Vec3d next = swing < 1.0f ? hand.lerp(onCircle, swing) : onCircle;
        if (phaseAge >= orbitTicks) {
            // Leaves the circle along it (the step just taken is its velocity) and curves back to the hand.
            setPhase(Phase.RETURN);
        }
        return next;
    }

    private Vec3d bezier(float t) {
        double u = 1.0 - t;
        return start.multiply(u * u).add(control.multiply(2.0 * u * t)).add(end.multiply(t * t));
    }

    /** Cuts every creature along the way from {@code from} to {@code to} that it may cut now. */
    private void cut(ServerWorld world, ServerPlayerEntity owner, Vec3d from, Vec3d to) {
        Box swept = new Box(from, to).expand(HIT_RADIUS);
        List<LivingEntity> targets = world.getEntitiesByClass(LivingEntity.class, swept,
                target -> WarriorCombat.canHurt(owner, target));
        for (LivingEntity target : targets) {
            Integer last = struck.get(target.getUuid());
            boolean again = phase() == Phase.ORBIT && last != null && age - last >= ORBIT_REHIT_TICKS;
            if (last != null && !again) {
                continue;
            }
            struck.put(target.getUuid(), age);
            if (WarriorCombat.remoteHit(owner, weapon, move, target, multiplier, knockback, from)) {
                Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
                WarriorFx.burst(world, at, BubbleParticles.SPARK_STREAK.of(0xFFD76A), 5, 0.2, 0.25);
            }
        }
    }

    /** Back in the hand. */
    private void catchIn(ServerWorld world, ServerPlayerEntity owner) {
        Vec3d hand = HandAnchor.hand(owner, offHand(), 1.0f);
        WarriorFx.burst(world, hand, WarriorFx.dust(0xFFE08A, 0.7f), 5, 0.15, 0.02);
        // Caught: a small ring of light snaps shut round the hand.
        CombatWaves.pulse(world, hand, owner.getRotationVec(1.0f), 0.45, 0x46EBDC, 0xFFD76A, 0.7f);
        if (weapon != null) {
            world.playSound(null, hand.x, hand.y, hand.z, weapon.sounds().equip(), SoundCategory.PLAYERS, 0.5f,
                    1.6f);
        }
        discard();
    }

    /** Gone without being caught (the owner left, or let go of the chakrams). */
    private void vanish(ServerWorld world) {
        WarriorFx.burst(world, getPos(), ModParticles.SOAP_BUBBLE, 8, 0.3, 0.08);
        discard();
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 64.0 * 64.0;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A chakram in flight is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A chakram in flight is never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    protected boolean canHit(Entity entity) {
        return false;
    }
}
