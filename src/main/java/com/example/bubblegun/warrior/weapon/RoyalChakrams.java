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
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Royal Chakrams: two large round blades with sharp outer edges, an inner ring to hold them by, gold and turquoise
 * metal, pearl inlays and a glowing circular pattern. Light and graceful: spinning slashes up close, a throw that
 * curves out and back to the hand that threw it, both thrown one after the other, a spin in the air, and the
 * charged circular attack, both chakrams flung once round the player.
 *
 * <p><b>Royal Orbit</b> (special): both chakrams circle the player for six seconds (wider at Master), cutting
 * everything that comes near, leaving glowing circles behind them and a vortex of bubbles, then fly back to the
 * hands. A chakram already away from the hand (thrown, or still flying back) cannot be sent again until it is
 * caught: the move goes on with the one in hand.
 */
public final class RoyalChakrams implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.ROYAL_CHAKRAMS;

    private static final int GOLD = 0xFFD45A;
    private static final int TURQUOISE = 0x3FE8D8;
    /** How far around the player to look for its chakrams in flight. */
    private static final double FLIGHT_RANGE = 48.0;
    private static final double THROW_RANGE = 13.0;
    private static final int THROW_TICKS = 10;
    private static final int ORBIT_TICKS = 120;
    private static final double ORBIT_RADIUS = 2.8;
    private static final double MASTER_ORBIT_RADIUS = 3.6;
    private static final double ORBIT_SPEED = 0.3;
    private static final int CHARGED_ORBIT_TICKS = 16;
    private static final int MAIN = 1;
    private static final int OFF = 2;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ParticleEffect gold = WarriorFx.dust(GOLD, 0.9f);
        ParticleEffect turquoise = WarriorFx.dust(TURQUOISE, 0.9f);
        switch (move) {
            case EQUIP -> {
                Vec3d at = hit.player().getPos().add(0.0, 1.1, 0.0);
                WarriorFx.ring(hit.world(), at, 0.7, gold, 14, 0.0);
                WarriorFx.burst(hit.world(), at, ModParticles.SOAP_BUBBLE, 5, 0.4, 0.05);
            }
            case COMBO_1 -> slash(hit, gold, -30.0, 1.0f);
            case COMBO_2 -> slash(hit, turquoise, 30.0, 1.0f);
            case COMBO_3 -> throwOne(hit, move);
            case COMBO_4 -> throwHand(hit, move, hit.strike() == 0 ? MAIN : OFF);
            case AIR -> spin(hit, gold, turquoise, 0.9f);
            case CHARGED -> chargedOrbit(hit, move, power, gold);
            case COUNTER -> spin(hit, gold, turquoise, 1.4f);
            case SPECIAL -> royalOrbit(hit, move);
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** A spinning slash with one chakram in hand. */
    private static void slash(WarriorCombat.Context hit, ParticleEffect particle, double tilt, float multiplier) {
        double reach = hit.reach();
        WarriorFx.arc(hit.world(), hit.player(), reach * 0.7, 60.0, tilt, particle, 12);
        for (LivingEntity target : hit.sweep(reach + 0.4, 60.0)) {
            hit.hit(target, multiplier, 0.25);
        }
    }

    /** Both chakrams whirled round the player in hand. */
    private static void spin(WarriorCombat.Context hit, ParticleEffect gold, ParticleEffect turquoise,
                             float multiplier) {
        Vec3d center = hit.player().getPos().add(0.0, 1.0, 0.0);
        double radius = hit.reach() * 0.6 + 0.6;
        WarriorFx.ring(hit.world(), center, radius, gold, 18, 0.0);
        WarriorFx.ring(hit.world(), center.add(0.0, 0.3, 0.0), radius * 0.85, turquoise, 14, 0.0);
        for (LivingEntity target : hit.around(hit.player().getPos(), radius + 1.0)) {
            hit.hit(target, multiplier, 0.4);
        }
    }

    /** Throws the main hand's chakram, or the off hand's if the main one is away; spins if both are. */
    private static void throwOne(WarriorCombat.Context hit, WarriorMove move) {
        int away = ChakramEntity.away(hit.world(), hit.player(), FLIGHT_RANGE);
        if ((away & MAIN) == 0) {
            toss(hit, move, false);
        } else if ((away & OFF) == 0) {
            toss(hit, move, true);
        } else {
            spin(hit, WarriorFx.dust(GOLD, 0.8f), WarriorFx.dust(TURQUOISE, 0.8f), 0.6f);
        }
    }

    /** Throws one hand's chakram, if it is in hand. */
    private static void throwHand(WarriorCombat.Context hit, WarriorMove move, int hand) {
        if ((ChakramEntity.away(hit.world(), hit.player(), FLIGHT_RANGE) & hand) == 0) {
            toss(hit, move, hand == OFF);
        }
    }

    private static void toss(WarriorCombat.Context hit, WarriorMove move, boolean offHand) {
        ChakramEntity.toss(hit.world(), hit.player(), hit.weapon(), move, offHand, THROW_RANGE, THROW_TICKS, 1.1f,
                0.3);
        hit.sound(hit.sounds().swing(), 0.9f, offHand ? 1.25f : 1.1f);
    }

    /** The charged circular attack: both chakrams in hand flung once round the player, wider the longer held. */
    private static void chargedOrbit(WarriorCombat.Context hit, WarriorMove move, float power, ParticleEffect gold) {
        double radius = 2.5 + 2.0 * power;
        sendRound(hit, move, radius, CHARGED_ORBIT_TICKS, Math.PI * 2.0 / CHARGED_ORBIT_TICKS, 1.0f + 1.2f * power,
                0.5 + 0.5 * power);
        WarriorFx.ring(hit.world(), hit.player().getPos().add(0.0, 1.0, 0.0), radius, gold, 28, 0.05);
        if (power >= 1.0f) {
            hit.shake(0.2f);
        }
    }

    /** Royal Orbit: both chakrams in hand circle the player for six seconds. */
    private static void royalOrbit(WarriorCombat.Context hit, WarriorMove move) {
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        sendRound(hit, move, master ? MASTER_ORBIT_RADIUS : ORBIT_RADIUS, ORBIT_TICKS, ORBIT_SPEED, 0.7f, 0.3);
        Vec3d center = hit.player().getPos().add(0.0, 1.0, 0.0);
        WarriorFx.burst(hit.world(), center, ModParticles.SOAP_BUBBLE, 20, 1.0, 0.1);
    }

    /** Sends each chakram in hand round the player, on opposite sides of the circle. */
    private static void sendRound(WarriorCombat.Context hit, WarriorMove move, double radius, int ticks,
                                  double speed, float multiplier, double knockback) {
        ServerPlayerEntity player = hit.player();
        int away = ChakramEntity.away(hit.world(), player, FLIGHT_RANGE);
        double facing = Math.atan2(hit.facing().z, hit.facing().x);
        if ((away & MAIN) == 0) {
            ChakramEntity.orbit(hit.world(), player, hit.weapon(), move, false, radius, ticks, speed, facing,
                    multiplier, knockback);
        }
        if ((away & OFF) == 0) {
            ChakramEntity.orbit(hit.world(), player, hit.weapon(), move, true, radius, ticks, speed,
                    facing + Math.PI, multiplier, knockback);
        }
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 2 != 0) {
            return;
        }
        Vec3d center = hit.player().getPos().add(0.0, 1.0, 0.0);
        double angle = hit.player().age * 0.6;
        double radius = 0.6 + 0.5 * charge;
        Vec3d at = center.add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(charge >= 1.0f ? GOLD : TURQUOISE, 0.8f), 2, 0.05, 0.0);
    }
}
