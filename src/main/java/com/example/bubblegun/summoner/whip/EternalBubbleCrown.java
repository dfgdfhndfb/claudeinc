package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionSummoning;
import com.example.bubblegun.summoner.SummonerEntities;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Eternal Bubble Crown: a crown floating over the player's hand, bubble crystals circling the player, one for each
 * of their minions (the client draws them). Its blows are volleys of crystal shards at up to
 * {@value #MAX_SHARDS} creatures ahead, crowning them with the Sovereign Mark.
 *
 * <p><b>Eternal Court</b> (ability): a seal opens under the player and a crown of light over them, then a court of
 * magical creatures appears round them (crystal knights, soap dancers and an astral guardian) and fights for
 * {@value #COURT_TICKS} ticks; the court's first blows are all ready at once.
 */
public final class EternalBubbleCrown extends WhipBehavior {

    public static final double LENGTH = 10.0;
    private static final int GOLD = 0xFFD45A;
    private static final int PINK = 0xFF7AD9;
    private static final int MAX_SHARDS = 3;
    private static final double VOLLEY_HALF_ANGLE = 30.0;
    private static final double SPECIAL_REACH = 20.0;
    public static final int COURT_TICKS = 400;
    private static final double COURT_RING = 2.5;
    /** Who the court is: two crystal knights, two soap dancers and an astral guardian. */
    private static final List<EntityType<? extends MinionEntity>> COURT = List.of(SummonerEntities.CRYSTAL_GUARDIAN,
            SummonerEntities.SOAP_DANCER, SummonerEntities.ASTRAL_GUARDIAN, SummonerEntities.SOAP_DANCER,
            SummonerEntities.CRYSTAL_GUARDIAN);

    public EternalBubbleCrown() {
        super(LENGTH, MarkType.SOVEREIGN, GOLD, PINK);
    }

    @Override
    protected List<LivingEntity> crack(WarriorCombat.Context hit, WarriorMove move, float multiplier,
                                       double knockback, double reach) {
        List<LivingEntity> ahead = hit.sweep(reach, VOLLEY_HALF_ANGLE);
        List<LivingEntity> struck = new ArrayList<>(ahead.subList(0, Math.min(MAX_SHARDS, ahead.size())));
        Vec3d over = hit.player().getEyePos().add(0.0, 0.4, 0.0);
        if (struck.isEmpty()) {
            CombatWaves.cut(hit.world(), over, over.add(hit.look().multiply(reach * 0.6)), GOLD, PINK, 0.4f);
        }
        for (int index = 0; index < struck.size(); index++) {
            LivingEntity target = struck.get(index);
            double angle = hit.player().age * 0.1 + index * Math.PI * 2.0 / MAX_SHARDS;
            Vec3d from = over.add(Math.cos(angle) * 1.0, 0.0, Math.sin(angle) * 1.0);
            CombatWaves.cut(hit.world(), from, middle(target), GOLD, PINK, 0.6f + 0.2f * multiplier);
            if (hit.hit(target, multiplier * (index == 0 ? 1.0f : 0.6f), knockback * 0.5, from)) {
                onLash(hit, move, target);
            }
        }
        return struck;
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        Vec3d feet = hit.player().getPos();
        switch (strike) {
            case 0 -> {
                CombatWaves.seal(hit.world(), feet.add(0.0, 0.05, 0.0), new Vec3d(0.0, 1.0, 0.0), COURT_RING + 2.0,
                        GOLD, PINK, 1.1f);
                CombatWaves.crown(hit.world(), feet.add(0.0, hit.player().getHeight() + 0.6, 0.0), 1.2, GOLD, PINK,
                        1.0f);
            }
            case 1 -> {
                for (int index = 0; index < COURT.size(); index++) {
                    MinionEntity courtier = COURT.get(index).create(hit.world());
                    if (courtier == null) {
                        continue;
                    }
                    double angle = index * Math.PI * 2.0 / COURT.size();
                    Vec3d at = ground(hit.world(), feet.add(Math.cos(angle) * COURT_RING, 1.0,
                            Math.sin(angle) * COURT_RING));
                    courtier.refreshPositionAndAngles(at.x, at.y, at.z, hit.player().getYaw(), 0.0f);
                    MinionSummoning.summonTemporary(hit.world(), hit.player(), courtier, COURT_TICKS);
                    CombatWaves.burst(hit.world(), at.add(0.0, 1.0, 0.0), 1.2, GOLD, PINK, 0.8f);
                    hit.world().spawnParticles(ParticleTypes.END_ROD, at.x, at.y + 1.0, at.z, hit.particles(10), 0.4,
                            0.6, 0.4, 0.05);
                }
                CombatWaves.ground(hit.world(), feet, COURT_RING + 2.0, GOLD, PINK, 1.0f);
            }
            default -> {
                LivingEntity aimed = aimed(hit, SPECIAL_REACH);
                if (aimed != null) {
                    MinionOrders.focus(hit.player(), aimed, COURT_TICKS / 2);
                    MinionMarks.apply(hit.world(), hit.player(), aimed, MarkType.SOVEREIGN, 1);
                    CombatWaves.cut(hit.world(), WarriorFx.chest(hit.player()), middle(aimed), GOLD, PINK, 1.0f);
                }
                MinionOrders.syncStrike(hit.player());
                MinionOrders.buff(hit.player(), MinionOrders.Buff.DAMAGE, 0.4f, COURT_TICKS);
                MinionOrders.buff(hit.player(), MinionOrders.Buff.SPEED, 0.3f, COURT_TICKS);
                CombatWaves.flash(hit.world(), WarriorFx.chest(hit.player()).add(0.0, 1.0, 0.0), 2.0, GOLD, PINK,
                        1.0f);
                if (last) {
                    hit.shake(0.4f);
                }
            }
        }
    }
}
