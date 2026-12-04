package com.example.bubblegun.summoner;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.MinionEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.function.Supplier;

/**
 * A bubble shot: fired by a minion for its owner (never hurting the owner, their pets or their minions), or by a
 * wild bubble creature (hurting only players and minions). Most kinds fly straight, lobbed ones fall in an arc;
 * each leaves a trail of its own particles and pops after a short while if it hits nothing.
 */
public class MinionProjectileEntity extends ThrownItemEntity {

    /** The kinds of minion shots. */
    public enum Kind {
        /** The Bubbleling's little bubble: just damage. */
        BUBBLE(() -> SummonerItems.MINION_BUBBLE, 0.0, 0.0, null),
        /** The Glow Jellyfish's electric bubble: damage, a shock over time and a glow that shows the target. */
        SPARK(() -> SummonerItems.SPARK_BUBBLE, 0.0, 0.0, () -> SummonerSounds.PROJECTILE_SPARK),
        /** The Crystal Guardian's heavy energy bubble: big damage that splashes around the hit. */
        CRYSTAL(() -> SummonerItems.CRYSTAL_BOLT, 1.75, 0.0, () -> SummonerSounds.PROJECTILE_CRYSTAL),
        /** The Foam Slime Bomber's lobbed glob of foam: falls in an arc and splashes, slowing what it splashes. */
        FOAM_GLOB(() -> SummonerItems.FOAM_GLOB, 2.0, FOAM_GLOB_GRAVITY, () -> SummonerSounds.PROJECTILE_FOAM),
        /** The Astral Guardian's rainbow shot: heavy magic damage to one target. */
        RAINBOW(() -> SummonerItems.RAINBOW_BOLT, 0.0, 0.0, () -> SummonerSounds.PROJECTILE_RAINBOW);

        private final Supplier<Item> item;
        private final double splashRadius;
        private final double gravity;
        @Nullable
        private final Supplier<SoundEvent> hitSound;

        Kind(Supplier<Item> item, double splashRadius, double gravity, @Nullable Supplier<SoundEvent> hitSound) {
            this.item = item;
            this.splashRadius = splashRadius;
            this.gravity = gravity;
            this.hitSound = hitSound;
        }

        /** Downward pull per tick; 0 for shots that fly straight. */
        public double gravity() {
            return gravity;
        }
    }

    /** Gravity of a lobbed foam glob, blocks per tick squared. */
    public static final double FOAM_GLOB_GRAVITY = 0.05;

    private static final TrackedData<Integer> KIND =
            DataTracker.registerData(MinionProjectileEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final int LIFETIME_TICKS = 40;
    /** Lobbed shots fly longer. */
    private static final int LOB_LIFETIME_TICKS = 80;
    private static final int FOAM_SLOW_TICKS = 50;
    private static final int SHOCK_TICKS = 60;
    private static final int GLOW_TICKS = 80;

    private float damage;
    private float splashDamage;
    @Nullable
    private PlayerEntity player;

    public MinionProjectileEntity(EntityType<? extends MinionProjectileEntity> type, World world) {
        super(type, world);
    }

    /**
     * A shot of {@code kind} fired by {@code shooter}: a minion firing for {@code player}, or a wild creature
     * ({@code player} {@code null}).
     *
     * @param damage       damage to what it hits directly
     * @param splashDamage damage to the others around the hit (for kinds that splash)
     */
    public MinionProjectileEntity(World world, LivingEntity shooter, @Nullable PlayerEntity player, Kind kind,
                                  float damage, float splashDamage) {
        super(SummonerEntities.MINION_PROJECTILE, shooter, world);
        this.player = player;
        this.damage = damage;
        this.splashDamage = splashDamage;
        dataTracker.set(KIND, kind.ordinal());
        setItem(new ItemStack(kind.item.get()));
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(KIND, 0);
    }

    /** What kind of shot this is. */
    public Kind getKind() {
        return Kind.values()[MathHelper.clamp(dataTracker.get(KIND), 0, Kind.values().length - 1)];
    }

    /** Aims the shot at a point. */
    public void aimAt(Vec3d target, float speed) {
        Vec3d direction = target.subtract(getPos());
        setVelocity(direction.x, direction.y, direction.z, speed, 0.0f);
    }

    @Override
    protected Item getDefaultItem() {
        return SummonerItems.MINION_BUBBLE;
    }

    /**
     * Lobs the shot in an arc that lands on {@code target}, crossing the horizontal distance at
     * {@code horizontalSpeed} blocks per tick under its kind's gravity.
     */
    public void lobAt(Vec3d target, double horizontalSpeed) {
        Vec3d offset = target.subtract(getPos());
        double horizontal = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
        double ticks = Math.max(1.0, horizontal / Math.max(0.05, horizontalSpeed));
        double gravity = getKind().gravity();
        setVelocity(new Vec3d(offset.x / ticks, offset.y / ticks + 0.5 * gravity * ticks, offset.z / ticks));
    }

    @Override
    protected double getGravity() {
        return getKind().gravity();
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            getWorld().addParticle(trail(), getX(), getY(), getZ(), 0.0, 0.0, 0.0);
        } else if (age > (getKind().gravity() > 0.0 ? LOB_LIFETIME_TICKS : LIFETIME_TICKS)) {
            burst();
            discard();
        }
    }

    private ParticleEffect trail() {
        return switch (getKind()) {
            case BUBBLE -> ModParticles.SOAP_BUBBLE;
            case SPARK -> ParticleTypes.ELECTRIC_SPARK;
            case CRYSTAL -> ParticleTypes.END_ROD;
            case FOAM_GLOB -> ParticleTypes.CLOUD;
            case RAINBOW -> new DustParticleEffect(rainbowColour(), 1.0f);
        };
    }

    /** A colour running around the rainbow over the shot's flight. */
    private Vector3f rainbowColour() {
        int rgb = MathHelper.hsvToRgb(MathHelper.fractionalPart(age * 0.07f), 0.65f, 1.0f);
        return new Vector3f(((rgb >> 16) & 0xFF) / 255.0f, ((rgb >> 8) & 0xFF) / 255.0f, (rgb & 0xFF) / 255.0f);
    }

    @Override
    protected boolean canHit(Entity entity) {
        if (player == null) {
            // A wild creature's shot: only players and minions are its enemies.
            return (entity instanceof PlayerEntity || entity instanceof MinionEntity) && super.canHit(entity);
        }
        if (entity == player || entity instanceof MinionEntity) {
            return false;
        }
        if (player != null && entity instanceof TameableEntity pet && pet.isOwner(player)) {
            return false;
        }
        return super.canHit(entity);
    }

    /** Who the shot's damage is credited to: the minion's owner, or the wild creature that fired it. */
    @Nullable
    private LivingEntity attacker() {
        if (player != null) {
            return player;
        }
        return getOwner() instanceof LivingEntity shooter ? shooter : null;
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
        if (!(getWorld() instanceof ServerWorld world) || !(hit.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        victim.damage(world.getDamageSources().mobProjectile(this, attacker()), damage);
        if (getKind() == Kind.SPARK) {
            victim.addStatusEffect(new StatusEffectInstance(SummonerEffects.SHOCKED, SHOCK_TICKS, 0), attacker());
            victim.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, GLOW_TICKS, 0), attacker());
        }
    }

    @Override
    protected void onCollision(HitResult hit) {
        super.onCollision(hit);
        if (!getWorld().isClient()) {
            splash(hit.getPos());
            burst();
            discard();
        }
    }

    /** Hurts the others around the hit, for kinds that splash. */
    private void splash(Vec3d at) {
        double radius = getKind().splashRadius;
        if (radius <= 0.0 || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        Box area = Box.of(at, radius * 2, radius * 2, radius * 2);
        for (LivingEntity other : world.getEntitiesByClass(LivingEntity.class, area,
                entity -> entity.isAlive() && canHit(entity) && entity.squaredDistanceTo(at) <= radius * radius)) {
            other.damage(world.getDamageSources().mobProjectile(this, attacker()), splashDamage);
            if (getKind() == Kind.FOAM_GLOB) {
                other.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, FOAM_SLOW_TICKS, 0), attacker());
            }
            Vec3d push = other.getPos().subtract(at).multiply(1.0, 0.0, 1.0);
            if (push.lengthSquared() > 1.0e-4) {
                other.takeKnockback(0.4, -push.x, -push.z);
            }
        }
    }

    /** The pop: particles in the kind's style and its sound. */
    private void burst() {
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        Kind kind = getKind();
        world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getY(), getZ(), kind == Kind.CRYSTAL ? 18 : 6,
                0.15, 0.15, 0.15, 0.08);
        world.spawnParticles(ParticleTypes.BUBBLE_POP, getX(), getY(), getZ(), 4, 0.1, 0.1, 0.1, 0.0);
        if (kind == Kind.SPARK) {
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 8, 0.2, 0.2, 0.2, 0.2);
        } else if (kind == Kind.CRYSTAL) {
            world.spawnParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 10, 0.2, 0.2, 0.2, 0.12);
        } else if (kind == Kind.FOAM_GLOB) {
            world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getY(), getZ(), 24, 1.0, 0.3, 1.0, 0.12);
            world.spawnParticles(ParticleTypes.SPLASH, getX(), getY(), getZ(), 30, 1.0, 0.2, 1.0, 0.3);
        } else if (kind == Kind.RAINBOW) {
            world.spawnParticles(ParticleTypes.FIREWORK, getX(), getY(), getZ(), 12, 0.2, 0.2, 0.2, 0.15);
        }
        if (kind.hitSound != null) {
            world.playSound(null, getX(), getY(), getZ(), kind.hitSound.get(), SoundCategory.PLAYERS, 0.7f,
                    0.9f + random.nextFloat() * 0.2f);
        }
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
