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
import net.minecraft.util.math.Vec3d;

/**
 * Worldsplitter Greatblade, the legendary weapon of the class: a vast pearl-layered blade split by a glowing
 * rainbow crack, gold and dark metal at the hilt, fragments floating round the blade and small glowing runes. A
 * heavy horizontal blow, a vertical blow that cracks the ground, a strike behind a short dash, a double slash, a
 * plunge from the air, and a charged blow that, charged far enough, throws an energy wave ahead.
 *
 * <p><b>Worldsplitter</b> (special): the blade is raised and energy gathers round it from all sides for a moment
 * (three pulses drawn in), then it comes down: a vast glowing cut opens in the air ahead, a wave of energy runs far
 * along the ground, everything in front takes very heavy damage, and rainbow cracks split the ground and slowly
 * close ({@link RiftEntity}).
 */
public final class WorldsplitterGreatblade implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.WORLDSPLITTER_GREATBLADE;

    private static final int PEARL = 0xF4EEFF;
    private static final int GOLD = 0xFFD45A;
    private static final double WAVE_LENGTH = 14.0;
    private static final double MASTER_WAVE_LENGTH = 18.0;
    private static final double GATHER_RADIUS = 3.0;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        ParticleEffect pearl = WarriorFx.dust(PEARL, 1.2f);
        ParticleEffect gold = WarriorFx.dust(GOLD, 1.0f);
        switch (move) {
            case EQUIP -> {
                Vec3d at = hit.player().getPos().add(0.0, 1.2, 0.0);
                WarriorFx.burst(world, at, WarriorFx.rainbow(0.0f, 1.0f), 6, 0.5, 0.02);
                WarriorFx.burst(world, at, WarriorFx.rainbow(0.5f, 1.0f), 6, 0.5, 0.02);
                WarriorFx.ring(world, hit.player().getPos().add(0.0, 0.1, 0.0), 1.2, gold, 16, 0.0);
            }
            case COMBO_1 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.85, 60.0, -5.0, pearl, 22);
                WarriorFx.arc(world, hit.player(), reach * 0.7, 60.0, -5.0, WarriorFx.rainbow(0.3f, 1.0f), 14);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.5, 110.0), 1.0f, 0.6, 0.2f);
                hit.shake(0.25f);
            }
            case COMBO_2 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 25.0, 85.0, pearl, 18);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.5, 40.0), 1.4f, 0.8, 0.3f);
                Vec3d landing = HeavyMoves.groundAhead(hit.player(), 2.0);
                WarriorFx.line(world, landing, HeavyMoves.groundAhead(hit.player(), 5.0).add(0.0, 0.1, 0.0),
                        WarriorFx.rainbow(0.6f, 1.0f), 12);
                hit.shake(0.35f);
            }
            case COMBO_3 -> {
                HeavyMoves.dash(hit.player(), 1.0);
                WarriorFx.arc(world, hit.player(), reach + 0.5, 45.0, 20.0, gold, 16);
                HeavyMoves.strike(hit, hit.sweep(reach + 1.5, 50.0), 1.3f, 0.7, 0.2f);
            }
            case COMBO_4 -> {
                double tilt = hit.strike() == 0 ? -35.0 : 35.0;
                WarriorFx.arc(world, hit.player(), reach * 0.8, 50.0, tilt, pearl, 16);
                WarriorFx.arc(world, hit.player(), reach * 0.65, 50.0, tilt,
                        WarriorFx.rainbow(hit.strike() * 0.5f, 1.0f), 10);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.4, 90.0), 0.9f, 0.4, 0.2f);
            }
            case AIR -> plunge(hit, gold);
            case CHARGED -> chargedBlow(hit, power, pearl);
            case COUNTER -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 50.0, 60.0, gold, 18);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.5, 60.0), 1.8f, 1.0, 0.4f);
            }
            case SPECIAL -> {
                if (hit.lastStrike()) {
                    worldsplitter(hit, pearl);
                } else {
                    gather(hit);
                }
            }
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** From the air: the blade driven into the ground, a ring of force round it. */
    private static void plunge(WarriorCombat.Context hit, ParticleEffect gold) {
        Vec3d landing = hit.player().getPos();
        for (LivingEntity target : hit.around(landing, 3.0)) {
            hit.hit(target, 1.6f, 0.8, landing);
        }
        ShockwaveEntity.start(hit.world(), hit.player(), landing, new ShockwaveEntity.Wave(
                ShockwaveEntity.Shape.RING, 4.0, 0.0, 8, hit.damage(0.6f), 0.2f, 0.6, 0.25, 0, 0, gold));
        hit.shake(0.5f);
    }

    /** The charged blow: wider and harder with the charge; from half a charge it throws an energy wave too. */
    private static void chargedBlow(WarriorCombat.Context hit, float power, ParticleEffect pearl) {
        double reach = hit.reach() + power;
        WarriorFx.arc(hit.world(), hit.player(), reach * 0.85, 60.0 + 40.0 * power, 10.0, pearl,
                22 + Math.round(18 * power));
        WarriorFx.arc(hit.world(), hit.player(), reach * 0.7, 60.0 + 40.0 * power, 10.0,
                WarriorFx.rainbow(0.8f, 1.2f), 16);
        HeavyMoves.strike(hit, hit.sweep(reach, 120.0 + 60.0 * power), 1.2f + 2.0f * power, 0.8 + 0.8 * power,
                0.5f * power);
        if (power >= 0.5f) {
            AbyssalCrescentEntity.launch(hit.world(), hit.player(), 3.0f + 2.0f * power,
                    hit.damage(0.8f + 0.8f * power), hit.sounds().hit());
        }
        hit.shake(0.3f + 0.5f * power);
    }

    /** Energy gathering round the raised blade: motes drawn in from all round, a little closer each pulse. */
    private static void gather(WarriorCombat.Context hit) {
        ServerWorld world = hit.world();
        ServerPlayerEntity player = hit.player();
        Vec3d blade = player.getPos().add(0.0, player.getHeight() + 1.2, 0.0);
        double radius = GATHER_RADIUS - hit.strike() * 0.6;
        int motes = 10 + hit.strike() * 4;
        for (int i = 0; i < motes; i++) {
            double angle = Math.PI * 2.0 * i / motes + hit.strike();
            double height = (i % 3 - 1) * 0.8;
            Vec3d from = blade.add(Math.cos(angle) * radius, height - 1.0, Math.sin(angle) * radius);
            WarriorFx.line(world, from, blade, WarriorFx.rainbow(i / (float) motes, 0.8f), 5);
        }
        world.spawnParticles(ParticleTypes.END_ROD, blade.x, blade.y, blade.z, 4 + hit.strike() * 2, 0.2, 0.4,
                0.2, 0.02);
        hit.sound(hit.sounds().charge(), 0.8f, 0.8f + hit.strike() * 0.2f);
        hit.shake(0.08f + hit.strike() * 0.06f);
    }

    /** Worldsplitter's release: the blow, the cut in the air, the wave, the cracks in the ground. */
    private static void worldsplitter(WarriorCombat.Context hit, ParticleEffect pearl) {
        ServerWorld world = hit.world();
        ServerPlayerEntity player = hit.player();
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        double length = master ? MASTER_WAVE_LENGTH : WAVE_LENGTH;
        HeavyMoves.strike(hit, hit.sweep(hit.reach() + 2.0, 40.0), 3.5f, 1.5, 1.0f);
        Vec3d start = HeavyMoves.groundAhead(player, 1.5);
        ShockwaveEntity.start(world, player, start, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.LINE, length,
                3.0, 14, hit.damage(2.2f), 0.6f, 1.2, 0.45, 0, 0, pearl));
        float yaw = player.getYaw();
        RiftEntity.open(world, player.getPos(), yaw, (float) length);
        Vec3d cut = HeavyMoves.groundAhead(player, 3.0).add(0.0, 1.5, 0.0);
        world.spawnParticles(ParticleTypes.FLASH, cut.x, cut.y, cut.z, 1, 0.0, 0.0, 0.0, 0.0);
        WarriorFx.burst(world, cut, ParticleTypes.EXPLOSION_EMITTER, 1, 0.0, 0.0);
        WarriorFx.burst(world, cut, ModParticles.SOAP_BUBBLE, hit.particles(20), 1.5, 0.15);
        hit.sound(hit.sounds().crit(), 1.2f, 0.6f);
        hit.shake(1.0f);
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 2 != 0) {
            return;
        }
        Vec3d blade = hit.player().getPos().add(0.0, hit.player().getHeight() + 0.6, 0.0);
        WarriorFx.burst(hit.world(), blade, WarriorFx.rainbow(hit.player().age * 0.03f, 0.8f),
                charge >= 1.0f ? 4 : 2, 0.4 * (1.0 - charge) + 0.1, 0.01);
        if (charge >= 1.0f) {
            hit.world().spawnParticles(ParticleTypes.END_ROD, blade.x, blade.y, blade.z, 1,
                    0.1, 0.3, 0.1, 0.01);
        }
    }
}
