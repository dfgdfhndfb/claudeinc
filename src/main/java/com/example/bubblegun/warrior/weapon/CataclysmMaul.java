package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Cataclysm Maul: a huge two-handed war hammer, two massive scarred faces with a blazing bubble core between them,
 * crystal studs on its bands. Slow and crushing: its blows stun lesser foes and break the ground.
 *
 * <p><b>Ground Collapse</b> (special): the maul raised high and slammed into the ground, a great ring of shock
 * spreading out, throwing up stone and soap, hurting and stunning everything around.
 */
public final class CataclysmMaul implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.CATACLYSM_MAUL;

    private static final int CORE = 0x7FD8FF;
    private static final int IRON = 0x6E6A78;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        ParticleEffect core = WarriorFx.dust(CORE, 1.3f);
        ParticleEffect iron = WarriorFx.dust(IRON, 1.5f);
        switch (move) {
            case EQUIP -> {
                Vec3d at = HeavyMoves.groundAhead(hit.player(), 1.0);
                ground(world, at, 10);
                WarriorFx.burst(world, at.add(0.0, 0.8, 0.0), core, 10, 0.4, 0.05);
                hit.shake(0.35f);
            }
            case COMBO_1 -> {
                WarriorFx.arc(world, hit.player(), reach + 0.4, 90.0, 15.0, iron, 18);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.8, 90.0), 1.0f, 1.3, 0.1f);
            }
            case COMBO_2 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 25.0, 90.0, core, 12);
                stunAll(hit, HeavyMoves.strike(hit, hit.sweep(reach + 0.5, 30.0), 1.4f, 0.5, 0.2f), 30);
                smallRing(hit, HeavyMoves.groundAhead(hit.player(), 2.0), 2.0, core);
            }
            case COMBO_3 -> {
                Vec3d point = HeavyMoves.groundAhead(hit.player(), 1.5);
                stunAll(hit, HeavyMoves.strike(hit, hit.around(point, 3.0), 1.0f, 0.9, 0.1f), 20);
                smallRing(hit, point, 3.5, core);
                hit.shake(0.6f);
            }
            case COMBO_4 -> {
                HeavyMoves.dash(hit.player(), 0.9);
                WarriorFx.arc(world, hit.player(), reach + 1.0, 40.0, 0.0, iron, 14);
                HeavyMoves.strike(hit, hit.sweep(reach + 1.8, 40.0), 1.2f, 1.5, 0.1f);
            }
            case AIR -> {
                Vec3d point = HeavyMoves.groundAhead(hit.player(), 1.0);
                stunAll(hit, HeavyMoves.strike(hit, hit.around(point, 3.0), 1.3f, 1.0, 0.2f), 30);
                smallRing(hit, point, 3.5, core);
                hit.shake(0.7f);
            }
            case CHARGED -> {
                Vec3d point = HeavyMoves.groundAhead(hit.player(), 1.5);
                double radius = 2.5 + 1.5 * power;
                stunAll(hit, HeavyMoves.strike(hit, hit.around(point, radius), 1.2f + 1.8f * power,
                        1.0 + 0.6 * power, 0.3f * power), Math.round(40 * power));
                smallRing(hit, point, radius + 1.0, core);
                hit.shake(0.5f + 0.5f * power);
            }
            case SPECIAL -> collapse(hit, core);
            default -> {
                // Charging and flashes have no impact of their own.
            }
        }
    }

    /** Ground Collapse: a great ring of shock from the slam. */
    private static void collapse(WarriorCombat.Context hit, ParticleEffect core) {
        ServerWorld world = hit.world();
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        Vec3d point = HeavyMoves.groundAhead(hit.player(), 1.2);
        stunAll(hit, HeavyMoves.strike(hit, hit.around(point, 2.0), 2.0f, 1.0, 0.3f), 60);
        ShockwaveEntity.start(world, hit.player(), point, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.RING,
                master ? 9.0 : 7.0, 0.0, 12, hit.damage(1.6f), 0.3f, 0.8, 0.4, 60, 0, core));
        ShockwaveEntity.start(world, hit.player(), point, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.RING,
                master ? 6.0 : 4.5, 0.0, 16, 0.0f, 0.0f, 0.0, 0.0, 0, 0, ParticleTypes.CLOUD));
        ground(world, point, 30);
        WarriorFx.burst(world, point.add(0.0, 0.5, 0.0), ParticleTypes.EXPLOSION_EMITTER, 1, 0.0, 0.0);
        WarriorFx.burst(world, point.add(0.0, 0.8, 0.0), ModParticles.SOAP_BUBBLE, 40, 1.5, 0.25);
        hit.shake(1.0f);
    }

    private static void stunAll(WarriorCombat.Context hit, List<LivingEntity> targets, int ticks) {
        for (LivingEntity target : targets) {
            HeavyMoves.stun(target, hit.player(), ticks);
        }
    }

    private static void smallRing(WarriorCombat.Context hit, Vec3d point, double radius, ParticleEffect particle) {
        ShockwaveEntity.start(hit.world(), hit.player(), point, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.RING,
                radius, 0.0, 6, 0.0f, 0.0f, 0.0, 0.0, 0, 0, particle));
        ground(hit.world(), point, 8);
    }

    /** Stone thrown up where the maul hits the ground. */
    private static void ground(ServerWorld world, Vec3d point, int base) {
        BlockStateParticleEffect dust = HeavyMoves.groundDust(world, point);
        if (dust != null) {
            WarriorFx.burst(world, point.add(0.0, 0.2, 0.0), dust, base, 0.6, 0.3);
        }
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 3 != 0) {
            return;
        }
        Vec3d at = hit.player().getPos().add(0.0, 2.2, 0.0);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(CORE, 0.8f + 0.8f * charge), charge >= 1.0f ? 6 : 2, 0.3,
                0.02);
        if (charge >= 1.0f) {
            WarriorFx.burst(hit.world(), at, ParticleTypes.ELECTRIC_SPARK, 3, 0.4, 0.1);
        }
    }
}
