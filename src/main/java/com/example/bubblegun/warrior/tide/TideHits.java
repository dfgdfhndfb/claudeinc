package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.entity.Bosses;
import com.example.bubblegun.ultimate.world.Craters;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.weapon.HeavyMoves;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Tidal Breaker's blows away from the hammer's head: blasts, ring waves and the rolling Ocean Breaker. They go
 * through the warrior framework's {@link WarriorCombat#remoteHit} (damage bonuses, momentum, mastery, wear), each
 * blow hurts every creature at most once (a shared {@code struck} set, also across the bands of a wave), and their
 * control (lift, slowness) is weaker on bosses ({@link TideRules#controlTicks}).
 */
public final class TideHits {

    /** A wave is applied in this many bands as its front moves out. */
    private static final int WAVE_BANDS = 4;
    /** A band reaches this far past its edges, so a creature on a border is not missed. */
    private static final double BAND_SLACK = 0.6;
    /** A wave reaches this far up and down from its centre, blocks. */
    private static final double WAVE_HEIGHT = 2.5;
    /** The ground under a point is looked for from this high over it, blocks. */
    private static final double GROUND_PROBE = 3.0;
    /** Only creatures with at most this much health are thrown up. */
    private static final float LIFT_HEALTH = HeavyMoves.WEAK_HEALTH * 1.5f;

    private TideHits() {
    }

    /**
     * What a blow does to each creature it strikes.
     *
     * @param multiplier damage, as a multiple of the weapon's
     * @param knockback  push away from the blow's centre
     * @param lift       upward throw, blocks per tick (lighter creatures only)
     * @param slowTicks  slowness, ticks (0: none; halved on bosses)
     * @param slowLevel  slowness amplifier (level I on bosses)
     */
    public record Blow(float multiplier, double knockback, double lift, int slowTicks, int slowLevel) {
    }

    /** Creatures the player may hurt within {@code radius} of a point (nearest point of their box), nearest first. */
    public static List<LivingEntity> around(ServerWorld world, PlayerEntity player, Vec3d centre, double radius) {
        if (!(radius > 0.0)) {
            return List.of();
        }
        List<LivingEntity> found = new ArrayList<>();
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class,
                Box.of(centre, radius * 2.0, radius * 2.0, radius * 2.0),
                entity -> WarriorCombat.canHurt(player, entity))) {
            Box body = target.getBoundingBox();
            Vec3d closest = new Vec3d(MathHelper.clamp(centre.x, body.minX, body.maxX),
                    MathHelper.clamp(centre.y, body.minY, body.maxY), MathHelper.clamp(centre.z, body.minZ,
                    body.maxZ));
            if (closest.squaredDistanceTo(centre) <= radius * radius) {
                found.add(target);
            }
        }
        found.sort(Comparator.comparingDouble(target -> target.squaredDistanceTo(centre)));
        return found;
    }

    /**
     * A blast round a point: every creature within {@code radius} not yet in {@code struck} is hit once.
     *
     * @param move the move it belongs to
     * @return how many were hurt
     */
    public static int blast(ServerPlayerEntity player, WarriorMove move, Vec3d centre, double radius, Blow blow,
                            Set<UUID> struck) {
        WarriorWeaponItem weapon = WarriorWeaponItem.held(player);
        if (weapon == null) {
            return 0;
        }
        int hurt = 0;
        for (LivingEntity target : around(player.getServerWorld(), player, centre, radius)) {
            if (struck.add(target.getUuid()) && strike(player, weapon, move, target, centre, blow)) {
                hurt++;
            }
        }
        return hurt;
    }

    /**
     * A ring wave spreading out from a point to {@code radius} over {@code ticks}: each band of it hits the
     * creatures it reaches, each once (with {@code struck}, which may already hold creatures hit by the blow that
     * started it).
     */
    public static void ringWave(ServerPlayerEntity player, WarriorMove move, Vec3d centre, double radius, int ticks,
                                Blow blow, Set<UUID> struck) {
        for (int band = 0; band < WAVE_BANDS; band++) {
            double inner = radius * band / WAVE_BANDS - BAND_SLACK;
            double outer = radius * (band + 1) / WAVE_BANDS + BAND_SLACK;
            int delay = Math.round(ticks * band / (float) WAVE_BANDS);
            if (delay <= 0) {
                ringBand(player, move, centre, inner, outer, blow, struck);
            } else {
                TideTasks.later(player, delay, wielder -> ringBand(wielder, move, centre, inner, outer, blow,
                        struck));
            }
        }
    }

    private static void ringBand(ServerPlayerEntity player, WarriorMove move, Vec3d centre, double inner,
                                 double outer, Blow blow, Set<UUID> struck) {
        WarriorWeaponItem weapon = WarriorWeaponItem.held(player);
        if (weapon == null) {
            return;
        }
        for (LivingEntity target : around(player.getServerWorld(), player, centre, outer)) {
            double dx = target.getX() - centre.x;
            double dz = target.getZ() - centre.z;
            if (Math.abs(target.getY() - centre.y) > WAVE_HEIGHT || dx * dx + dz * dz < Math.max(0.0, inner) * inner
                    || struck.contains(target.getUuid())) {
                continue;
            }
            struck.add(target.getUuid());
            strike(player, weapon, move, target, centre, blow);
        }
    }

    /**
     * A wave rolling along the ground from {@code start} in a level {@code direction} (length 1) for {@code length}
     * blocks over {@code ticks}, {@code width} wide: each band hits the creatures it reaches, each once.
     */
    public static void lineWave(ServerPlayerEntity player, WarriorMove move, Vec3d start, Vec3d direction,
                                double length, double width, int ticks, Blow blow, Set<UUID> struck) {
        for (int band = 0; band < WAVE_BANDS; band++) {
            double from = length * band / WAVE_BANDS - BAND_SLACK;
            double to = length * (band + 1) / WAVE_BANDS + BAND_SLACK;
            int delay = Math.round(ticks * band / (float) WAVE_BANDS);
            if (delay <= 0) {
                lineBand(player, move, start, direction, from, to, width, blow, struck);
            } else {
                TideTasks.later(player, delay, wielder -> lineBand(wielder, move, start, direction, from, to, width,
                        blow, struck));
            }
        }
    }

    private static void lineBand(ServerPlayerEntity player, WarriorMove move, Vec3d start, Vec3d direction,
                                 double from, double to, double width, Blow blow, Set<UUID> struck) {
        WarriorWeaponItem weapon = WarriorWeaponItem.held(player);
        if (weapon == null) {
            return;
        }
        Vec3d middle = start.add(direction.multiply((from + to) * 0.5));
        double reach = Math.sqrt((to - from) * (to - from) * 0.25 + width * width * 0.25) + 1.0;
        Vec3d side = new Vec3d(-direction.z, 0.0, direction.x);
        for (LivingEntity target : around(player.getServerWorld(), player, middle, reach)) {
            Vec3d offset = target.getPos().subtract(start);
            double along = offset.x * direction.x + offset.z * direction.z;
            double across = Math.abs(offset.x * side.x + offset.z * side.z);
            if (along < from || along > to || across > width * 0.5 + target.getWidth() * 0.5
                    || Math.abs(offset.y) > WAVE_HEIGHT || struck.contains(target.getUuid())) {
                continue;
            }
            struck.add(target.getUuid());
            strike(player, weapon, move, target, target.getPos().subtract(direction), blow);
        }
    }

    /**
     * The point on the ground under (or just over) {@code at}, standing on it; {@code at} itself over the void or in
     * unloaded land.
     */
    public static Vec3d onGround(ServerWorld world, Vec3d at) {
        Vec3d probe = at.add(0.0, GROUND_PROBE, 0.0);
        if (!world.isChunkLoaded(BlockPos.ofFloored(probe))) {
            return at;
        }
        BlockPos ground = Craters.ground(world, probe);
        return ground == null ? at : Vec3d.ofBottomCenter(ground.up());
    }

    /** One creature struck by a blow: the hit, then its lift and slowness. */
    private static boolean strike(ServerPlayerEntity player, WarriorWeaponItem weapon, WarriorMove move,
                                  LivingEntity target, Vec3d from, Blow blow) {
        if (blow.multiplier() > 0.0f
                && !WarriorCombat.remoteHit(player, weapon, move, target, blow.multiplier(), blow.knockback(), from)) {
            return false;
        }
        control(target, player, blow);
        return true;
    }

    /** A blow's lift and slowness on a creature it struck (weaker on bosses, lift only on lighter creatures). */
    public static void control(LivingEntity target, PlayerEntity player, Blow blow) {
        if (!target.isAlive()) {
            return;
        }
        boolean boss = Bosses.isBoss(target);
        if (blow.lift() > 0.0 && !boss && target.getMaxHealth() <= LIFT_HEALTH) {
            target.addVelocity(0.0, blow.lift(), 0.0);
            target.velocityModified = true;
        }
        int ticks = TideRules.controlTicks(blow.slowTicks(), boss);
        if (ticks > 0) {
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks,
                    TideRules.controlLevel(blow.slowLevel(), boss)), player);
        }
    }
}
