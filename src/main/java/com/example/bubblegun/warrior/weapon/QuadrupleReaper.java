package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Quadruple Reaper: a long black haft held in the middle, two hooked scythe blades at each end. Reaps both ways
 * (the second with the staff turned so the lower blades lead), a twirl that cuts all round three times, a
 * crossing double reap, a double chop from the air, a charged spin that cuts all round four times, growing with
 * the charge, and a quick double riposte.
 *
 * <p><b>Fourfold Cut</b>: every fourth blow in a row that lands (each within {@value #CHAIN_WINDOW_TICKS} ticks
 * of the last) cuts for {@value #FOURFOLD_BONUS} times its damage with a cross of crimson light.
 * <b>Reaper's Maelstrom</b> (special): the reaper spins in place for three turns, the blades cutting all round and
 * dragging foes within {@value #MAELSTROM_PULL_RADIUS} blocks in; then a great cross flings them out.
 */
public final class QuadrupleReaper implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.QUADRUPLE_REAPER;

    private static final int CRIMSON = 0xE8285A;
    private static final int GOLD = 0xFFC878;
    private static final int DUSK = 0x40101E;
    private static final int CHAIN_WINDOW_TICKS = 60;
    private static final float FOURFOLD_BONUS = 1.5f;
    private static final int FOURFOLD_COUNT = 4;
    private static final double MAELSTROM_PULL_RADIUS = 5.5;
    private static final double MAELSTROM_PULL_SPEED = 0.35;
    private static final double MASTER_EXTRA_RADIUS = 1.0;

    /** The chain of blows a player has landed, for the Fourfold Cut. */
    private static final class Chain {
        int count;
        int lastHit = Integer.MIN_VALUE;
    }

    private final Map<PlayerEntity, Chain> chains = new WeakHashMap<>();

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        Vec3d chest = WarriorFx.chest(hit.player());
        switch (move) {
            case EQUIP -> WarriorFx.burst(world, chest, WarriorFx.dust(DUSK, 1.2f), 8, 0.6, 0.02);
            case COMBO_1, COMBO_2 -> reap(hit, hit.sweep(reach + 0.3, 110.0), 1.0f, 0.5);
            case COMBO_3 -> {
                // The twirl: both ends sweep round the reaper, once per blow.
                if (hit.strike() == 0 || hit.lastStrike()) {
                    CombatWaves.sweep(world, chest, reach + 0.5, CRIMSON, GOLD, 0.7f);
                }
                reap(hit, hit.around(hit.player().getPos(), reach + 0.4), 0.7f, 0.35);
            }
            case COMBO_4 -> {
                // Down with the upper blades, then up with the lower: a cross.
                reap(hit, hit.sweep(reach + 0.3, 70.0), hit.strike() == 0 ? 1.1f : 1.3f,
                        hit.strike() == 0 ? 0.3 : 0.7);
                if (hit.lastStrike()) {
                    cross(world, chest.add(hit.facing().multiply(reach * 0.8)), 1.0f);
                }
            }
            case AIR -> {
                reap(hit, hit.sweep(reach + 0.2, 80.0), hit.strike() == 0 ? 1.0f : 1.2f, 0.4);
                if (hit.lastStrike()) {
                    CombatWaves.ground(world, hit.player().getPos().add(hit.facing().multiply(1.5)), 2.5, CRIMSON,
                            GOLD, 0.8f);
                }
            }
            case CHARGED -> {
                double radius = reach + 0.5 + power;
                if (hit.lastStrike()) {
                    CombatWaves.sweep(world, chest, radius, CRIMSON, GOLD, 0.8f + 0.6f * power);
                }
                reap(hit, hit.around(hit.player().getPos(), radius), 0.6f + 0.5f * power, 0.4 + 0.4 * power);
            }
            case COUNTER -> reap(hit, hit.sweep(reach + 0.3, 90.0), hit.strike() == 0 ? 1.2f : 1.4f, 0.6);
            case SPECIAL -> maelstrom(hit);
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** Blows on every target, the fourth in a row of them a Fourfold Cut. */
    private void reap(WarriorCombat.Context hit, List<LivingEntity> targets, float multiplier, double knockback) {
        ServerPlayerEntity player = hit.player();
        Chain chain = chains.computeIfAbsent(player, key -> new Chain());
        for (LivingEntity target : targets) {
            if (player.age - chain.lastHit > CHAIN_WINDOW_TICKS || player.age < chain.lastHit) {
                chain.count = 0;
            }
            boolean fourfold = chain.count == FOURFOLD_COUNT - 1;
            if (!hit.hit(target, fourfold ? multiplier * FOURFOLD_BONUS : multiplier, knockback)) {
                continue;
            }
            chain.lastHit = player.age;
            chain.count = (chain.count + 1) % FOURFOLD_COUNT;
            if (fourfold) {
                cross(hit.world(), target.getPos().add(0.0, target.getHeight() * 0.55, 0.0), 0.8f);
                hit.sound(hit.sounds().crit(), 0.8f, 0.8f);
            }
        }
    }

    /** Two crossing cuts of crimson light through a point, facing nowhere in particular (seen from all round). */
    private static void cross(ServerWorld world, Vec3d at, float strength) {
        Vec3d a = new Vec3d(0.8, 0.8, 0.0);
        Vec3d b = new Vec3d(-0.8, 0.8, 0.0);
        CombatWaves.cut(world, at.subtract(a), at.add(a), CRIMSON, GOLD, strength);
        CombatWaves.cut(world, at.subtract(b), at.add(b), GOLD, CRIMSON, strength);
    }

    /**
     * Reaper's Maelstrom: while the reaper spins, every blow cuts all round and drags the foes near enough in;
     * the last flings them out with a great cross.
     */
    private void maelstrom(WarriorCombat.Context hit) {
        ServerWorld world = hit.world();
        ServerPlayerEntity player = hit.player();
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        double extra = master ? MASTER_EXTRA_RADIUS : 0.0;
        Vec3d center = WarriorFx.chest(player);
        if (!hit.lastStrike()) {
            CombatWaves.sweep(world, center, hit.reach() + 1.5 + extra, CRIMSON, DUSK, 0.6f);
            for (LivingEntity target : hit.around(player.getPos(), MAELSTROM_PULL_RADIUS + extra)) {
                Vec3d pull = player.getPos().subtract(target.getPos()).multiply(1.0, 0.0, 1.0);
                double distance = pull.length();
                if (distance > 1.5 && target.getMaxHealth() <= HeavyMoves.WEAK_HEALTH * 2.0f) {
                    Vec3d velocity = pull.multiply(MAELSTROM_PULL_SPEED / distance);
                    target.addVelocity(velocity.x, 0.05, velocity.z);
                    target.velocityModified = true;
                }
            }
            reap(hit, hit.around(player.getPos(), hit.reach() + 1.5 + extra), 0.6f, 0.0);
            return;
        }
        double radius = hit.reach() + 2.0 + extra;
        CombatWaves.burst(world, center, radius, CRIMSON, GOLD, 1.4f);
        CombatWaves.ground(world, player.getPos().add(0.0, 0.05, 0.0), radius, CRIMSON, DUSK, 1.1f);
        cross(world, center.add(hit.facing().multiply(1.5)), 1.4f);
        for (LivingEntity target : hit.around(player.getPos(), radius)) {
            hit.hit(target, 2.0f, 1.2, player.getPos());
        }
        hit.shake(0.35f);
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 2 != 0) {
            return;
        }
        // Crimson motes circle the reaper, closing in as the charge builds.
        Vec3d center = hit.player().getPos().add(0.0, 1.0, 0.0);
        double angle = hit.player().age * 0.6;
        double radius = 2.0 - charge;
        for (int end = 0; end < 2; end++) {
            double turn = angle + end * Math.PI;
            Vec3d at = center.add(Math.cos(turn) * radius, 0.0, Math.sin(turn) * radius);
            WarriorFx.burst(hit.world(), at, WarriorFx.dust(charge >= 1.0f ? GOLD : CRIMSON, 0.9f), 1, 0.05,
                    0.0);
        }
    }
}
