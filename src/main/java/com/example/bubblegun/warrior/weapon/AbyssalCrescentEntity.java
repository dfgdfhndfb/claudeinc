package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.warrior.WarriorConfig;
import com.example.bubblegun.warrior.WarriorFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Abyssal Crescent: the Abyssal Glaive's special, a crescent of abyssal energy that flies straight ahead,
 * cutting through every creature in its path (each once) and bursting in a wave of soap bubbles where it hits.
 * It fades after a set distance or bursts on a wall. Its width is synced, so a master's bigger crescent also
 * looks bigger.
 */
public class AbyssalCrescentEntity extends ProjectileEntity {

    private static final TrackedData<Float> WIDTH =
            DataTracker.registerData(AbyssalCrescentEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final int LIFETIME_TICKS = 18;
    private static final float SPEED = 1.25f;
    private static final double HALF_HEIGHT = 0.8;
    private static final float DEFAULT_WIDTH = 3.0f;

    private float damage;
    @Nullable
    private SoundEvent hitSound;
    private final Set<UUID> struck = new HashSet<>();

    public AbyssalCrescentEntity(EntityType<? extends AbyssalCrescentEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
    }

    /**
     * A crescent flying where the player looks (kept level).
     *
     * @param width    how wide it cuts, in blocks
     * @param damage   damage to each creature it cuts
     * @param hitSound played where it cuts something
     */
    public static AbyssalCrescentEntity launch(ServerWorld world, PlayerEntity owner, float width, float damage,
                                               SoundEvent hitSound) {
        AbyssalCrescentEntity crescent = new AbyssalCrescentEntity(WarriorWeapons.ABYSSAL_CRESCENT, world);
        crescent.setOwner(owner);
        crescent.damage = damage;
        crescent.hitSound = hitSound;
        crescent.dataTracker.set(WIDTH, width);
        Vec3d look = owner.getRotationVec(1.0f).multiply(1.0, 0.25, 1.0).normalize();
        crescent.refreshPositionAndAngles(owner.getX() + look.x, owner.getBodyY(0.6), owner.getZ() + look.z,
                owner.getYaw(), 0.0f);
        crescent.setVelocity(look.multiply(SPEED));
        world.spawnEntity(crescent);
        return crescent;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(WIDTH, DEFAULT_WIDTH);
    }

    /** How wide the crescent is, in blocks. */
    public float crescentWidth() {
        return dataTracker.get(WIDTH);
    }

    @Override
    public void tick() {
        super.tick();
        Vec3d velocity = getVelocity();
        Vec3d from = getPos();
        Vec3d to = from.add(velocity);
        if (!getWorld().isClient()) {
            BlockHitResult wall = getWorld().raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, this));
            cut(from, wall.getType() == HitResult.Type.MISS ? to : wall.getPos());
            if (wall.getType() != HitResult.Type.MISS || age >= LIFETIME_TICKS) {
                burst(wall.getType() == HitResult.Type.MISS ? to : wall.getPos());
                discard();
                return;
            }
        } else {
            trail();
        }
        setPosition(to);
    }

    /** Hurts every creature in the crescent's sweep from {@code from} to {@code to} that it has not cut yet. */
    private void cut(Vec3d from, Vec3d to) {
        if (!(getWorld() instanceof ServerWorld world) || !(getOwner() instanceof PlayerEntity owner)) {
            return;
        }
        double halfWidth = crescentWidth() / 2.0;
        Box swept = new Box(from, to).expand(halfWidth, HALF_HEIGHT, halfWidth);
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, swept, this::canCut)) {
            if (!struck.add(target.getUuid())) {
                continue;
            }
            DamageSource source = world.getDamageSources().playerAttack(owner);
            target.timeUntilRegen = 0;
            if (target.damage(source, damage)) {
                Vec3d push = getVelocity().normalize();
                target.takeKnockback(0.5, -push.x, -push.z);
                Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
                WarriorFx.burst(world, at, ModParticles.SOAP_BUBBLE, 16, 0.4, 0.15);
                WarriorFx.ring(world, at, 0.6, ModParticles.SOAP_BUBBLE, 10, 0.12);
                if (hitSound != null) {
                    world.playSound(null, at.x, at.y, at.z, hitSound, SoundCategory.PLAYERS, 0.9f, 1.2f);
                }
            }
        }
    }

    private boolean canCut(LivingEntity target) {
        Entity owner = getOwner();
        if (target == owner || !target.isAlive() || !target.isAttackable()) {
            return false;
        }
        if (owner instanceof PlayerEntity player) {
            if (target instanceof TameableEntity pet && pet.isOwner(player)) {
                return false;
            }
            if (target instanceof MinionEntity minion && minion.isOwnedBy(player)) {
                return false;
            }
            return !(target instanceof PlayerEntity other) || player.shouldDamagePlayer(other);
        }
        return true;
    }

    /** Client: a trail of rainbow sparkles behind the crescent's tips. */
    private void trail() {
        double yaw = Math.toRadians(-getYaw());
        double half = crescentWidth() / 2.0;
        double sideX = Math.cos(yaw) * half;
        double sideZ = -Math.sin(yaw) * half;
        int count = Math.max(1, WarriorConfig.get().particles(2));
        for (int i = 0; i < count; i++) {
            double along = random.nextDouble() * 2.0 - 1.0;
            getWorld().addParticle(WarriorFx.rainbow(age * 0.05f + (float) along, 0.8f), getX() + sideX * along,
                    getY() + 0.1 * random.nextGaussian(), getZ() + sideZ * along, 0.0, 0.0, 0.0);
        }
    }

    private void burst(Vec3d at) {
        if (getWorld() instanceof ServerWorld world) {
            WarriorFx.burst(world, at, ModParticles.SOAP_BUBBLE, 20, 0.6, 0.12);
            WarriorFx.burst(world, at, ParticleTypes.BUBBLE_POP, 10, 0.5, 0.05);
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A crescent lives for a second and is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A crescent lives for a second and is never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
