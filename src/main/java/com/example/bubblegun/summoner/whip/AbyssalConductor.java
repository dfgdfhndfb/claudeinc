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
 * Abyssal Conductor: a conductor's staff of dark silver with violet rings floating round its head. Its attacks are
 * beats, never cuts: a stave of music runs from the baton to the creature aimed at and its notes land on it with a
 * ring of sound (the second beat echoing onto the creatures round it); the third attack is a crescendo of rings of
 * sound rolling out ahead, ever louder; from the air a downbeat rings out over the ground. Its charged stroke, the
 * cut-off, lands a chord under a seal of sound and changes how the minions hold together, one formation after
 * another: free, guarding the player, in a ring round them, and free again.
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
    /** How tall the stave of music is, blocks. */
    private static final double STAFF_HEIGHT = 0.45;
    /** The second beat rings out this far round the creature, at this share of the damage. */
    private static final double ECHO_RADIUS = 2.5;
    private static final float ECHO_SHARE = 0.5f;
    /** The crescendo: its first ring's reach and how much further each one rolls, its width and damage share. */
    private static final double CRESCENDO_REACH = 4.0;
    private static final double CRESCENDO_GROWTH = 1.5;
    private static final double CRESCENDO_HALF_ANGLE = 35.0;
    private static final float CRESCENDO_SHARE = 0.45f;
    /** How far the downbeat from the air rings out round where it lands. */
    private static final double FERMATA_RADIUS = 2.5;
    /** How much further the cut-off reaches at full charge, blocks. */
    private static final double CUTOFF_EXTRA_REACH = 4.0;
    private static final MinionOrders.Mode[] FORMATIONS = {MinionOrders.Mode.FREE, MinionOrders.Mode.GUARD,
            MinionOrders.Mode.FORMATION};

    /** Each player's place in the round of formations (forgotten with the player). */
    private final Map<PlayerEntity, Integer> formation = new WeakHashMap<>();

    public AbyssalConductor() {
        super(LENGTH, MarkType.ABYSSAL, COLOR, SILVER);
    }

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        switch (move) {
            case COMBO_1 -> beat(hit, move, 1.0f, 0.0);
            case COMBO_2 -> beat(hit, move, hit.strike() == 0 ? 0.85f : 1.0f, hit.strike() == 0 ? 0.0 : ECHO_RADIUS);
            case COMBO_3 -> crescendo(hit, move, hit.strike(), hit.lastStrike());
            case AIR -> fermata(hit, move);
            case CHARGED -> cutoff(hit, move, power);
            default -> super.impact(hit, move, power);
        }
    }

    /**
     * A beat: a stave of music runs from the baton to the creature aimed at, its notes landing on it with a ring
     * of sound. With an {@code echo} radius the beat also rings out onto the creatures round it, more softly.
     */
    private void beat(WarriorCombat.Context hit, WarriorMove move, float multiplier, double echo) {
        Vec3d tip = tip(hit);
        LivingEntity target = aimed(hit, LENGTH);
        Vec3d end = target != null ? middle(target) : tip.add(hit.look().multiply(LENGTH * 0.6));
        CombatWaves.staff(hit.world(), tip, end, STAFF_HEIGHT, COLOR, SILVER, 0.8f);
        CombatWaves.pulse(hit.world(), end, hit.look(), 0.9 + 0.3 * multiplier, SILVER, COLOR, 0.7f);
        hit.world().spawnParticles(ParticleTypes.NOTE, end.x, end.y + 0.4, end.z, 1, 0.0, 0.0, 0.0, 0.8);
        if (target == null) {
            return;
        }
        if (hit.hit(target, multiplier, knockback(0.3), tip)) {
            onLash(hit, move, target);
        }
        if (echo > 0.0) {
            CombatWaves.burst(hit.world(), end, echo, COLOR, SILVER, 0.6f);
            for (LivingEntity near : hit.around(end, echo)) {
                if (near != target) {
                    hit.hit(near, ECHO_SHARE, 0.2, end);
                }
            }
        }
    }

    /**
     * Third attack, a crescendo of three beats: each sends a ring of sound rolling out ahead, each louder, further
     * and wider than the last, striking everything it reaches.
     */
    private void crescendo(WarriorCombat.Context hit, WarriorMove move, int strike, boolean last) {
        double reach = CRESCENDO_REACH + CRESCENDO_GROWTH * strike;
        Vec3d chest = WarriorFx.chest(hit.player());
        Vec3d ring = chest.add(hit.look().multiply(1.2 + 0.9 * strike));
        CombatWaves.pulse(hit.world(), ring, hit.look(), 1.0 + 0.6 * strike, COLOR, SILVER, 0.6f + 0.15f * strike);
        if (last) {
            CombatWaves.flash(hit.world(), chest.add(hit.look().multiply(reach * 0.6)), 1.4, SILVER, COLOR, 0.8f);
            hit.shake(0.2f);
        }
        for (LivingEntity target : hit.sweep(reach, CRESCENDO_HALF_ANGLE + 5.0 * strike)) {
            if (hit.hit(target, CRESCENDO_SHARE + 0.15f * strike, 0.15 + 0.15 * strike)) {
                onLash(hit, move, target);
                Vec3d at = middle(target);
                hit.world().spawnParticles(ParticleTypes.NOTE, at.x, at.y + 0.5, at.z, 1, 0.0, 0.0, 0.0,
                        strike / 3.0);
            }
        }
    }

    /** From the air, a great downbeat: the stave strikes the ground where the creature stands, ringing out round it. */
    private void fermata(WarriorCombat.Context hit, WarriorMove move) {
        LivingEntity target = aimed(hit, LENGTH);
        Vec3d landing = landing(hit, target, 3.0);
        CombatWaves.staff(hit.world(), tip(hit), landing.add(0.0, 0.3, 0.0), STAFF_HEIGHT, COLOR, SILVER, 0.8f);
        CombatWaves.ground(hit.world(), landing, FERMATA_RADIUS, COLOR, SILVER, 0.8f);
        for (LivingEntity near : hit.around(landing.add(0.0, 0.5, 0.0), FERMATA_RADIUS)) {
            if (hit.hit(near, near == target ? 1.1f : ECHO_SHARE, 0.3, landing)) {
                onLash(hit, move, near);
            }
        }
    }

    /**
     * Charged attack, the cut-off: the minions change formation, and one great chord lands on the creature aimed
     * at under a seal of sound, ringing out round it; the harder the charge, the further and wider.
     */
    private void cutoff(WarriorCombat.Context hit, WarriorMove move, float power) {
        nextFormation(hit);
        Vec3d tip = tip(hit);
        LivingEntity target = aimed(hit, LENGTH + CUTOFF_EXTRA_REACH * power);
        Vec3d end = target != null ? middle(target) : tip.add(hit.look().multiply(LENGTH * 0.7));
        CombatWaves.staff(hit.world(), tip, end, STAFF_HEIGHT * 1.4, COLOR, SILVER, 1.0f);
        CombatWaves.seal(hit.world(), end, hit.look().multiply(-1.0), 1.2 + power, COLOR, SILVER, 0.8f);
        if (target == null) {
            return;
        }
        if (hit.hit(target, 1.0f + power, knockback(0.4 + 0.4 * power), tip)) {
            onLash(hit, move, target);
        }
        for (LivingEntity near : hit.around(end, 1.5 + 1.5 * power)) {
            if (near != target) {
                hit.hit(near, ECHO_SHARE, 0.3, end);
            }
        }
        hit.shake(0.2f + 0.2f * power);
    }

    /** Where the baton's tip is: an arm and a staff's length before the eyes. */
    private static Vec3d tip(WarriorCombat.Context hit) {
        return hit.player().getEyePos().add(hit.look().multiply(1.2)).add(0.0, -0.2, 0.0);
    }

    /** A blow's knockback: the conductor's notes push half as hard as a lash. */
    private static double knockback(double lash) {
        return lash * 0.5;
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
            CombatWaves.staff(hit.world(), from, at, STAFF_HEIGHT * 0.8, COLOR, SILVER, 0.8f);
            CombatWaves.flash(hit.world(), from, 0.7, SILVER, COLOR, 0.6f);
            hit.world().spawnParticles(ParticleTypes.NOTE, from.x, from.y + 0.5, from.z, 1, 0.0, 0.0, 0.0,
                    (strike % 24) / 24.0);
            if (hit.hit(target, PART_SHARE, 0.1, from)) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.ABYSSAL, 1);
            }
            return;
        }
        for (MinionEntity minion : orchestra) {
            CombatWaves.staff(hit.world(), minion.getPos().add(0.0, minion.getHeight() * 0.6, 0.0), at,
                    STAFF_HEIGHT * 0.8, COLOR, SILVER, 1.0f);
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
