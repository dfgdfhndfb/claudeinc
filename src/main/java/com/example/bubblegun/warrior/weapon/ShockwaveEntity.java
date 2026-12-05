package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.visual.TintedParticleEffect;
import com.example.bubblegun.warrior.WarriorConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A shockwave rolling over the ground from a heavy blow: either a ring spreading out from the impact or a straight
 * wave running ahead of the blow. It throws up dust of the ground it crosses (cracks), soap bubbles and the
 * weapon's own particles along its front, and hurts every creature its front passes (each once), with optional
 * knockback, a throw upwards, a stun for weaker creatures and sundered armour. Lives on the server only and is
 * never saved; as it starts, the players around are told to draw its wave of force ({@link CombatWaves}): a
 * shock ring with cracks of energy for a ring, a cut of light along the ground for a line.
 */
public class ShockwaveEntity extends Entity {

    /** The wave's shape. */
    public enum Shape {
        /** A ring spreading out from the impact point. */
        RING,
        /** A straight wave running ahead in a direction. */
        LINE
    }

    /**
     * What a wave does.
     *
     * @param shape       ring or line
     * @param reach       final radius of a ring, or length of a line, in blocks
     * @param width       width of a line's front (ignored for rings)
     * @param ticks       how long it takes to reach its end
     * @param damage      damage to each creature its front passes (0: only a look)
     * @param pierce      armour piercing of that damage (see {@link HeavyMoves#armorBonus})
     * @param knockback   how far it pushes creatures away
     * @param lift        how far it throws them up
     * @param stunTicks   stun for weaker creatures (0: none)
     * @param sunderLevel sundered armour level (0: none)
     * @param particle    the weapon's own particle along the front
     */
    public record Wave(Shape shape, double reach, double width, int ticks, float damage, float pierce,
                       double knockback, double lift, int stunTicks, int sunderLevel, ParticleEffect particle) {
    }

    private static final double HEIGHT = 2.0;
    private static final int SUNDER_TICKS = 100;
    private static final int MAX_FRONT_PARTICLES = 40;
    /** Colour of the wave of force when the weapon's particle has none of its own. */
    private static final int DEFAULT_COLOR = 0xDDE8FF;

    @Nullable
    private Wave wave;
    @Nullable
    private PlayerEntity owner;
    private Vec3d direction = new Vec3d(0.0, 0.0, 1.0);
    private double lastReach;
    private final Set<UUID> struck = new HashSet<>();

    public ShockwaveEntity(EntityType<? extends ShockwaveEntity> type, World world) {
        super(type, world);
        noClip = true;
    }

    /** Starts a wave at a point on the ground; a line runs where the player faces. */
    public static void start(ServerWorld world, PlayerEntity owner, Vec3d at, Wave wave) {
        ShockwaveEntity entity = new ShockwaveEntity(WarriorWeapons.SHOCKWAVE, world);
        entity.wave = wave;
        entity.owner = owner;
        Vec3d facing = owner.getRotationVec(1.0f).multiply(1.0, 0.0, 1.0);
        entity.direction = facing.lengthSquared() < 1.0e-6 ? new Vec3d(0.0, 0.0, 1.0) : facing.normalize();
        entity.setPosition(at);
        world.spawnEntity(entity);
        int color = wave.particle() instanceof TintedParticleEffect tinted ? tinted.color() : DEFAULT_COLOR;
        float strength = wave.damage() > 0.0f ? 1.0f : 0.7f;
        if (wave.shape() == Shape.RING) {
            CombatWaves.ground(world, at.add(0.0, 0.05, 0.0), wave.reach(), color, 0xFFFFFF, strength);
        } else {
            Vec3d from = at.add(0.0, 0.2, 0.0);
            CombatWaves.cut(world, from, from.add(entity.direction.multiply(wave.reach())), color, 0xFFFFFF,
                    strength);
        }
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        // Nothing to sync: the wave is drawn with particles from the server.
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world) || wave == null || owner == null) {
            if (!getWorld().isClient()) {
                discard();
            }
            return;
        }
        float progress = MathHelper.clamp(age / (float) Math.max(1, wave.ticks()), 0.0f, 1.0f);
        // Fast at first, slowing as it spreads.
        double reach = wave.reach() * (1.0 - (1.0 - progress) * (1.0 - progress));
        front(world, reach);
        if (wave.damage() > 0.0f) {
            hurt(world, lastReach, reach);
        }
        lastReach = reach;
        if (progress >= 1.0f) {
            discard();
        }
    }

    /** The particles along the wave's front. */
    private void front(ServerWorld world, double reach) {
        Vec3d center = getPos();
        int base = wave.shape() == Shape.RING ? (int) Math.ceil(reach * 4.0) : (int) Math.ceil(wave.width() * 3.0);
        int count = Math.min(MAX_FRONT_PARTICLES, WarriorConfig.get().particles(Math.max(4, base)));
        for (int i = 0; i < count; i++) {
            Vec3d at;
            if (wave.shape() == Shape.RING) {
                double angle = i * Math.PI * 2.0 / count + age * 0.1;
                at = center.add(Math.cos(angle) * reach, 0.1, Math.sin(angle) * reach);
            } else {
                double across = (i / (double) Math.max(1, count - 1) - 0.5) * wave.width();
                Vec3d side = new Vec3d(-direction.z, 0.0, direction.x);
                at = center.add(direction.multiply(reach)).add(side.multiply(across)).add(0.0, 0.1, 0.0);
            }
            BlockStateParticleEffect dust = HeavyMoves.groundDust(world, at);
            if (dust != null) {
                world.spawnParticles(dust, at.x, at.y, at.z, 2, 0.1, 0.05, 0.1, 0.15);
            }
            if (i % 2 == 0) {
                world.spawnParticles(wave.particle(), at.x, at.y + 0.2, at.z, 1, 0.05, 0.1, 0.05, 0.02);
            }
            if (i % 3 == 0) {
                world.spawnParticles(ModParticles.SOAP_BUBBLE, at.x, at.y + 0.3, at.z, 1, 0.1, 0.1, 0.1, 0.05);
            }
        }
    }

    /** Hurts every creature the front passed this tick. */
    private void hurt(ServerWorld world, double from, double to) {
        Vec3d center = getPos();
        double outer = to + 0.6;
        Box area = wave.shape() == Shape.RING
                ? new Box(center.x - outer, center.y - 1.0, center.z - outer, center.x + outer, center.y + HEIGHT,
                center.z + outer)
                : new Box(center, center.add(direction.multiply(outer))).expand(wave.width() / 2.0 + 0.5, HEIGHT,
                wave.width() / 2.0 + 0.5);
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, area, this::canHit)) {
            Vec3d offset = target.getPos().subtract(center).multiply(1.0, 0.0, 1.0);
            double distance;
            if (wave.shape() == Shape.RING) {
                distance = offset.length();
            } else {
                distance = offset.dotProduct(direction);
                double sideways = Math.abs(offset.dotProduct(new Vec3d(-direction.z, 0.0, direction.x)));
                if (sideways > wave.width() / 2.0 + target.getWidth() / 2.0) {
                    continue;
                }
            }
            if (distance < from - 0.8 || distance > to + 0.6 || !struck.add(target.getUuid())) {
                continue;
            }
            DamageSource source = world.getDamageSources().playerAttack(owner);
            target.timeUntilRegen = 0;
            float amount = wave.damage() * HeavyMoves.armorBonus(target, wave.pierce());
            if (!target.damage(source, amount)) {
                continue;
            }
            Vec3d away = wave.shape() == Shape.RING && offset.lengthSquared() > 1.0e-4 ? offset.normalize()
                    : direction;
            if (wave.knockback() > 0.0) {
                target.takeKnockback(wave.knockback(), -away.x, -away.z);
            }
            if (wave.lift() > 0.0 && target.getMaxHealth() <= HeavyMoves.WEAK_HEALTH * 1.5f) {
                target.addVelocity(0.0, wave.lift(), 0.0);
                target.velocityModified = true;
            }
            HeavyMoves.stun(target, owner, wave.stunTicks());
            HeavyMoves.sunder(target, owner, wave.sunderLevel(), SUNDER_TICKS);
        }
    }

    private boolean canHit(LivingEntity target) {
        if (owner == null || target == owner || !target.isAlive() || !target.isAttackable()) {
            return false;
        }
        if (target instanceof TameableEntity pet && pet.isOwner(owner)) {
            return false;
        }
        if (target instanceof MinionEntity minion && minion.isOwnedBy(owner)) {
            return false;
        }
        return !(target instanceof PlayerEntity other) || owner.shouldDamagePlayer(other);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A shockwave lasts a second and is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A shockwave lasts a second and is never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public boolean canHit() {
        return false;
    }
}
