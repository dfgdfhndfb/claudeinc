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
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The sickle blade of the Serpent Chainblade away from the hand, on its chain. The server moves the blade along
 * the move's path; clients draw the blade and a chain of real links hanging from the player's hand to it (see the
 * client renderer, which simulates the links).
 *
 * <ul>
 *   <li><b>Arc</b>: the chain pays out, the blade sweeps an arc around the player (sideways, or up and down in
 *       front for a vertical lash, or whole turns for a spin) at the chain's length, and the chain is pulled back
 *       in. The arc follows the player's facing as it goes. Cuts everything along the chain, each creature once.</li>
 *   <li><b>Throw</b>: the blade shoots out along the look and is hauled back. It may hook the first light creature
 *       it cuts and drag it back with it.</li>
 *   <li><b>Bind</b> (Serpent Bind): the blade flies at one creature and the chain wraps around it. The creature is
 *       slowed; a light one is then pulled to the player, a large one only slowed harder. Then the chain comes
 *       back.</li>
 * </ul>
 *
 * <p>It never outlives its owner holding the chainblade, and is never saved.
 */
public class ChainBladeEntity extends ProjectileEntity {

    /** The kind of path. */
    public enum Mode {
        ARC, THROW, BIND
    }

    private static final TrackedData<Byte> MODE =
            DataTracker.registerData(ChainBladeEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Integer> HOOKED =
            DataTracker.registerData(ChainBladeEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final int MAX_AGE = 80;
    private static final int EXTEND_TICKS = 3;
    private static final int RETRACT_TICKS = 4;
    private static final double HIT_RADIUS = 0.6;
    private static final int CHAIN_SAMPLES = 4;
    private static final double CATCH_DISTANCE = 1.0;
    private static final double REEL_SHARE = 0.35;
    private static final double REEL_MIN_SPEED = 0.6;
    private static final double BIND_SPEED = 1.5;
    private static final int BIND_FLIGHT_TICKS = 14;
    private static final int WRAP_TICKS = 12;
    private static final int PULL_START = 5;
    private static final int PULL_TICKS = 10;
    private static final double PULL_SPEED = 0.85;
    private static final double PULL_STOP_DISTANCE = 2.5;
    private static final int LIGHT_SLOW_TICKS = 50;
    private static final int HEAVY_SLOW_TICKS = 80;

    @Nullable
    private WarriorWeaponItem weapon;
    private WarriorMove move = WarriorMove.COMBO_1;
    private float multiplier;
    private double knockback;
    // Arc.
    private boolean vertical;
    private double fromAngle;
    private double toAngle;
    private double radius;
    private int sweepTicks = 1;
    private double drop;
    // Throw and bind.
    private Vec3d direction = Vec3d.ZERO;
    private double distance;
    private int outTicks = 1;
    private boolean hooks;
    private boolean returning;
    private Vec3d launchedFrom = Vec3d.ZERO;
    @Nullable
    private UUID quarry;
    private int wrapAge = -1;
    private final Set<UUID> struck = new HashSet<>();

    public ChainBladeEntity(EntityType<? extends ChainBladeEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    /**
     * Sweeps the blade around the player at the end of the chain.
     *
     * @param vertical  up and down in front (angles from level, + up) rather than sideways (+ to the left)
     * @param fromAngle where the sweep starts, radians from straight ahead
     * @param toAngle   where it ends; more than a full turn away for a spin
     * @param radius    the chain's length
     * @param ticks     how long the sweep itself takes (paying out and pulling in come on top)
     * @param drop      how far below chest height the blade runs, in blocks
     */
    public static void arc(ServerWorld world, ServerPlayerEntity owner, WarriorWeaponItem weapon, WarriorMove move,
                           boolean vertical, double fromAngle, double toAngle, double radius, int ticks, double drop,
                           float multiplier, double knockback) {
        ChainBladeEntity blade = create(world, owner, weapon, move, Mode.ARC, multiplier, knockback);
        blade.vertical = vertical;
        blade.fromAngle = fromAngle;
        blade.toAngle = toAngle;
        blade.radius = radius;
        blade.sweepTicks = Math.max(1, ticks);
        blade.drop = drop;
        world.spawnEntity(blade);
    }

    /**
     * Throws the blade out along the look and hauls it back.
     *
     * @param distance how far it flies (less if it hits a wall)
     * @param ticks    how long the way out takes
     * @param hooks    whether it hooks the first light creature it cuts and drags it back
     */
    public static void toss(ServerWorld world, ServerPlayerEntity owner, WarriorWeaponItem weapon, WarriorMove move,
                            double distance, int ticks, boolean hooks, float multiplier, double knockback) {
        ChainBladeEntity blade = create(world, owner, weapon, move, Mode.THROW, multiplier, knockback);
        blade.direction = owner.getRotationVec(1.0f);
        blade.distance = distance;
        blade.outTicks = Math.max(1, ticks);
        blade.hooks = hooks;
        world.spawnEntity(blade);
    }

    /**
     * Serpent Bind: sends the blade at a creature to wrap the chain around it (or straight ahead, as a throw, if
     * there is none).
     *
     * @param target the creature, or null
     * @param range  how far the chain reaches
     */
    public static void bind(ServerWorld world, ServerPlayerEntity owner, WarriorWeaponItem weapon, WarriorMove move,
                            @Nullable LivingEntity target, double range, float multiplier, double knockback) {
        if (target == null) {
            toss(world, owner, weapon, move, range, BIND_FLIGHT_TICKS / 2, true, multiplier, knockback);
            return;
        }
        ChainBladeEntity blade = create(world, owner, weapon, move, Mode.BIND, multiplier, knockback);
        blade.quarry = target.getUuid();
        blade.distance = range;
        world.spawnEntity(blade);
    }

    private static ChainBladeEntity create(ServerWorld world, ServerPlayerEntity owner, WarriorWeaponItem weapon,
                                           WarriorMove move, Mode mode, float multiplier, double knockback) {
        ChainBladeEntity blade = new ChainBladeEntity(WarriorWeapons.CHAIN_BLADE, world);
        blade.setOwner(owner);
        blade.weapon = weapon;
        blade.move = move;
        blade.multiplier = multiplier;
        blade.knockback = knockback;
        blade.dataTracker.set(MODE, (byte) mode.ordinal());
        Vec3d hand = HandAnchor.hand(owner, false, 1.0f);
        blade.launchedFrom = hand;
        blade.refreshPositionAndAngles(hand.x, hand.y, hand.z, owner.getYaw(), 0.0f);
        return blade;
    }

    /** Whether the player's chainblade is away from the hand (on its chain), within {@code range} blocks. */
    public static boolean away(World world, PlayerEntity owner, double range) {
        return !world.getEntitiesByClass(ChainBladeEntity.class, owner.getBoundingBox().expand(range),
                blade -> blade.getOwner() == owner).isEmpty();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(MODE, (byte) Mode.ARC.ordinal());
        builder.add(HOOKED, -1);
    }

    public Mode mode() {
        return Mode.values()[MathHelper.clamp(dataTracker.get(MODE), 0, Mode.values().length - 1)];
    }

    /** The creature the chain is wrapped around or dragging, if any (on both sides). */
    @Nullable
    public Entity hooked() {
        int id = dataTracker.get(HOOKED);
        return id < 0 ? null : getWorld().getEntityById(id);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (!(getOwner() instanceof ServerPlayerEntity owner) || !owner.isAlive() || owner.getWorld() != world
                || weapon == null || owner.getMainHandStack().getItem() != weapon || age > MAX_AGE) {
            discard();
            return;
        }
        Vec3d hand = HandAnchor.hand(owner, false, 1.0f);
        Vec3d from = getPos();
        Vec3d to = switch (mode()) {
            case ARC -> sweep(owner);
            case THROW -> throwPath(world, hand);
            case BIND -> bindPath(world, owner, hand);
        };
        if (to == null) {
            reeledIn(world, hand);
            return;
        }
        if (mode() == Mode.ARC) {
            cutAlongChain(world, owner, launchedFrom, from, hand, to);
        } else if (wrapAge < 0) {
            cutAt(world, owner, from, to);
        }
        launchedFrom = hand;
        setVelocity(to.subtract(from));
        setPosition(to);
        if (age % 2 == 0) {
            world.spawnParticles(WarriorFx.dust(0x40E8D8, 0.7f), to.x, to.y, to.z, 1, 0.05, 0.05, 0.05, 0.0);
        }
    }

    /** The arc: paying out, sweeping, pulling in; null when back in the hand. */
    @Nullable
    private Vec3d sweep(ServerPlayerEntity owner) {
        int total = EXTEND_TICKS + sweepTicks + RETRACT_TICKS;
        int t = age + 1;
        if (t >= total) {
            return null;
        }
        double length;
        double angle;
        if (t < EXTEND_TICKS) {
            float share = t / (float) EXTEND_TICKS;
            length = radius * (1.0 - (1.0 - share) * (1.0 - share));
            angle = fromAngle;
        } else if (t < EXTEND_TICKS + sweepTicks) {
            float share = (t - EXTEND_TICKS) / (float) sweepTicks;
            float eased = share * share * (3.0f - 2.0f * share);
            length = radius;
            angle = fromAngle + (toAngle - fromAngle) * eased;
        } else {
            float share = (t - EXTEND_TICKS - sweepTicks) / (float) RETRACT_TICKS;
            length = radius * (1.0 - share * share);
            angle = toAngle;
        }
        double yaw = Math.toRadians(owner.getYaw());
        Vec3d forward = new Vec3d(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3d left = new Vec3d(Math.cos(yaw), 0.0, Math.sin(yaw));
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        Vec3d along = vertical ? forward.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle)))
                : forward.multiply(Math.cos(angle)).add(left.multiply(Math.sin(angle)));
        Vec3d chest = owner.getPos().add(0.0, owner.getEyeY() - owner.getY() - 0.5, 0.0);
        return chest.add(along.multiply(length)).add(0.0, -drop * (length / Math.max(radius, 0.01)), 0.0);
    }

    /** The throw: out along the look, slowing, then reeled in; null when back in the hand. */
    @Nullable
    private Vec3d throwPath(ServerWorld world, Vec3d hand) {
        if (!returning) {
            float share = Math.min(1.0f, (age + 1) / (float) outTicks);
            float eased = 1.0f - (1.0f - share) * (1.0f - share);
            Vec3d next = hand.add(direction.multiply(distance * eased));
            HitResult wall = world.raycast(new RaycastContext(getPos(), next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, this));
            if (wall.getType() != HitResult.Type.MISS) {
                WarriorFx.burst(world, wall.getPos(), BubbleParticles.METAL_SPARK, 6, 0.1, 0.2);
                CombatWaves.send(world, CombatWaves.Kind.FLASH, wall.getPos(), getVelocity(), 0.35, 0xAA64EB,
                        0xFFFFFF, 0.8f);
                returning = true;
                return wall.getPos();
            }
            if (share >= 1.0f) {
                returning = true;
            }
            return next;
        }
        Vec3d next = reel(hand);
        if (next != null) {
            drag(next);
        }
        return next;
    }

    /** Serpent Bind: flying at the quarry, wrapped around it (slowing, maybe pulling), then reeled in. */
    @Nullable
    private Vec3d bindPath(ServerWorld world, ServerPlayerEntity owner, Vec3d hand) {
        LivingEntity target = quarry != null && world.getEntity(quarry) instanceof LivingEntity living
                && living.isAlive() ? living : null;
        if (returning || target == null) {
            returning = true;
            dataTracker.set(HOOKED, -1);
            return reel(hand);
        }
        Vec3d center = target.getPos().add(0.0, target.getHeight() * 0.55, 0.0);
        if (wrapAge < 0) {
            Vec3d toTarget = center.subtract(getPos());
            double gap = toTarget.length();
            if (gap <= target.getWidth() * 0.5 + 0.6) {
                wrap(world, owner, target);
                return center;
            }
            if (age > BIND_FLIGHT_TICKS || owner.squaredDistanceTo(target) > distance * distance) {
                returning = true;
                return reel(hand);
            }
            return getPos().add(toTarget.multiply(Math.min(BIND_SPEED, gap) / gap));
        }
        wrapAge++;
        boolean light = target.getMaxHealth() <= HeavyMoves.WEAK_HEALTH;
        if (light && wrapAge >= PULL_START && wrapAge < PULL_START + PULL_TICKS
                && target.squaredDistanceTo(owner) > PULL_STOP_DISTANCE * PULL_STOP_DISTANCE) {
            Vec3d pull = owner.getPos().subtract(target.getPos()).normalize().multiply(PULL_SPEED);
            target.setVelocity(pull.x, Math.max(0.25, pull.y), pull.z);
            target.velocityModified = true;
        }
        int hold = light ? PULL_START + PULL_TICKS : WRAP_TICKS;
        if (wrapAge >= hold) {
            returning = true;
            dataTracker.set(HOOKED, -1);
        }
        return center;
    }

    /** The chain wraps the quarry: the blade cuts it and it is slowed, a large creature harder. */
    private void wrap(ServerWorld world, ServerPlayerEntity owner, LivingEntity target) {
        wrapAge = 0;
        dataTracker.set(HOOKED, target.getId());
        WarriorCombat.remoteHit(owner, weapon, move, target, multiplier, knockback * 0.2, getPos());
        boolean light = target.getMaxHealth() <= HeavyMoves.WEAK_HEALTH;
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,
                light ? LIGHT_SLOW_TICKS : HEAVY_SLOW_TICKS, light ? 1 : 3), owner);
        Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
        WarriorFx.ring(world, at, target.getWidth() * 0.7 + 0.2, WarriorFx.dust(0x9A4BE0, 1.0f), 14, 0.0);
        if (weapon != null) {
            world.playSound(null, at.x, at.y, at.z, weapon.sounds().block(), SoundCategory.PLAYERS, 0.8f, 0.7f);
        }
    }

    /** One step of reeling the blade in towards the hand; null once it is there. */
    @Nullable
    private Vec3d reel(Vec3d hand) {
        Vec3d toHand = hand.subtract(getPos());
        double gap = toHand.length();
        if (gap < CATCH_DISTANCE) {
            return null;
        }
        double step = Math.max(REEL_MIN_SPEED, gap * REEL_SHARE);
        return step >= gap ? null : getPos().add(toHand.multiply(step / gap));
    }

    /** A hooked creature is dragged along behind the blade as it is reeled in. */
    private void drag(Vec3d bladeAt) {
        if (!(hooked() instanceof LivingEntity target) || !target.isAlive()) {
            return;
        }
        Vec3d pull = bladeAt.subtract(target.getPos().add(0.0, target.getHeight() * 0.5, 0.0));
        double gap = pull.length();
        if (gap < 0.5 || !(getOwner() instanceof PlayerEntity owner)
                || target.squaredDistanceTo(owner) < PULL_STOP_DISTANCE * PULL_STOP_DISTANCE) {
            dataTracker.set(HOOKED, -1);
            return;
        }
        Vec3d velocity = pull.multiply(Math.min(PULL_SPEED, gap) / gap);
        target.setVelocity(velocity.x, Math.max(0.15, velocity.y), velocity.z);
        target.velocityModified = true;
    }

    /**
     * Cuts everything the chain sweeps across this tick: the line from the hand to the blade, before and after.
     */
    private void cutAlongChain(ServerWorld world, ServerPlayerEntity owner, Vec3d handBefore, Vec3d bladeBefore,
                               Vec3d handAfter, Vec3d bladeAfter) {
        for (int i = 1; i <= CHAIN_SAMPLES; i++) {
            double share = i / (double) CHAIN_SAMPLES;
            Vec3d before = handBefore.lerp(bladeBefore, share);
            Vec3d after = handAfter.lerp(bladeAfter, share);
            cutAt(world, owner, before, after);
        }
    }

    /** Cuts every creature between two points that the blade has not cut yet. */
    private void cutAt(ServerWorld world, ServerPlayerEntity owner, Vec3d from, Vec3d to) {
        Box swept = new Box(from, to).expand(HIT_RADIUS);
        List<LivingEntity> targets = world.getEntitiesByClass(LivingEntity.class, swept,
                target -> WarriorCombat.canHurt(owner, target) && !struck.contains(target.getUuid()));
        for (LivingEntity target : targets) {
            struck.add(target.getUuid());
            if (!WarriorCombat.remoteHit(owner, weapon, move, target, multiplier, knockback, from)) {
                continue;
            }
            Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
            WarriorFx.burst(world, at, ModParticles.SOAP_BUBBLE, 4, 0.2, 0.1);
            if (mode() == Mode.THROW && hooks && !returning && dataTracker.get(HOOKED) < 0
                    && target.getMaxHealth() <= HeavyMoves.WEAK_HEALTH) {
                dataTracker.set(HOOKED, target.getId());
                returning = true;
            }
        }
    }

    /** Back in the hand. */
    private void reeledIn(ServerWorld world, Vec3d hand) {
        if (weapon != null) {
            world.playSound(null, hand.x, hand.y, hand.z, weapon.sounds().equip(), SoundCategory.PLAYERS, 0.4f,
                    1.4f);
        }
        discard();
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 64.0 * 64.0;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A blade on its chain is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A blade on its chain is never saved.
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
