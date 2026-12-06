package com.example.bubblegun.summon;

import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.summoner.whip.MinionOrders;
import com.example.bubblegun.visual.CreatureFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Base of the summoner's minions, Terraria style.
 *
 * <p>A minion belongs to one player, takes one of their minion slots, cannot be hurt and never despawns on its
 * own. It stays near its owner (teleporting back when left far behind) and pops as soon as the owner is gone:
 * logged out, dead, a spectator or in another dimension. Its damage is its base damage times the owner's summon
 * damage attribute.
 *
 * <p>Targets are chosen like this: the creature the owner's weapon set them on ({@link MinionOrders#focus}),
 * whatever the owner is fighting (the entity they hit last, or the one that hit them), otherwise the nearest
 * monster around the owner. Called back, they fight nothing; guarding, only what comes near the owner.
 */
public abstract class MinionEntity extends PathAwareEntity implements SpawningCreature {

    private static final String NBT_OWNER = "MinionOwner";
    private static final String NBT_SUMMONED_AT = "SummonedAt";
    private static final String NBT_LIFE_TICKS = "LifeTicks";
    /** How often a temporary minion sheds a mote of light (ticks). */
    private static final int TEMPORARY_SPARKLE_TICKS = 8;

    /** Farther than this from the owner, the minion teleports back next to them. */
    private static final double TELEPORT_DISTANCE = 24.0;
    /** Ticks after the owner hits something during which their minions still go for it. */
    private static final int OWNER_FIGHT_MEMORY_TICKS = 200;
    /** Guarding, minions fight only what comes this close to their owner. */
    public static final double GUARD_RANGE = 5.0;
    /** Targets farther from the owner than this many times the search range are given up. */
    private static final double TARGET_LEASH_FACTOR = 1.5;

    /** The owner, synced so that the client can count the player's own minions for the HUD. */
    private static final TrackedData<Optional<UUID>> OWNER =
            DataTracker.registerData(MinionEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

    /** World time of the summon; the oldest minion makes room when the owner runs out of slots. */
    private long summonedAt;
    /** Ticks a temporary minion has left (0: a lasting minion). */
    private int lifeTicks;
    /** Server: the minion was just summoned and its appearance is still to be shown (not saved). */
    private boolean appearancePending;
    /** Client: the appearance animation. */
    private final SpawnAnimation spawnAnimation = new SpawnAnimation();

    protected MinionEntity(EntityType<? extends MinionEntity> type, World world) {
        super(type, world);
        setInvulnerable(true);
        setPersistent();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(OWNER, Optional.empty());
    }

    /** Makes {@code owner} the owner of this freshly summoned minion. */
    public void setOwner(PlayerEntity owner) {
        dataTracker.set(OWNER, Optional.of(owner.getUuid()));
        this.summonedAt = owner.getWorld().getTime();
        this.appearancePending = true;
    }

    /** Whether {@code entity} is this minion's owner; works on the client too. */
    public boolean isOwnedBy(Entity entity) {
        return dataTracker.get(OWNER).map(entity.getUuid()::equals).orElse(false);
    }

    /**
     * Makes this freshly summoned minion a temporary one: it takes no minion slot and pops after {@code ticks}.
     *
     * @throws IllegalArgumentException if {@code ticks} is not positive
     */
    public void makeTemporary(int ticks) {
        if (ticks <= 0) {
            throw new IllegalArgumentException("a temporary minion needs a positive lifetime, got " + ticks);
        }
        this.lifeTicks = ticks;
    }

    /** Whether this minion is a temporary one (summoned for a while, taking no slot). */
    public boolean isTemporary() {
        return lifeTicks > 0;
    }

    /** How many ticks a temporary minion has left (0 for a lasting one). */
    public int lifeTicksLeft() {
        return lifeTicks;
    }

    /** World time at which the minion was summoned. */
    public long getSummonedAt() {
        return summonedAt;
    }

    /** The owner if they are in this world and alive; always {@code null} on the client. */
    @Nullable
    public PlayerEntity getOwner() {
        UUID ownerId = dataTracker.get(OWNER).orElse(null);
        if (ownerId == null || !(getWorld() instanceof ServerWorld world)) {
            return null;
        }
        return world.getEntity(ownerId) instanceof PlayerEntity player && player.isAlive() && !player.isSpectator()
                ? player
                : null;
    }

    /** How many minion slots this minion takes. */
    public int slotCost() {
        return 1;
    }

    /** Called once when the minion is summoned for {@code owner}, before it enters the world. */
    protected void onSummoned(PlayerEntity owner) {
    }

    /** Damage of one hit before the owner's summon damage multiplier. */
    protected abstract float baseDamage();

    /** Damage of one hit for this owner. */
    protected float hitDamage(PlayerEntity owner) {
        return baseDamage() * (float) owner.getAttributeValue(ModAttributes.SUMMON_DAMAGE);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            spawnAnimation.tick();
            return;
        }
        if (isRemoved()) {
            return;
        }
        if (appearancePending && getWorld() instanceof ServerWorld world) {
            appearancePending = false;
            appear(world);
        }
        PlayerEntity owner = getOwner();
        if (owner == null) {
            pop();
            return;
        }
        if (lifeTicks > 0) {
            lifeTicks--;
            if (lifeTicks == 0) {
                pop();
                return;
            }
            if (lifeTicks % TEMPORARY_SPARKLE_TICKS == 0 && getWorld() instanceof ServerWorld world) {
                world.spawnParticles(ParticleTypes.END_ROD, getX(), getBodyY(0.5), getZ(), 1, getWidth() * 0.4,
                        getHeight() * 0.3, getWidth() * 0.4, 0.01);
            }
        }
        if (squaredDistanceTo(owner) > TELEPORT_DISTANCE * TELEPORT_DISTANCE) {
            refreshPositionAndAngles(owner.getX(), owner.getY() + 0.5, owner.getZ(), getYaw(), getPitch());
            getNavigation().stop();
        }
    }

    /**
     * Picks what the minion should attack, or {@code null} for nothing.
     *
     * @param range how far around the owner monsters are looked for, in blocks
     */
    @Nullable
    protected LivingEntity findTarget(PlayerEntity owner, double range) {
        // The owner's weapon orders come first: the focused creature, or nothing while called back.
        MinionOrders.Mode mode = MinionOrders.mode(owner);
        if (mode == MinionOrders.Mode.RETURN) {
            return null;
        }
        LivingEntity focus = MinionOrders.focus(owner);
        if (focus != null && isValidTarget(owner, focus, range)) {
            return focus;
        }
        if (mode == MinionOrders.Mode.GUARD) {
            return guardTarget(owner);
        }
        LivingEntity fought = owner.getAttacking();
        if (fought != null && owner.age - owner.getLastAttackTime() < OWNER_FIGHT_MEMORY_TICKS
                && isValidTarget(owner, fought, range)) {
            return fought;
        }
        LivingEntity attacker = owner.getAttacker();
        if (attacker != null && isValidTarget(owner, attacker, range)) {
            return attacker;
        }
        Box area = owner.getBoundingBox().expand(range);
        List<LivingEntity> monsters = getWorld().getEntitiesByClass(LivingEntity.class, area,
                entity -> entity instanceof Monster && isValidTarget(owner, entity, range));
        return monsters.stream().min(Comparator.comparingDouble(owner::squaredDistanceTo)).orElse(null);
    }

    /** Guarding: whoever hurt the owner, or the nearest monster that came close to them. */
    @Nullable
    private LivingEntity guardTarget(PlayerEntity owner) {
        LivingEntity attacker = owner.getAttacker();
        if (attacker != null && isValidTarget(owner, attacker, GUARD_RANGE)) {
            return attacker;
        }
        Box area = owner.getBoundingBox().expand(GUARD_RANGE);
        return getWorld().getEntitiesByClass(LivingEntity.class, area,
                        entity -> entity instanceof Monster && isValidTarget(owner, entity, GUARD_RANGE)).stream()
                .min(Comparator.comparingDouble(owner::squaredDistanceTo)).orElse(null);
    }

    /** Whether {@code target} is still worth chasing: alive, not on the owner's side and not too far away. */
    protected boolean isValidTarget(PlayerEntity owner, @Nullable LivingEntity target, double range) {
        if (target == null || !target.isAlive() || target == owner || target instanceof MinionEntity) {
            return false;
        }
        if (target instanceof TameableEntity pet && pet.isOwner(owner)) {
            return false;
        }
        double leash = range * TARGET_LEASH_FACTOR;
        return target.squaredDistanceTo(owner) <= leash * leash;
    }

    /** Bursts the minion in its own way (bubbles, foam, light...) and removes it. */
    public void pop() {
        if (getWorld() instanceof ServerWorld world) {
            CreatureFx.vanish(world, this);
        }
        discard();
    }

    /**
     * Shows the minion appearing: it swells into being on every client, with a burst in its colours. Also used
     * when a minion forms again (the kamikaze jellyfish after its burst).
     */
    protected void appear(ServerWorld world) {
        world.sendEntityStatus(this, SpawnAnimation.SPAWN_STATUS);
        CreatureFx.spawn(world, this, false);
    }

    @Override
    public void handleStatus(byte status) {
        if (status == SpawnAnimation.SPAWN_STATUS) {
            spawnAnimation.start();
        } else {
            super.handleStatus(status);
        }
    }

    @Override
    public float spawnScale(float tickDelta) {
        return spawnAnimation.scale(tickDelta);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canTakeDamage() {
        return false;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        dataTracker.get(OWNER).ifPresent(owner -> nbt.putUuid(NBT_OWNER, owner));
        nbt.putLong(NBT_SUMMONED_AT, summonedAt);
        if (lifeTicks > 0) {
            nbt.putInt(NBT_LIFE_TICKS, lifeTicks);
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(OWNER, nbt.containsUuid(NBT_OWNER) ? Optional.of(nbt.getUuid(NBT_OWNER)) : Optional.empty());
        summonedAt = nbt.getLong(NBT_SUMMONED_AT);
        lifeTicks = Math.max(0, nbt.getInt(NBT_LIFE_TICKS));
    }
}
