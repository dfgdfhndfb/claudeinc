package com.example.bubblegun.summon;

import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.summoner.SummonerAccessories;
import com.example.bubblegun.summoner.whip.MinionMarks;
import com.example.bubblegun.summoner.whip.MinionOrders;
import com.example.bubblegun.visual.CreatureFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Base of the summoner's battle minions: unlike the first minions they can be hurt and killed. Each kind has
 * its own {@link MinionStats} (health, damage, speed, attack speed, ranges, slot cost, healing) multiplied by the
 * owner's minion attributes, its own way of fighting ({@link #attack}) and of moving ({@link #combatGoal}),
 * and its own sounds. The owner's summoner weapons can command them ({@link MinionOrders}: a focus, a
 * synchronized strike, guarding, calling back, a formation, buffs), and the marks those weapons leave on
 * creatures make the minions attack them faster ({@link MinionMarks}).
 *
 * <p>The base class does the common work on the server: keeping stats in step with the owner's accessories,
 * finding targets, steering (flying minions glide through the air and never get stuck in blocks; walking ones use
 * the path finder and are teleported along when left behind), timing attacks, healing when left alone, and the
 * attack animation signal for clients. Minions ignore damage from their owner and from the owner's other
 * minions, and never take fall damage.
 */
public abstract class CombatMinionEntity extends MinionEntity implements AnimatedCreature {

    private static final int REFRESH_INTERVAL_TICKS = 20;
    /** A minion that was not hurt for this long starts healing. */
    private static final int CALM_TICKS = 60;
    private static final int BASE_RETARGET_INTERVAL_TICKS = 20;
    /** Flying minions: velocity kept per tick, and how strongly they are pulled to their goal. */
    private static final double FLIGHT_DRAG = 0.8;
    private static final double FLIGHT_PULL = 0.12;
    /** A flying minion's top speed per point of its speed stat, in blocks per tick. */
    private static final double FLIGHT_SPEED_SCALE = 2.0;
    /** Ordered positions round the owner: in formation, and gathered (guarding or called back). */
    public static final double FORMATION_RADIUS = 2.6;
    public static final double GATHER_RADIUS = 1.4;
    private static final double GOLDEN_ANGLE = 2.399963;
    /** Conductor's Whistle: farther than this from their owner, idle minions hurry back... */
    private static final double RETURN_DISTANCE = 6.0;
    /** ...this much faster. */
    private static final double RETURN_BOOST = 1.5;

    @Nullable
    private LivingEntity target;
    private float attackCooldown;
    private int lastHurtAge = -CALM_TICKS;
    /** The owner's accessory effects on minions, refreshed with the stats. */
    private SummonerAccessories.MinionEffects accessoryEffects = SummonerAccessories.MinionEffects.NONE;
    private double speedMultiplier = 1.0;
    private double attackSpeedMultiplier = 1.0;
    private double rangeMultiplier = 1.0;
    private double responsiveness = 1.0;
    /** The owner's last synchronized strike this minion answered (see {@link MinionOrders#syncStrike}). */
    private long answeredSyncStrike = Long.MIN_VALUE;
    /** Client only: the attack and special animations. */
    private final ActionAnimations animations = new ActionAnimations();

    protected CombatMinionEntity(EntityType<? extends CombatMinionEntity> type, World world) {
        super(type, world);
        setInvulnerable(false);
        if (flies()) {
            setNoGravity(true);
            this.noClip = true;
        }
    }

    /** Attributes every battle minion starts with; health and speed are set from its stats when summoned. */
    public static DefaultAttributeContainer.Builder createCombatAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_FLYING_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48.0)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.0);
    }

    /** This kind's characteristics. */
    public abstract MinionStats stats();

    /** Whether this kind flies (glides through the air and through blocks) instead of walking. */
    protected abstract boolean flies();

    /** Sound of an attack. */
    protected abstract SoundEvent attackSound();

    /**
     * Attacks the target once; called when the attack is ready and the target is within attack range.
     *
     * @return whether an attack happened (it then waits for the next one)
     */
    protected abstract boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target);

    /** Where the minion wants to be while fighting {@code target}: by default right at it (melee). */
    protected Vec3d combatGoal(PlayerEntity owner, LivingEntity target) {
        return target.getPos().add(0.0, flies() ? target.getHeight() * 0.6 : 0.0, 0.0);
    }

    /** Where the minion wants to be without a target: by default circling near the owner. */
    protected Vec3d idleGoal(PlayerEntity owner) {
        double angle = age * 0.04 + getId() * 1.7;
        double height = flies() ? owner.getHeight() + 0.4 : 0.0;
        return owner.getPos().add(Math.cos(angle) * 1.8, height, Math.sin(angle) * 1.8);
    }

    /** Whether the minion wants to fight right now; while not, it stays by its owner. */
    protected boolean canFight() {
        return true;
    }

    /** Walking minions: how fast they chase {@code target}, as a multiple of their speed. */
    protected double chaseSpeed(LivingEntity target) {
        return 1.0;
    }

    /** A point {@code distance} blocks from {@code target}, on the minion's side and a little above it. */
    protected Vec3d standOff(LivingEntity target, double distance, double height) {
        Vec3d away = getPos().subtract(target.getPos()).multiply(1.0, 0.0, 1.0);
        Vec3d direction = away.lengthSquared() > 1.0e-4 ? away.normalize() : new Vec3d(1.0, 0.0, 0.0);
        return target.getPos().add(direction.multiply(distance)).add(0.0, target.getHeight() * 0.5 + height, 0.0);
    }

    @Override
    public int slotCost() {
        return stats().slotCost();
    }

    @Override
    protected float baseDamage() {
        return stats().damage();
    }

    @Override
    protected void onSummoned(PlayerEntity owner) {
        refreshStats(owner);
        setHealth(getMaxHealth());
        answeredSyncStrike = MinionOrders.syncStrikeTime(owner);
    }

    /** Attack cooldown points left before the next attack may land (0 when ready). */
    protected float attackCooldownLeft() {
        return Math.max(0.0f, attackCooldown);
    }

    /** The current target, or {@code null}. */
    @Nullable
    protected LivingEntity getCombatTarget() {
        return target;
    }

    /** How far around the owner this minion looks for enemies, with the owner's range multiplier. */
    protected double detectRange() {
        return stats().detectRange() * rangeMultiplier;
    }

    /** Damage of one hit for this owner; area attacks also get the owner's area damage multiplier. */
    protected float hitDamage(PlayerEntity owner, boolean area) {
        float damage = hitDamage(owner);
        return area ? damage * (float) owner.getAttributeValue(ModAttributes.MINION_AREA_DAMAGE) : damage;
    }

    /** Hurts {@code victim} as this minion's attack, credited to the owner. */
    protected boolean hurt(ServerWorld world, PlayerEntity owner, LivingEntity victim, float amount) {
        return victim.damage(world.getDamageSources().mobProjectile(this, owner), amount);
    }

    /**
     * Enemies within {@code radius} of {@code center}: monsters, plus whoever the minion or its owner is fighting,
     * never the owner's side; nearest first.
     */
    protected List<LivingEntity> enemiesAround(PlayerEntity owner, Vec3d center, double radius) {
        LivingEntity fought = owner.getAttacking();
        LivingEntity attacker = owner.getAttacker();
        List<LivingEntity> enemies = new ArrayList<>(getWorld().getEntitiesByClass(LivingEntity.class,
                Box.of(center, radius * 2.0, radius * 2.0, radius * 2.0),
                entity -> entity.squaredDistanceTo(center) <= radius * radius
                        && (entity instanceof Monster || entity == target || entity == fought || entity == attacker)
                        && isValidTarget(owner, entity, detectRange())));
        enemies.sort(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(center)));
        return enemies;
    }

    /** Tells clients to play the special ability animation. */
    protected void playSpecialAnimation() {
        getWorld().sendEntityStatus(this, ActionAnimations.SPECIAL_STATUS);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        PlayerEntity owner = getOwner();
        if (owner == null || !(getWorld() instanceof ServerWorld world) || isDead()) {
            return;
        }
        if (age % REFRESH_INTERVAL_TICKS == 0) {
            refreshStats(owner);
        }
        heal(owner);
        // A synchronized strike from the owner's weapon makes the next attack ready at once.
        long syncStrike = MinionOrders.syncStrikeTime(owner);
        if (syncStrike > answeredSyncStrike) {
            answeredSyncStrike = syncStrike;
            attackCooldown = 0.0f;
        }
        if (attackCooldown > 0.0f) {
            attackCooldown -= (float) (attackSpeedMultiplier * MinionOrders.attackSpeedMultiplier(owner)
                    * MinionMarks.attackSpeedFactor(owner, target));
        }
        int retarget = Math.max(2, (int) Math.round(BASE_RETARGET_INTERVAL_TICKS / responsiveness));
        if (!canFight() || MinionOrders.mode(owner) == MinionOrders.Mode.RETURN) {
            target = null;
        } else if (!isValidTarget(owner, target, detectRange()) || age % retarget == 0) {
            target = findTarget(owner, detectRange());
        }
        steer(owner);
        if (target != null && attackCooldown <= 0.0f && inAttackRange(target) && attack(world, owner, target)) {
            attackCooldown = stats().attackInterval();
            world.sendEntityStatus(this, ActionAnimations.ATTACK_STATUS);
            world.playSound(null, getX(), getY(), getZ(), attackSound(), SoundCategory.PLAYERS, 0.8f,
                    0.9f + random.nextFloat() * 0.2f);
        }
    }

    /** Whether {@code victim} is close enough to attack (from box edge to box edge). */
    protected boolean inAttackRange(LivingEntity victim) {
        return getBoundingBox().expand(stats().attackRange()).intersects(victim.getBoundingBox());
    }

    private void steer(PlayerEntity owner) {
        Vec3d goal = target != null ? combatGoal(owner, target) : orderedGoal(owner);
        boolean hurryBack = target == null && accessoryEffects.fastReturn()
                && squaredDistanceTo(owner) > RETURN_DISTANCE * RETURN_DISTANCE;
        double returnBoost = hurryBack ? RETURN_BOOST : 1.0;
        if (flies()) {
            double maxSpeed = stats().speed() * speedMultiplier * MinionOrders.speedMultiplier(owner)
                    * FLIGHT_SPEED_SCALE * returnBoost
                    * (target == null ? 1.0 : 1.0 + 0.2 * responsiveness);
            Vec3d toGoal = goal.subtract(getPos());
            double distance = toGoal.length();
            Vec3d velocity = getVelocity().multiply(FLIGHT_DRAG);
            if (distance > 1.0e-3) {
                velocity = velocity.add(toGoal.multiply(Math.min(distance, 1.0) * FLIGHT_PULL / distance));
            }
            if (velocity.length() > maxSpeed) {
                velocity = velocity.normalize().multiply(maxSpeed);
            }
            setVelocity(velocity);
            if (velocity.horizontalLengthSquared() > 1.0e-4) {
                float yaw = (float) (MathHelper.atan2(velocity.z, velocity.x) * MathHelper.DEGREES_PER_RADIAN) - 90.0f;
                setYaw(yaw);
                setBodyYaw(yaw);
                setHeadYaw(yaw);
            }
        } else if (age % 5 == 0 || getNavigation().isIdle()) {
            double speed = target != null ? chaseSpeed(target) : returnBoost;
            getNavigation().startMovingTo(goal.x, goal.y, goal.z, (speed + 0.25 * (responsiveness - 1.0))
                    * MinionOrders.speedMultiplier(owner));
        }
        if (target != null) {
            getLookControl().lookAt(target, 30.0f, 30.0f);
        }
    }

    /**
     * Where to be without a target, as the owner's orders say: gathered close round them when called back or
     * guarding, in a wide ring round them in formation, otherwise wherever the minion likes ({@link #idleGoal}).
     */
    private Vec3d orderedGoal(PlayerEntity owner) {
        MinionOrders.Mode mode = MinionOrders.mode(owner);
        if (mode == MinionOrders.Mode.FREE) {
            return idleGoal(owner);
        }
        boolean ring = mode == MinionOrders.Mode.FORMATION;
        // Spread round the owner by the golden angle, so any number of minions share the ring evenly.
        double angle = getId() * GOLDEN_ANGLE + age * (ring ? 0.05 : 0.02);
        double radius = ring ? FORMATION_RADIUS : GATHER_RADIUS;
        double height = flies() ? owner.getHeight() + (ring ? 0.8 : 0.3) : 0.0;
        return owner.getPos().add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    private void heal(PlayerEntity owner) {
        if (age - lastHurtAge < CALM_TICKS || age % 20 != 0 || getHealth() >= getMaxHealth()) {
            return;
        }
        heal(stats().regeneration() * (float) owner.getAttributeValue(ModAttributes.MINION_REGENERATION));
    }

    /** Applies the owner's current minion multipliers to health, speed and the timing values. */
    private void refreshStats(PlayerEntity owner) {
        accessoryEffects = SummonerAccessories.effectsOf(owner);
        MinionStats stats = stats();
        speedMultiplier = owner.getAttributeValue(ModAttributes.MINION_SPEED);
        attackSpeedMultiplier = owner.getAttributeValue(ModAttributes.MINION_ATTACK_SPEED);
        rangeMultiplier = owner.getAttributeValue(ModAttributes.MINION_RANGE);
        responsiveness = owner.getAttributeValue(ModAttributes.MINION_RESPONSIVENESS);
        setBase(EntityAttributes.GENERIC_MOVEMENT_SPEED, stats.speed() * speedMultiplier);
        setBase(EntityAttributes.GENERIC_FLYING_SPEED, stats.speed() * speedMultiplier);
        double maxHealth = stats.health() * owner.getAttributeValue(ModAttributes.MINION_HEALTH);
        float share = getMaxHealth() > 0.0f ? getHealth() / getMaxHealth() : 1.0f;
        if (Math.abs(maxHealth - getMaxHealth()) > 1.0e-3) {
            setBase(EntityAttributes.GENERIC_MAX_HEALTH, maxHealth);
            setHealth((float) maxHealth * share);
        }
    }

    private void setBase(RegistryEntry<EntityAttribute> attribute, double value) {
        EntityAttributeInstance instance = getAttributeInstance(attribute);
        if (instance != null && instance.getBaseValue() != value) {
            instance.setBaseValue(value);
        }
    }

    @Override
    public boolean canTakeDamage() {
        return !isDead();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        Entity attacker = source.getAttacker();
        if (attacker != null && (isOwnedBy(attacker)
                || attacker instanceof MinionEntity minion && sameOwner(minion))) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    private boolean sameOwner(MinionEntity other) {
        PlayerEntity owner = getOwner();
        return owner != null && other.isOwnedBy(owner);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        boolean hurt = super.damage(source, amount);
        if (hurt) {
            lastHurtAge = age;
            if (isAlive() && getWorld() instanceof ServerWorld world) {
                CreatureFx.hurt(world, this);
            }
        }
        return hurt;
    }

    @Override
    public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource damageSource) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld world) {
            CreatureFx.deathStart(world, this);
        }
    }

    @Override
    protected void updatePostDeath() {
        super.updatePostDeath();
        if (deathTime == CreatureFx.FINAL_DEATH_TICK && getWorld() instanceof ServerWorld world) {
            CreatureFx.vanish(world, this);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            animations.tick();
        }
    }

    @Override
    public void handleStatus(byte status) {
        if (!animations.handleStatus(status)) {
            super.handleStatus(status);
        }
    }

    @Override
    public float attackProgress(float tickDelta) {
        return animations.attack(tickDelta);
    }

    @Override
    public float specialProgress(float tickDelta) {
        return animations.special(tickDelta);
    }

    @Override
    public float deathProgress(float tickDelta) {
        return ActionAnimations.death(isDead(), deathTime, tickDelta);
    }

    @Override
    public float hurtProgress(float tickDelta) {
        return ActionAnimations.hurt(hurtTime, tickDelta);
    }
}
