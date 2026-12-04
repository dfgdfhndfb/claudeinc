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

import java.util.function.Supplier;

/**
 * A shot fired by a minion: a small bubble, an electric bubble or a heavy energy bubble. It flies straight
 * (no gravity), leaves a trail of its own particles, hurts what it hits for its owner (never the owner, their
 * pets or their minions) and pops after a short while if it hits nothing.
 */
public class MinionProjectileEntity extends ThrownItemEntity {

    /** The kinds of minion shots. */
    public enum Kind {
        /** The Bubbleling's little bubble: just damage. */
        BUBBLE(() -> SummonerItems.MINION_BUBBLE, 0.0, null),
        /** The Glow Jellyfish's electric bubble: damage, a shock over time and a glow that shows the target. */
        SPARK(() -> SummonerItems.SPARK_BUBBLE, 0.0, () -> SummonerSounds.PROJECTILE_SPARK),
        /** The Crystal Guardian's heavy energy bubble: big damage that splashes around the hit. */
        CRYSTAL(() -> SummonerItems.CRYSTAL_BOLT, 1.75, () -> SummonerSounds.PROJECTILE_CRYSTAL),
        /** The Celestial Spirit's star bolt: damage that splashes a little, in a shower of sparks. */
        STAR(() -> SummonerItems.STAR_BOLT, 1.5, () -> SummonerSounds.PROJECTILE_STAR);

        private final Supplier<Item> item;
        private final double splashRadius;
        @Nullable
        private final Supplier<SoundEvent> hitSound;

        Kind(Supplier<Item> item, double splashRadius, @Nullable Supplier<SoundEvent> hitSound) {
            this.item = item;
            this.splashRadius = splashRadius;
            this.hitSound = hitSound;
        }
    }

    private static final TrackedData<Integer> KIND =
            DataTracker.registerData(MinionProjectileEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final int LIFETIME_TICKS = 40;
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
     * A shot of {@code kind} fired by {@code shooter} for {@code player}.
     *
     * @param damage       damage to what it hits directly
     * @param splashDamage damage to the others around the hit (for kinds that splash)
     */
    public MinionProjectileEntity(World world, MinionEntity shooter, PlayerEntity player, Kind kind, float damage,
                                  float splashDamage) {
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

    @Override
    protected double getGravity() {
        return 0.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            getWorld().addParticle(trail(), getX(), getY(), getZ(), 0.0, 0.0, 0.0);
        } else if (age > LIFETIME_TICKS) {
            burst();
            discard();
        }
    }

    private ParticleEffect trail() {
        return switch (getKind()) {
            case BUBBLE -> ModParticles.SOAP_BUBBLE;
            case SPARK -> ParticleTypes.ELECTRIC_SPARK;
            case CRYSTAL -> ParticleTypes.END_ROD;
            case STAR -> ParticleTypes.FIREWORK;
        };
    }

    @Override
    protected boolean canHit(Entity entity) {
        if (entity == player || entity instanceof MinionEntity) {
            return false;
        }
        if (player != null && entity instanceof TameableEntity pet && pet.isOwner(player)) {
            return false;
        }
        return super.canHit(entity);
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
        if (!(getWorld() instanceof ServerWorld world) || !(hit.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        victim.damage(world.getDamageSources().mobProjectile(this, player), damage);
        if (getKind() == Kind.SPARK) {
            victim.addStatusEffect(new StatusEffectInstance(SummonerEffects.SHOCKED, SHOCK_TICKS, 0), player);
            victim.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, GLOW_TICKS, 0), player);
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
            other.damage(world.getDamageSources().mobProjectile(this, player), splashDamage);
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
        } else if (kind == Kind.STAR) {
            world.spawnParticles(ParticleTypes.FIREWORK, getX(), getY(), getZ(), 14, 0.2, 0.2, 0.2, 0.15);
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
