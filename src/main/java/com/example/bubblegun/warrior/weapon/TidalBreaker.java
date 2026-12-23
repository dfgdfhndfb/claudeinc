package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Tidal Breaker: a legendary two-handed ocean hammer. Its blows carry compressed
 * water pressure; consecutive hits build an Ocean Pressure streak, which feeds
 * the charged Ocean Breaker and the multi-stage World Tidebreaker.
 */
public final class TidalBreaker implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.TIDAL_BREAKER;

    private static final int DEEP = 0x063B66;
    private static final int TIDE = 0x08BFD0;
    private static final int FOAM = 0xDDFBFF;
    private static final int PEARL = 0xB8F4F2;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        switch (move) {
            case EQUIP -> {
                Vec3d at = hit.player().getPos().add(0.0, 0.12, 0.0);
                WarriorFx.ring(world, at, 1.8, WarriorFx.dust(TIDE, 1.2f), 24, 0.015);
                WarriorFx.burst(world, at.add(0.0, 1.4, 0.0), WarriorFx.dust(PEARL, 1.1f), 14, 0.6, 0.025);
                hit.shake(0.25f);
            }
            case COMBO_1 -> {
                HeavyMoves.strike(hit, hit.sweep(reach + 0.8, 105.0), 1.0f, 0.7, 0.15f);
                CombatWaves.sweep(world, WarriorFx.chest(hit.player()), reach + 0.7, TIDE, FOAM, 0.55f);
            }
            case COMBO_2 -> {
                HeavyMoves.strike(hit, hit.sweep(reach + 0.6, 55.0), 1.35f, 1.0, 0.2f);
                Vec3d point = HeavyMoves.groundAhead(hit.player(), 1.8);
                tideRing(hit, point, 2.7, 0.45f);
                hit.shake(0.35f);
            }
            case COMBO_3 -> {
                Vec3d point = hit.player().getPos().add(0.0, 0.1, 0.0);
                HeavyMoves.strike(hit, hit.around(point, 3.1), 1.0f, 0.8, 0.1f);
                tideRing(hit, point, 3.4, 0.5f);
                hit.shake(0.45f);
            }
            case COMBO_4 -> {
                HeavyMoves.dash(hit.player(), 0.75);
                HeavyMoves.strike(hit, hit.sweep(reach + 1.6, 45.0), 1.5f, 1.2, 0.25f);
                CombatWaves.sweep(world, WarriorFx.chest(hit.player()), reach + 1.4, DEEP, TIDE, 0.85f);
            }
            case AIR -> {
                Vec3d point = hit.player().getPos();
                HeavyMoves.strike(hit, hit.around(point, 3.2), 1.3f, 1.0, 0.2f);
                tideRing(hit, point, 4.0, 0.65f);
                hit.shake(0.55f);
            }
            case CHARGED -> oceanBreaker(hit, power);
            case SPECIAL -> {
                if (hit.lastStrike()) {
                    worldTidebreaker(hit);
                } else {
                    gatherPressure(hit);
                }
            }
            case COUNTER -> {
                HeavyMoves.strike(hit, hit.sweep(reach + 0.7, 70.0), 1.7f, 1.1, 0.35f);
                CombatWaves.sweep(world, WarriorFx.chest(hit.player()), reach + 0.8, FOAM, TIDE, 0.7f);
            }
            default -> {
                // Equip, charge and block poses are animated by the shared warrior system.
            }
        }
    }

    /**
     * Ocean Pressure is represented by the warrior system's hit streak: maintaining
     * a sequence of clean hits increases the pressure multiplier without adding a
     * second, unsynchronised per-player combat state.
     */
    private static float pressure(WarriorCombat.Context hit) {
        return Math.min(1.0f, hit.streak() / 8.0f);
    }

    private static void oceanBreaker(WarriorCombat.Context hit, float charge) {
        ServerWorld world = hit.world();
        float pressure = pressure(hit);
        float force = Math.min(1.0f, charge * 0.72f + pressure * 0.28f);
        double distance = 2.0 + force * 2.0;
        Vec3d point = HeavyMoves.groundAhead(hit.player(), distance);
        HeavyMoves.strike(hit, hit.sweep(hit.reach() + 1.0 + force, 115.0),
                1.25f + force * 1.4f, 0.9 + force * 0.8, 0.2f + force * 0.25f);
        ShockwaveEntity.start(world, hit.player(), point, new ShockwaveEntity.Wave(
                ShockwaveEntity.Shape.LINE, 7.0 + force * 5.0, 2.2 + force, 12,
                hit.damage(0.55f + force * 0.75f), 0.35f, 0.9 + force, 0.45 + force * 0.35,
                0, 0, WarriorFx.dust(TIDE, 1.5f)));
        tideRing(hit, point, 3.0 + force * 2.0, 0.8f + force * 0.4f);
        WarriorFx.burst(world, point.add(0.0, 0.8, 0.0), ModParticles.SOAP_BUBBLE,
                hit.particles(24 + Math.round(force * 20)), 1.4 + force, 0.16);
        world.spawnParticles(ParticleTypes.SPLASH, point.x, point.y + 0.5, point.z,
                hit.particles(18 + Math.round(force * 12)), 1.0 + force, 0.35, 1.0 + force, 0.12);
        hit.sound(hit.sounds().charged(), 1.0f, 0.72f + force * 0.25f);
        hit.shake(0.45f + force * 0.5f);
    }

    /** The first three beats pull water motes into the hammer's core. */
    private static void gatherPressure(WarriorCombat.Context hit) {
        ServerWorld world = hit.world();
        Vec3d core = hit.player().getPos().add(0.0, hit.player().getHeight() + 0.45, 0.0);
        int beat = hit.strike();
        double radius = 4.2 - beat * 0.85;
        int count = 12 + beat * 6;
        for (int i = 0; i < count; i++) {
            double angle = i * Math.PI * 2.0 / count + beat * 0.55;
            double y = Math.sin(angle * 2.0 + beat) * 0.8;
            Vec3d from = core.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
            WarriorFx.line(world, from, core, WarriorFx.dust(i % 3 == 0 ? FOAM : TIDE, 1.0f), 4);
        }
        WarriorFx.ring(world, hit.player().getPos().add(0.0, 0.15, 0.0),
                1.2 + beat * 0.7, WarriorFx.dust(TIDE, 1.0f), 16 + beat * 4, 0.025);
        world.spawnParticles(ParticleTypes.BUBBLE, core.x, core.y, core.z, hit.particles(8 + beat * 4),
                0.35, 0.5, 0.35, 0.025);
        hit.sound(hit.sounds().charge(), 0.85f, 0.75f + beat * 0.16f);
        hit.shake(0.08f + beat * 0.08f);
    }

    /** The final special beat releases the compressed ocean as a travelling wall of water. */
    private static void worldTidebreaker(WarriorCombat.Context hit) {
        ServerWorld world = hit.world();
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        float pressure = pressure(hit);
        double length = (master ? 19.0 : 15.0) + pressure * 2.0;
        Vec3d origin = HeavyMoves.groundAhead(hit.player(), 1.6);
        HeavyMoves.strike(hit, hit.sweep(hit.reach() + 2.0, 65.0),
                2.2f + pressure * 0.9f, 1.4, 0.7f);
        ShockwaveEntity.start(world, hit.player(), origin, new ShockwaveEntity.Wave(
                ShockwaveEntity.Shape.LINE, length, 3.8, 18,
                hit.damage(1.45f + pressure * 0.45f), 0.45f, 1.35, 0.75,
                25, 0, WarriorFx.dust(TIDE, 1.8f)));
        ShockwaveEntity.start(world, hit.player(), origin, new ShockwaveEntity.Wave(
                ShockwaveEntity.Shape.RING, master ? 8.5 : 7.0, 0.0, 16,
                0.0f, 0.0f, 0.0, 0.0, 0, 0, WarriorFx.dust(FOAM, 1.35f)));
        Vec3d crest = origin.add(hit.facing().multiply(length * 0.45)).add(0.0, 1.2, 0.0);
        CombatWaves.burst(world, crest, 4.0 + pressure, FOAM, TIDE, 1.8f);
        CombatWaves.ground(world, origin.add(0.0, 0.05, 0.0), 5.0 + pressure * 2.0, DEEP, TIDE, 1.4f);
        WarriorFx.burst(world, crest, ModParticles.SOAP_BUBBLE, hit.particles(42), 2.2, 0.18);
        world.spawnParticles(ParticleTypes.SPLASH, crest.x, crest.y, crest.z, hit.particles(36),
                2.2, 1.1, 2.2, 0.18);
        hit.sound(hit.sounds().crit(), 1.2f, 0.62f);
        hit.shake(1.0f);
    }

    private static void tideRing(WarriorCombat.Context hit, Vec3d point, double radius, float strength) {
        ShockwaveEntity.start(hit.world(), hit.player(), point, new ShockwaveEntity.Wave(
                ShockwaveEntity.Shape.RING, radius, 0.0, 8, 0.0f, 0.0f, 0.0, 0.0, 0, 0,
                WarriorFx.dust(TIDE, strength)));
        CombatWaves.ground(hit.world(), point.add(0.0, 0.05, 0.0), radius, DEEP, FOAM, strength);
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 2 != 0) {
            return;
        }
        Vec3d core = hit.player().getPos().add(0.0, hit.player().getHeight() + 0.35, 0.0);
        float pressure = pressure(hit);
        double radius = 0.25 + charge * 0.9 + pressure * 0.25;
        double angle = hit.player().age * 0.24;
        Vec3d mote = core.add(Math.cos(angle) * radius, Math.sin(angle * 1.7) * 0.35,
                Math.sin(angle) * radius);
        WarriorFx.burst(hit.world(), mote, WarriorFx.dust(charge >= 1.0f ? FOAM : TIDE, 0.9f + charge),
                charge >= 1.0f ? 4 : 2, 0.12, 0.015);
        if (charge >= 1.0f) {
            hit.world().spawnParticles(ParticleTypes.BUBBLE, core.x, core.y, core.z, 2, 0.15, 0.15, 0.15, 0.02);
        }
    }
}
