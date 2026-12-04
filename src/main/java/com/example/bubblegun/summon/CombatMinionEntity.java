package com.example.bubblegun.summon;

import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summoner.SummonerAccessories;
import com.example.bubblegun.summoner.SummonerSounds;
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
import net.minecraft.particle.ParticleTypes;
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
 * and its own sounds.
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
    private static final int DEATH_PARTICLES = 24;
    /** Pearl of Loyalty: minions this close to their owner take less damage. */
    private static final double LOYALTY_DISTANCE = 6.0;
    private static final float LOYALTY_GUARD = 0.8f;
    /** Overloaded Soap Battery: share of max health lost per second, and the share it never drains below. */
    private static final float OVERLOAD_DRAIN_PER_SECOND = 0.015f;
    private static final float OVERLOAD_FLOOR = 0.3f;
    /** Volatile Bubble Core: burst radius, and its damage as a flat part plus a share of the minion's health. */
    private static final double VOLATILE_RADIUS = 3.0;
    private static final float VOLATILE_FLAT_DAMAGE = 4.0f;
    private static final float VOLATILE_HEALTH_SHARE = 0.25f;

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
        if (attackCooldown > 0.0f) {
            attackCooldown -= (float) attackSpeedMultiplier;
        }
        int retarget = Math.max(2, (int) Math.round(BASE_RETARGET_INTERVAL_TICKS / responsiveness));
        if (!canFight()) {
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
        Vec3d goal = target != null ? combatGoal(owner, target) : idleGoal(owner);
        if (flies()) {
            double maxSpeed = stats().speed() * speedMultiplier * FLIGHT_SPEED_SCALE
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
            double speed = target != null ? chaseSpeed(target) : 1.0;
            getNavigation().startMovingTo(goal.x, goal.y, goal.z, speed + 0.25 * (responsiveness - 1.0));
        }
        if (target != null) {
            getLookControl().lookAt(target, 30.0f, 30.0f);
        }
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
        if (accessoryEffects.overloaded()) {
            overloadDrain();
        }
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

    /** Overloaded Soap Battery: the minion burns out a little, never below {@link #OVERLOAD_FLOOR}. */
    private void overloadDrain() {
        float floor = getMaxHealth() * OVERLOAD_FLOOR;
        if (getHealth() <= floor) {
            return;
        }
        float drain = getMaxHealth() * OVERLOAD_DRAIN_PER_SECOND * REFRESH_INTERVAL_TICKS / 20.0f;
        setHealth(Math.max(floor, getHealth() - drain));
        if (getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getBodyY(0.6), getZ(), 2,
                    getWidth() / 3, getHeight() / 3, getWidth() / 3, 0.02);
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
        PlayerEntity owner = getOwner();
        boolean guarded = accessoryEffects.loyalty() && owner != null
                && squaredDistanceTo(owner) <= LOYALTY_DISTANCE * LOYALTY_DISTANCE;
        boolean hurt = super.damage(source, guarded ? amount * LOYALTY_GUARD : amount);
        if (hurt) {
            lastHurtAge = age;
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
        PlayerEntity owner = getOwner();
        if (accessoryEffects.volatileCore() && owner != null && getWorld() instanceof ServerWorld world) {
            volatileBurst(world, owner);
        }
        if (getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.5), getZ(), DEATH_PARTICLES,
                    getWidth() / 2, getHeight() / 2, getWidth() / 2, 0.12);
            world.spawnParticles(ParticleTypes.BUBBLE_POP, getX(), getBodyY(0.5), getZ(), DEATH_PARTICLES / 2,
                    getWidth() / 2, getHeight() / 2, getWidth() / 2, 0.0);
        }
    }

    /** Volatile Bubble Core: the dying minion bursts, hurting and pushing back the enemies around it. */
    private void volatileBurst(ServerWorld world, PlayerEntity owner) {
        float damage = (VOLATILE_FLAT_DAMAGE + VOLATILE_HEALTH_SHARE * getMaxHealth())
                * (float) owner.getAttributeValue(ModAttributes.MINION_AREA_DAMAGE);
        for (LivingEntity enemy : enemiesAround(owner, getPos(), VOLATILE_RADIUS)) {
            hurt(world, owner, enemy, damage);
            Vec3d away = enemy.getPos().subtract(getPos());
            if (away.horizontalLengthSquared() > 1.0e-4) {
                enemy.takeKnockback(0.6, -away.x, -away.z);
            }
        }
        world.spawnParticles(ParticleTypes.EXPLOSION, getX(), getBodyY(0.5), getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.5), getZ(), 40, 1.2, 0.8, 1.2, 0.25);
        world.playSound(null, getX(), getY(), getZ(), SummonerSounds.VOLATILE_BURST, SoundCategory.PLAYERS,
                1.0f, 0.9f + random.nextFloat() * 0.2f);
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
