package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Twin Abyss Blades: two asymmetric curved blades of deep blue metal with turquoise glowing inlays, pearl-wrapped
 * grips and little glass rings at the base of each blade, one blade a little longer than the other. The fastest
 * weapon: quick alternating slashes, a cross strike that ends the five-step combo, a dash with both blades, an air
 * flurry that keeps the wielder (and the foe) aloft, and a charged dash cutting through everything in its way.
 *
 * <p><b>Phantom Dance</b> (special): the wielder flickers around one foe, striking it from a new side every few
 * ticks, each strike with its own flash and a small rainbow arc and a trail of after-images between the places;
 * the last strike releases a crossing wave that cuts everything around the foe.
 */
public final class TwinAbyssBlades implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.TWIN_ABYSS_BLADES;

    private static final int TEAL = 0x3FF0E0;
    private static final int DEEP = 0x3A5BE8;
    /** How close to the foe the dancer appears, and how far a dance may reach for its foe. */
    private static final double DANCE_RADIUS = 1.7;
    private static final double DANCE_RANGE = 6.0;
    /** Angle between two places of the dance: three sevenths of a turn, so the places hop across the foe. */
    private static final double DANCE_STEP = Math.PI * 2.0 * 3.0 / 7.0;
    private static final double CROSS_RADIUS = 3.5;
    private static final double MASTER_CROSS_RADIUS = 4.5;
    private static final double AIR_HOVER = 0.18;
    private static final double AIR_LIFT = 0.3;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        ParticleEffect teal = WarriorFx.dust(TEAL, 0.9f);
        ParticleEffect deep = WarriorFx.dust(DEEP, 0.9f);
        switch (move) {
            case EQUIP -> {
                Vec3d at = hit.player().getPos().add(0.0, 1.2, 0.0);
                WarriorFx.burst(world, at, ModParticles.SOAP_BUBBLE, 6, 0.4, 0.05);
                WarriorFx.arc(world, hit.player(), 0.9, 40.0, 45.0, teal, 8);
                WarriorFx.arc(world, hit.player(), 0.9, 40.0, -45.0, deep, 8);
            }
            case COMBO_1 -> slash(hit, teal, -25.0, 1.0f);
            case COMBO_2 -> slash(hit, deep, 25.0, 1.0f);
            case COMBO_3 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.75, 110.0, 0.0, teal, 16);
                WarriorFx.arc(world, hit.player(), reach * 0.6, 110.0, 0.0, deep, 12);
                strike(hit, hit.sweep(reach + 0.2, 110.0), 1.1f, 0.3);
            }
            case COMBO_4 -> {
                HeavyMoves.dash(hit.player(), 0.85);
                WarriorFx.arc(world, hit.player(), reach + 0.5, 35.0, 30.0, teal, 10);
                WarriorFx.arc(world, hit.player(), reach + 0.5, 35.0, -30.0, deep, 10);
                strike(hit, hit.sweep(reach + 1.6, 40.0), 1.2f, 0.4);
            }
            case COMBO_5 -> crossStrike(hit, teal, deep);
            case AIR -> airStrike(hit, hit.strike() % 2 == 0 ? teal : deep);
            case CHARGED -> phantomDash(hit, power, teal);
            case COUNTER -> slash(hit, hit.strike() == 0 ? teal : deep, hit.strike() == 0 ? -35.0 : 35.0, 1.3f);
            case SPECIAL -> phantomDance(hit, teal);
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** One quick slash of one blade, the arc tilted to its side. */
    private static void slash(WarriorCombat.Context hit, ParticleEffect particle, double tilt, float multiplier) {
        double reach = hit.reach();
        WarriorFx.arc(hit.world(), hit.player(), reach * 0.7, 55.0, tilt, particle, 12);
        strike(hit, hit.sweep(reach + 0.3, 55.0), multiplier, 0.2);
    }

    /** Both blades crossed: an X of light ahead and a heavy cut. */
    private static void crossStrike(WarriorCombat.Context hit, ParticleEffect teal, ParticleEffect deep) {
        double reach = hit.reach();
        WarriorFx.arc(hit.world(), hit.player(), reach * 0.8, 50.0, 45.0, teal, 14);
        WarriorFx.arc(hit.world(), hit.player(), reach * 0.8, 50.0, -45.0, deep, 14);
        List<LivingEntity> cut = hit.sweep(reach + 0.5, 60.0);
        strike(hit, cut, 1.7f, 0.6);
        if (!cut.isEmpty()) {
            LivingEntity first = cut.get(0);
            cross(hit.world(), first.getPos().add(0.0, first.getHeight() * 0.6, 0.0), hit.facing(), 1.2, 0.0f);
        }
    }

    /** A slash in the air: a hit keeps the wielder aloft and throws a light foe up with them. */
    private static void airStrike(WarriorCombat.Context hit, ParticleEffect particle) {
        double reach = hit.reach();
        WarriorFx.arc(hit.world(), hit.player(), reach * 0.7, 60.0, hit.strike() == 0 ? -40.0 : 40.0, particle, 12);
        List<LivingEntity> struck = strike(hit, hit.sweep(reach + 0.3, 70.0), 0.9f, 0.0);
        if (struck.isEmpty()) {
            return;
        }
        ServerPlayerEntity player = hit.player();
        Vec3d velocity = player.getVelocity();
        player.setVelocity(velocity.x, Math.max(velocity.y, AIR_HOVER), velocity.z);
        player.velocityModified = true;
        player.fallDistance = 0.0f;
        for (LivingEntity target : struck) {
            if (target.getMaxHealth() <= HeavyMoves.WEAK_HEALTH) {
                Vec3d push = target.getVelocity();
                target.setVelocity(push.x, Math.max(push.y, AIR_LIFT), push.z);
                target.velocityModified = true;
            }
        }
    }

    /**
     * The charged dash: the wielder shoots forward, farther the longer the charge, cutting every foe along the
     * way and leaving after-images behind.
     */
    private static void phantomDash(WarriorCombat.Context hit, float power, ParticleEffect teal) {
        ServerPlayerEntity player = hit.player();
        Vec3d facing = hit.facing();
        double distance = 3.0 + 4.0 * power;
        Vec3d from = player.getPos();
        Vec3d to = from.add(facing.multiply(distance));
        Box path = new Box(from, to).expand(1.0, 1.0, 1.0).stretch(0.0, player.getHeight(), 0.0);
        List<LivingEntity> cut = hit.world().getEntitiesByClass(LivingEntity.class, path, hit::canHit);
        for (LivingEntity target : cut) {
            hit.hit(target, 1.1f + 1.2f * power, 0.3, target.getPos().subtract(facing));
            flash(hit.world(), target);
        }
        // Moved by velocity, not teleported, so the dash stops at walls like any movement.
        player.setVelocity(facing.multiply(0.9 + 1.3 * power).add(0.0, 0.12, 0.0));
        player.velocityModified = true;
        afterImages(hit.world(), from.add(0.0, 1.0, 0.0), to.add(0.0, 1.0, 0.0), teal, 0.0f);
        if (power >= 1.0f) {
            hit.shake(0.25f);
        }
    }

    /**
     * Phantom Dance, one strike of it: the first finds the foe; every strike but the last moves the wielder to a
     * new side of the foe and cuts it; the last releases the crossing wave.
     */
    private static void phantomDance(WarriorCombat.Context hit, ParticleEffect teal) {
        ServerPlayerEntity player = hit.player();
        ServerWorld world = hit.world();
        LivingEntity foe = hit.focus();
        if (foe == null) {
            foe = danceTarget(hit);
            if (foe != null) {
                hit.focus(foe);
            }
        }
        player.fallDistance = 0.0f;
        float hue = hit.strike() / 7.0f;
        if (hit.lastStrike()) {
            Vec3d center = foe != null ? foe.getPos() : player.getPos().add(hit.facing().multiply(2.0));
            boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
            double radius = master ? MASTER_CROSS_RADIUS : CROSS_RADIUS;
            for (LivingEntity target : hit.around(center, radius)) {
                hit.hit(target, 2.0f, 0.8, center);
            }
            cross(world, center.add(0.0, 1.0, 0.0), hit.facing(), radius, hue);
            WarriorFx.ring(world, center.add(0.0, 0.2, 0.0), radius * 0.6, ModParticles.SOAP_BUBBLE, 18, 0.15);
            world.spawnParticles(ParticleTypes.FLASH, center.x, center.y + 1.0, center.z, 1, 0.0, 0.0, 0.0, 0.0);
            hit.sound(hit.sounds().crit(), 1.0f, 1.3f);
            hit.shake(0.35f);
            return;
        }
        if (foe == null) {
            // Nobody to dance around: the blades still flicker through the air ahead.
            WarriorFx.arc(world, player, hit.reach() * 0.7, 70.0, hit.strike() % 2 == 0 ? -40.0 : 40.0,
                    WarriorFx.rainbow(hue, 1.0f), 10);
            return;
        }
        Vec3d from = player.getPos();
        double angle = Math.atan2(from.z - foe.getZ(), from.x - foe.getX()) + DANCE_STEP;
        Vec3d place = new Vec3d(foe.getX() + Math.cos(angle) * DANCE_RADIUS, foe.getY(),
                foe.getZ() + Math.sin(angle) * DANCE_RADIUS);
        Vec3d toFoe = foe.getPos().subtract(place);
        float yaw = (float) Math.toDegrees(Math.atan2(-toFoe.x, toFoe.z));
        if (world.isSpaceEmpty(player, player.getBoundingBox().offset(place.subtract(from)))) {
            player.networkHandler.requestTeleport(place.x, place.y, place.z, yaw, player.getPitch());
            afterImages(world, from.add(0.0, 1.0, 0.0), place.add(0.0, 1.0, 0.0), teal, hue);
        }
        hit.hit(foe, 0.8f, 0.0);
        flash(world, foe);
        WarriorFx.arc(world, player, 1.2, 50.0, hit.strike() % 2 == 0 ? -35.0 : 35.0,
                WarriorFx.rainbow(hue, 1.1f), 10);
    }

    /** The nearest foe in front, or else the nearest around, within the dance's range. */
    @Nullable
    private static LivingEntity danceTarget(WarriorCombat.Context hit) {
        List<LivingEntity> ahead = hit.sweep(DANCE_RANGE, 60.0);
        if (!ahead.isEmpty()) {
            return ahead.get(0);
        }
        List<LivingEntity> around = hit.around(hit.player().getPos(), DANCE_RANGE * 0.7);
        return around.isEmpty() ? null : around.get(0);
    }

    /** A crossing wave: two lines of light crossing at a point, turned 45 degrees to the facing. */
    private static void cross(ServerWorld world, Vec3d center, Vec3d facing, double radius, float hue) {
        double base = Math.atan2(facing.z, facing.x);
        for (int arm = 0; arm < 2; arm++) {
            double angle = base + Math.PI / 4.0 + arm * Math.PI / 2.0;
            Vec3d offset = new Vec3d(Math.cos(angle), 0.0, Math.sin(angle)).multiply(radius);
            WarriorFx.line(world, center.subtract(offset), center.add(offset),
                    WarriorFx.rainbow(hue + arm * 0.35f, 1.3f), Math.max(8, MathHelper.ceil(radius * 6.0)));
        }
    }

    /** A flash where a strike lands. */
    private static void flash(ServerWorld world, LivingEntity target) {
        Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
        world.spawnParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        WarriorFx.burst(world, at, ParticleTypes.CRIT, 4, 0.2, 0.2);
    }

    /** A trail of after-images (fading teal and rainbow dust) between two places. */
    private static void afterImages(ServerWorld world, Vec3d from, Vec3d to, ParticleEffect teal, float hue) {
        WarriorFx.line(world, from, to, teal, 10);
        WarriorFx.line(world, from.add(0.0, 0.4, 0.0), to.add(0.0, 0.4, 0.0), WarriorFx.rainbow(hue, 0.8f), 6);
    }

    /** Hits every creature in a list. */
    private static List<LivingEntity> strike(WarriorCombat.Context hit, List<LivingEntity> targets, float multiplier,
                                             double knockback) {
        return targets.stream().filter(target -> hit.hit(target, multiplier, knockback)).toList();
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 2 != 0) {
            return;
        }
        Vec3d at = hit.player().getPos().add(0.0, 1.0, 0.0);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(TEAL, 0.6f + 0.6f * charge), charge >= 1.0f ? 4 : 2, 0.5,
                0.02);
        if (charge >= 1.0f) {
            WarriorFx.burst(hit.world(), at, ModParticles.SOAP_BUBBLE, 2, 0.4, 0.05);
        }
    }
}
