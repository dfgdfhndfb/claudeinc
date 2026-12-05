package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Eclipse Scythe: a huge curved blade of dark metal with violet and turquoise veins on a long haft with decorative
 * rings, a small core floating where blade meets haft. Wide sweeps both ways, a whirl round the player, a reaping
 * pull that drags light foes in, a reap down from the air, and a charged circular reap that grows with the charge.
 *
 * <p>Vampirism, with limits: every hit heals {@value #LIFESTEAL_SHARE} of the damage it was worth, but at most
 * {@value #LIFESTEAL_BUDGET} health every {@value #LIFESTEAL_WINDOW_TICKS} ticks. <b>Eclipse Harvest</b> (special):
 * a great circular sweep; every foe it cuts gives off a mote of energy that flies back and heals
 * {@value #HARVEST_SHARE} of the damage dealt to it, the motes together at most {@value #HARVEST_CAP} health
 * ({@value #MASTER_HARVEST_CAP} at Master).
 */
public final class EclipseScythe implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.ECLIPSE_SCYTHE;

    private static final int VIOLET = 0x9A4BE0;
    private static final int TURQUOISE = 0x40E8D8;
    private static final int DUSK = 0x3A2060;
    private static final float LIFESTEAL_SHARE = 0.06f;
    private static final float LIFESTEAL_BUDGET = 4.0f;
    private static final int LIFESTEAL_WINDOW_TICKS = 100;
    private static final float HARVEST_SHARE = 0.25f;
    private static final float HARVEST_CAP = 8.0f;
    private static final float MASTER_HARVEST_CAP = 10.0f;
    private static final double PULL_SPEED = 0.6;

    /** Healing taken from ordinary hits in the current window, per player. */
    private static final class Lifesteal {
        int windowStart;
        float healed;
    }

    private final Map<PlayerEntity, Lifesteal> lifesteal = new WeakHashMap<>();

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        ParticleEffect violet = WarriorFx.dust(VIOLET, 1.1f);
        ParticleEffect turquoise = WarriorFx.dust(TURQUOISE, 1.0f);
        switch (move) {
            case EQUIP -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 90.0, 20.0, violet, 14);
                WarriorFx.burst(world, hit.player().getPos().add(0.0, 1.2, 0.0), WarriorFx.dust(DUSK, 1.2f), 8,
                        0.5, 0.02);
            }
            case COMBO_1 -> reap(hit, hit.sweep(reach + 0.3, 120.0), 1.0f, 0.5, violet, 120.0, -10.0);
            case COMBO_2 -> reap(hit, hit.sweep(reach + 0.3, 120.0), 1.0f, 0.5, turquoise, 120.0, 10.0);
            case COMBO_3 -> {
                WarriorFx.ring(world, hit.player().getPos().add(0.0, 1.0, 0.0), reach * 0.8, violet, 28, 0.0);
                reap(hit, hit.around(hit.player().getPos(), reach + 0.5), 1.1f, 0.6, turquoise, 180.0, 0.0);
            }
            case COMBO_4 -> reapingPull(hit, violet);
            case AIR -> reap(hit, hit.sweep(reach + 0.3, 70.0), 1.3f, 0.4, violet, 60.0, 80.0);
            case CHARGED -> {
                double radius = reach + 0.5 + 1.5 * power;
                WarriorFx.ring(world, hit.player().getPos().add(0.0, 1.0, 0.0), radius * 0.85, violet,
                        24 + Math.round(16 * power), 0.0);
                reap(hit, hit.around(hit.player().getPos(), radius), 1.1f + 1.4f * power, 0.6 + 0.6 * power,
                        turquoise, 180.0, 0.0);
            }
            case COUNTER -> reap(hit, hit.sweep(reach + 0.3, 90.0), 1.6f, 0.8, turquoise, 90.0, -20.0);
            case SPECIAL -> eclipseHarvest(hit, violet, turquoise);
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** A reaping cut: the arc of light, the blows, and a little life back from each blow. */
    private void reap(WarriorCombat.Context hit, List<LivingEntity> targets, float multiplier, double knockback,
                      ParticleEffect particle, double arc, double tilt) {
        WarriorFx.arc(hit.world(), hit.player(), hit.reach() * 0.8, arc / 2.0, tilt, particle, 18);
        for (LivingEntity target : targets) {
            if (hit.hit(target, multiplier, knockback)) {
                drink(hit.player(), hit.damage(multiplier) * LIFESTEAL_SHARE, hit.player().age);
            }
        }
    }

    /** The reaping pull: the blade hooks foes in front and drags the light ones in towards the wielder. */
    private void reapingPull(WarriorCombat.Context hit, ParticleEffect violet) {
        ServerPlayerEntity player = hit.player();
        List<LivingEntity> hooked = hit.sweep(hit.reach() + 1.0, 60.0);
        reap(hit, hooked, 1.2f, 0.0, violet, 60.0, 0.0);
        for (LivingEntity target : hooked) {
            if (target.getMaxHealth() > HeavyMoves.WEAK_HEALTH || !target.isAlive()) {
                continue;
            }
            Vec3d pull = player.getPos().subtract(target.getPos());
            double distance = pull.length();
            if (distance > 1.5) {
                Vec3d velocity = pull.multiply(PULL_SPEED / distance);
                target.setVelocity(velocity.x, 0.2, velocity.z);
                target.velocityModified = true;
            }
        }
    }

    /**
     * Eclipse Harvest: a great circular sweep; each foe cut gives off a mote carrying back a share of the damage
     * as healing, the motes together at most the cap.
     */
    private void eclipseHarvest(WarriorCombat.Context hit, ParticleEffect violet, ParticleEffect turquoise) {
        ServerWorld world = hit.world();
        ServerPlayerEntity player = hit.player();
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        double radius = hit.reach() + 2.5 + (master ? 1.0 : 0.0);
        Vec3d center = player.getPos().add(0.0, 1.0, 0.0);
        WarriorFx.ring(world, center, radius * 0.9, violet, 40, 0.0);
        WarriorFx.ring(world, center.add(0.0, 0.3, 0.0), radius * 0.7, turquoise, 30, 0.0);
        WarriorFx.ring(world, player.getPos().add(0.0, 0.1, 0.0), radius, WarriorFx.dust(DUSK, 1.5f), 36, 0.05);
        float multiplier = 1.8f;
        float budget = master ? MASTER_HARVEST_CAP : HARVEST_CAP;
        for (LivingEntity target : hit.around(player.getPos(), radius)) {
            if (!hit.hit(target, multiplier, 0.7)) {
                continue;
            }
            float share = Math.min(budget, hit.damage(multiplier) * HARVEST_SHARE);
            if (share > 0.0f) {
                HarvestWispEntity.send(world, player, target.getPos().add(0.0, target.getHeight() * 0.6, 0.0),
                        share);
                budget -= share;
            }
        }
        hit.shake(0.3f);
    }

    /** Heals the player by a hit's share, within what the current window still allows. */
    private void drink(PlayerEntity player, float amount, int now) {
        Lifesteal state = lifesteal.computeIfAbsent(player, key -> new Lifesteal());
        if (now - state.windowStart >= LIFESTEAL_WINDOW_TICKS || now < state.windowStart) {
            state.windowStart = now;
            state.healed = 0.0f;
        }
        float allowed = Math.min(amount, LIFESTEAL_BUDGET - state.healed);
        if (allowed > 0.0f) {
            player.heal(allowed);
            state.healed += allowed;
        }
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 2 != 0) {
            return;
        }
        // Dusk gathers round the wielder, drawing in as the charge builds.
        Vec3d center = hit.player().getPos().add(0.0, 1.0, 0.0);
        double angle = hit.player().age * 0.5;
        double radius = 2.2 - 1.2 * charge;
        Vec3d at = center.add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(charge >= 1.0f ? TURQUOISE : VIOLET, 0.9f), 2, 0.05, 0.0);
    }
}
