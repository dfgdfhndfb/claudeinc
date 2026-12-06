package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionSummoning;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Abyssal Conductor: a conductor's staff of dark silver with violet rings floating round its head. Its strokes shoot
 * notes of abyssal light at the creature aimed at (marking it); its charged stroke also changes how the minions
 * hold together, one formation after another: free, guarding the player, in a ring round them, and free again.
 *
 * <p><b>Abyssal Orchestra</b> (ability): every minion plays its own part: one after another each sends its note
 * into the chosen creature, and on the last beat the whole orchestra strikes together.
 */
public final class AbyssalConductor extends WhipBehavior {

    public static final double LENGTH = 12.0;
    private static final int COLOR = 0xA060E8;
    private static final int SILVER = 0xC8CCD8;
    private static final double SPECIAL_REACH = 16.0;
    private static final int FORMATION_TICKS = 1200;
    private static final float PART_SHARE = 0.7f;
    private static final float TUTTI_SHARE = 0.35f;
    private static final MinionOrders.Mode[] FORMATIONS = {MinionOrders.Mode.FREE, MinionOrders.Mode.GUARD,
            MinionOrders.Mode.FORMATION};

    /** Each player's place in the round of formations (forgotten with the player). */
    private final Map<PlayerEntity, Integer> formation = new WeakHashMap<>();

    public AbyssalConductor() {
        super(LENGTH, MarkType.ABYSSAL, COLOR, SILVER);
    }

    @Override
    protected List<LivingEntity> crack(WarriorCombat.Context hit, WarriorMove move, float multiplier,
                                       double knockback, double reach) {
        if (move == WarriorMove.CHARGED) {
            nextFormation(hit);
        }
        Vec3d tip = hit.player().getEyePos().add(hit.look().multiply(1.2)).add(0.0, -0.2, 0.0);
        LivingEntity target = aimed(hit, reach);
        Vec3d end = target != null ? middle(target) : tip.add(hit.look().multiply(reach * 0.7));
        CombatWaves.cut(hit.world(), tip, end, COLOR, SILVER, 0.6f + 0.3f * multiplier);
        CombatWaves.flash(hit.world(), end, 0.6 + 0.3 * multiplier, SILVER, COLOR, 0.6f);
        hit.world().spawnParticles(ParticleTypes.NOTE, end.x, end.y + 0.3, end.z, 1, 0.0, 0.0, 0.0, 0.8);
        if (target == null) {
            return List.of();
        }
        if (hit.hit(target, multiplier, knockback * 0.5, tip)) {
            onLash(hit, move, target);
        }
        return List.of(target);
    }

    /** Moves the minions on to the next formation of the round and tells the player which. */
    private void nextFormation(WarriorCombat.Context hit) {
        PlayerEntity player = hit.player();
        int next = (formation.getOrDefault(player, 0) + 1) % FORMATIONS.length;
        formation.put(player, next);
        MinionOrders.Mode mode = FORMATIONS[next];
        MinionOrders.mode(player, mode, mode == MinionOrders.Mode.FREE ? 0 : FORMATION_TICKS);
        player.sendMessage(Text.translatable("message.bubblegun.conductor_formation",
                Text.translatable("message.bubblegun.formation." + mode.name().toLowerCase()))
                .formatted(Formatting.LIGHT_PURPLE), true);
        CombatWaves.ground(hit.world(), player.getPos(), 3.0, COLOR, SILVER, 0.7f);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        if (strike == 0) {
            LivingEntity aimed = aimed(hit, SPECIAL_REACH);
            if (aimed != null) {
                hit.focus(aimed);
                MinionOrders.focus(hit.player(), aimed, 200);
            }
            CombatWaves.seal(hit.world(), hit.player().getPos().add(0.0, 0.05, 0.0), new Vec3d(0.0, 1.0, 0.0), 3.5,
                    COLOR, SILVER, 0.8f);
        }
        LivingEntity target = hit.focus();
        if (target == null) {
            return;
        }
        List<MinionEntity> orchestra = MinionSummoning.minionsOf(hit.world(), hit.player());
        Vec3d at = middle(target);
        if (!last) {
            // One part after another: the strike's minion plays (or the conductor itself, without an orchestra).
            Vec3d from;
            if (orchestra.isEmpty()) {
                from = WarriorFx.chest(hit.player());
            } else {
                MinionEntity musician = musician(orchestra, strike);
                from = musician.getPos().add(0.0, musician.getHeight() * 0.6, 0.0);
            }
            CombatWaves.cut(hit.world(), from, at, COLOR, SILVER, 0.8f);
            CombatWaves.flash(hit.world(), from, 0.7, SILVER, COLOR, 0.6f);
            hit.world().spawnParticles(ParticleTypes.NOTE, from.x, from.y + 0.5, from.z, 1, 0.0, 0.0, 0.0,
                    (strike % 24) / 24.0);
            if (hit.hit(target, PART_SHARE, 0.1, from)) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.ABYSSAL, 1);
            }
            return;
        }
        for (MinionEntity minion : orchestra) {
            CombatWaves.cut(hit.world(), minion.getPos().add(0.0, minion.getHeight() * 0.6, 0.0), at, COLOR, SILVER,
                    1.0f);
        }
        CombatWaves.burst(hit.world(), at, 2.0 + 0.2 * orchestra.size(), COLOR, SILVER, 1.1f);
        hit.hit(target, 1.2f + TUTTI_SHARE * orchestra.size(), 0.6);
        MinionOrders.syncStrike(hit.player());
        hit.shake(0.5f);
    }

    /** The minion playing the {@code strike}th part (the orchestra plays round again if it is small). */
    private static MinionEntity musician(List<MinionEntity> orchestra, int strike) {
        return orchestra.get(strike % orchestra.size());
    }
}
