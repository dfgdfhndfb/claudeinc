package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionSummoning;
import com.example.bubblegun.summoner.SummonerEntities;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Bubble Bell: a gold bell full of soap. Every ring sends rings of soap energy rolling out ahead, striking all they
 * reach, and rouses the player's minions (stronger and quicker for a while).
 *
 * <p><b>Grand Resonance</b> (ability): the bell rings out in a huge wave all round the player, its echo calls up
 * {@value #SPIRITS} temporary jellyfish spirits that fight for {@value #SPIRIT_TICKS} ticks, and a second wave
 * follows.
 */
public final class BubbleBell extends WhipBehavior {

    public static final double LENGTH = 5.0;
    private static final int COLOR = 0x6ED8FF;
    private static final int GOLD = 0xFFD45A;
    private static final double RING_HALF_ANGLE = 50.0;
    private static final float ROUSE_DAMAGE = 0.12f;
    private static final float ROUSE_HASTE = 0.12f;
    private static final int ROUSE_TICKS = 80;
    private static final double WAVE_RADIUS = 8.0;
    public static final int SPIRITS = 3;
    public static final int SPIRIT_TICKS = 400;
    private static final double SPIRIT_RING = 2.0;

    public BubbleBell() {
        super(LENGTH, MarkType.BUBBLE, COLOR, GOLD);
    }

    @Override
    protected List<LivingEntity> crack(WarriorCombat.Context hit, WarriorMove move, float multiplier,
                                       double knockback, double reach) {
        Vec3d chest = WarriorFx.chest(hit.player());
        Vec3d ahead = chest.add(hit.facing().multiply(reach * 0.5));
        CombatWaves.pulse(hit.world(), chest.add(hit.facing().multiply(0.8)), hit.facing(), 1.0, COLOR, GOLD, 0.8f);
        CombatWaves.pulse(hit.world(), ahead, hit.facing(), 1.6 + 0.4 * multiplier, GOLD, COLOR, 0.7f);
        hit.world().spawnParticles(ParticleTypes.NOTE, chest.x, chest.y + 0.6, chest.z, 1, 0.0, 0.0, 0.0, 0.6);
        MinionOrders.buff(hit.player(), MinionOrders.Buff.DAMAGE, ROUSE_DAMAGE, ROUSE_TICKS);
        MinionOrders.buff(hit.player(), MinionOrders.Buff.ATTACK_SPEED, ROUSE_HASTE, ROUSE_TICKS);
        List<LivingEntity> targets = hit.sweep(reach, RING_HALF_ANGLE);
        lash(hit, move, targets, multiplier * 0.8f, knockback + 0.2);
        return targets;
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        Vec3d feet = hit.player().getPos();
        Vec3d chest = WarriorFx.chest(hit.player());
        if (strike == 1) {
            CombatWaves.seal(hit.world(), feet.add(0.0, 0.05, 0.0), new Vec3d(0.0, 1.0, 0.0), SPIRIT_RING + 1.0, COLOR,
                    GOLD, 0.9f);
            for (int index = 0; index < SPIRITS; index++) {
                double angle = index * Math.PI * 2.0 / SPIRITS;
                MinionEntity spirit = SummonerEntities.GLOW_JELLYFISH.create(hit.world());
                if (spirit == null) {
                    continue;
                }
                Vec3d at = feet.add(Math.cos(angle) * SPIRIT_RING, 1.0, Math.sin(angle) * SPIRIT_RING);
                spirit.refreshPositionAndAngles(at.x, at.y, at.z, hit.player().getYaw(), 0.0f);
                MinionSummoning.summonTemporary(hit.world(), hit.player(), spirit, SPIRIT_TICKS);
                CombatWaves.burst(hit.world(), at, 1.0, COLOR, GOLD, 0.7f);
            }
            return;
        }
        // The waves: the first rings out, the last echoes back a little weaker.
        double radius = last ? WAVE_RADIUS * 0.8 : WAVE_RADIUS;
        CombatWaves.ground(hit.world(), feet, radius, COLOR, GOLD, last ? 0.9f : 1.2f);
        CombatWaves.burst(hit.world(), chest, radius * 0.5, GOLD, COLOR, last ? 0.8f : 1.1f);
        CombatWaves.sweep(hit.world(), chest, radius * 0.7, COLOR, GOLD, 0.9f);
        hit.world().spawnParticles(ParticleTypes.NOTE, chest.x, chest.y + 1.0, chest.z, hit.particles(8), 1.5, 0.6,
                1.5, 1.0);
        for (LivingEntity target : hit.around(chest, radius)) {
            if (hit.hit(target, last ? 0.8f : 1.1f, 0.8, chest)) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.BUBBLE, 1);
            }
        }
        MinionOrders.buff(hit.player(), MinionOrders.Buff.DAMAGE, ROUSE_DAMAGE * 2.5f, ROUSE_TICKS * 2);
        MinionOrders.buff(hit.player(), MinionOrders.Buff.ATTACK_SPEED, ROUSE_HASTE * 2.5f, ROUSE_TICKS * 2);
        hit.shake(last ? 0.3f : 0.6f);
    }
}
