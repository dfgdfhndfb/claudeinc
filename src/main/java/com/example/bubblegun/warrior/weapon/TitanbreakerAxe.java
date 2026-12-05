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
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Titanbreaker Axe: a giant two-handed axe with a broad blade on one side and a heavy crystal spike on the other,
 * gold fittings, and red-orange energy cracks glowing through its worn steel. Its blows pierce armour and crack it
 * open (Sundered), so armoured foes stay vulnerable.
 *
 * <p><b>Titan Breaker</b> (special): the axe wound up and brought down with everything behind it: huge damage
 * against armour, a directed shockwave ahead, and every foe it touches sundered.
 */
public final class TitanbreakerAxe implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.TITANBREAKER_AXE;

    private static final int EMBER = 0xFF6A2A;
    private static final int GOLD = 0xFFC24A;
    private static final float PIERCE = 0.5f;
    private static final int SUNDER_TICKS = 100;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        double reach = hit.reach();
        ParticleEffect ember = WarriorFx.dust(EMBER, 1.3f);
        ParticleEffect gold = WarriorFx.dust(GOLD, 1.1f);
        switch (move) {
            case EQUIP -> {
                WarriorFx.burst(world, hit.player().getPos().add(0.0, 1.3, 0.0), ember, 12, 0.5, 0.05);
                WarriorFx.burst(world, hit.player().getPos().add(0.0, 1.3, 0.0), ParticleTypes.SMALL_FLAME, 4, 0.4,
                        0.02);
            }
            case COMBO_1 -> {
                WarriorFx.arc(world, hit.player(), reach + 0.3, 80.0, 10.0, ember, 18);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.8, 80.0), 1.1f, 0.9, PIERCE);
            }
            case COMBO_2 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 25.0, 90.0, ember, 12);
                for (LivingEntity target : HeavyMoves.strike(hit, hit.sweep(reach + 0.4, 25.0), 1.5f, 0.5,
                        PIERCE)) {
                    HeavyMoves.sunder(target, hit.player(), 1, SUNDER_TICKS);
                }
                hit.shake(0.45f);
            }
            case COMBO_3 -> {
                WarriorFx.arc(world, hit.player(), reach * 0.7, 50.0, 20.0, gold, 10);
                for (LivingEntity target : HeavyMoves.strike(hit, hit.sweep(reach, 50.0), 0.8f, 1.4, 0.0f)) {
                    HeavyMoves.stun(target, hit.player(), 15);
                }
            }
            case COMBO_4 -> {
                HeavyMoves.dash(hit.player(), 0.9);
                WarriorFx.arc(world, hit.player(), reach + 1.0, 40.0, 0.0, ember, 14);
                HeavyMoves.strike(hit, hit.sweep(reach + 1.8, 40.0), 1.2f, 1.0, PIERCE);
            }
            case AIR -> {
                WarriorFx.arc(world, hit.player(), reach * 0.8, 30.0, 80.0, ember, 12);
                for (LivingEntity target : HeavyMoves.strike(hit, hit.sweep(reach + 0.5, 35.0), 1.4f, 0.6,
                        PIERCE)) {
                    HeavyMoves.sunder(target, hit.player(), 1, SUNDER_TICKS);
                }
                hit.shake(0.5f);
            }
            case CHARGED -> {
                WarriorFx.arc(world, hit.player(), reach + 0.4, 45.0, 60.0, ember, 16 + Math.round(12 * power));
                int level = power >= 1.0f ? 2 : 1;
                for (LivingEntity target : HeavyMoves.strike(hit, hit.sweep(reach + 0.6, 45.0),
                        1.3f + 2.0f * power, 0.8 + 0.5 * power, PIERCE + power)) {
                    HeavyMoves.sunder(target, hit.player(), level, SUNDER_TICKS);
                }
                hit.shake(0.4f + 0.5f * power);
            }
            case COUNTER -> {
                WarriorFx.arc(world, hit.player(), reach, 60.0, 30.0, gold, 14);
                HeavyMoves.strike(hit, hit.sweep(reach + 0.5, 60.0), 1.6f, 1.0, PIERCE);
            }
            case SPECIAL -> titanBreaker(hit, ember);
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** Titan Breaker: a mighty armour-breaking blow and a directed shockwave. */
    private static void titanBreaker(WarriorCombat.Context hit, ParticleEffect ember) {
        ServerWorld world = hit.world();
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        int level = master ? 3 : 2;
        for (LivingEntity target : HeavyMoves.strike(hit, hit.sweep(hit.reach() + 0.8, 40.0), 3.0f, 1.2, 2.0f)) {
            HeavyMoves.sunder(target, hit.player(), level, SUNDER_TICKS + 60);
        }
        Vec3d point = HeavyMoves.groundAhead(hit.player(), 1.5);
        ShockwaveEntity.start(world, hit.player(), point, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.LINE,
                master ? 11.0 : 8.0, 2.0, 10, hit.damage(1.2f), 1.0f, 1.0, 0.3, 0, level, ember));
        WarriorFx.burst(world, point.add(0.0, 0.5, 0.0), ParticleTypes.LAVA, 8, 0.4, 0.0);
        WarriorFx.burst(world, point.add(0.0, 0.5, 0.0), ModParticles.SOAP_BUBBLE, 20, 0.8, 0.15);
        hit.shake(0.9f);
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 3 != 0) {
            return;
        }
        Vec3d at = hit.player().getPos().add(0.0, 2.0, 0.0);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(EMBER, 0.7f + 0.7f * charge), charge >= 1.0f ? 5 : 2, 0.35,
                0.02);
        if (charge >= 1.0f) {
            WarriorFx.burst(hit.world(), at, ParticleTypes.SMALL_FLAME, 2, 0.3, 0.01);
        }
    }
}
