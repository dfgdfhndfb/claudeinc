package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Celestial Ribbon: a ribbon of light in white, sky blue and gold. Every crack that lands puts a Celestial Seal on
 * its creature, flashes with a small star and quickens the player's minions (their feet and their attacks).
 *
 * <p><b>Celestial Parade</b> (ability): a spirit of light for every sealed creature near the player (up to
 * {@value #MAX_SPIRITS}, or the one aimed at if none is sealed) rises in a ring above the player and dives onto
 * its creature; the spirits strike as they arrive and twice more as they sweep through.
 */
public final class CelestialRibbon extends WhipBehavior {

    public static final double LENGTH = 6.0;
    private static final int COLOR = 0xA8E4FF;
    private static final int GOLD = 0xFFE7A0;
    private static final double PARADE_RANGE = 24.0;
    private static final double SPECIAL_REACH = 16.0;
    private static final int MAX_SPIRITS = 6;
    /** The spirits rise this high over the player and this far round them before they dive. */
    private static final double SPIRIT_HEIGHT = 6.0;
    private static final double SPIRIT_RING = 4.0;
    private static final double SPIRIT_SIZE = 2.4;
    private static final float SPEED_BLESSING = 0.25f;
    private static final float ATTACK_BLESSING = 0.15f;
    private static final int BLESSING_TICKS = 80;

    public CelestialRibbon() {
        super(LENGTH, MarkType.CELESTIAL, COLOR, GOLD);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        MinionOrders.buff(hit.player(), MinionOrders.Buff.SPEED, SPEED_BLESSING, BLESSING_TICKS);
        MinionOrders.buff(hit.player(), MinionOrders.Buff.ATTACK_SPEED, ATTACK_BLESSING, BLESSING_TICKS);
        Vec3d at = middle(target);
        CombatWaves.flash(hit.world(), at, 0.8, GOLD, COLOR, 0.6f);
        hit.world().spawnParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, hit.particles(6), 0.3, 0.3, 0.3, 0.05);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        List<LivingEntity> targets = paraded(hit);
        if (targets.isEmpty()) {
            if (strike == 0) {
                CombatWaves.burst(hit.world(), hit.player().getPos().add(0.0, SPIRIT_HEIGHT, 0.0), 1.5, COLOR, GOLD,
                        0.6f);
            }
            return;
        }
        if (strike == 0) {
            for (int index = 0; index < targets.size(); index++) {
                double angle = index * Math.PI * 2.0 / targets.size();
                Vec3d from = hit.player().getPos().add(Math.cos(angle) * SPIRIT_RING, SPIRIT_HEIGHT,
                        Math.sin(angle) * SPIRIT_RING);
                CombatWaves.dragon(hit.world(), from, targets.get(index).getPos(), SPIRIT_SIZE, COLOR, GOLD, 0.85f);
                WarriorFx.burst(hit.world(), from, WarriorFx.dust(GOLD, 1.0f), 10, 0.4, 0.05);
            }
            CombatWaves.burst(hit.world(), WarriorFx.chest(hit.player()), 1.4, GOLD, COLOR, 0.7f);
            return;
        }
        // The spirits arrive with the first strike after they rise and sweep through with the others.
        boolean arriving = strike == 1;
        for (LivingEntity target : targets) {
            Vec3d at = middle(target);
            CombatWaves.flash(hit.world(), at, arriving ? 1.6 : 1.0, GOLD, COLOR, arriving ? 1.0f : 0.6f);
            hit.world().spawnParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, hit.particles(arriving ? 14 : 6),
                    0.4, 0.5, 0.4, 0.1);
            if (hit.hit(target, arriving ? 1.2f : 0.4f, arriving ? 0.4 : 0.1, at.add(0.0, 2.0, 0.0))) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.CELESTIAL, 1);
            }
        }
        if (last) {
            MinionOrders.buff(hit.player(), MinionOrders.Buff.ATTACK_SPEED, ATTACK_BLESSING * 2.0f,
                    BLESSING_TICKS * 2);
        }
    }

    /**
     * The creatures the parade goes for: those wearing the player's Celestial Seal near them, nearest first (up to
     * {@value #MAX_SPIRITS}), or the one aimed at if none does.
     */
    private List<LivingEntity> paraded(WarriorCombat.Context hit) {
        List<LivingEntity> sealed = new ArrayList<>();
        for (LivingEntity near : hit.around(hit.player().getPos(), PARADE_RANGE)) {
            if (MinionMarks.get(near, MarkType.CELESTIAL, hit.player()) != null) {
                sealed.add(near);
                if (sealed.size() == MAX_SPIRITS) {
                    break;
                }
            }
        }
        if (sealed.isEmpty()) {
            LivingEntity aimed = aimed(hit, SPECIAL_REACH);
            if (aimed != null) {
                sealed.add(aimed);
            }
        }
        return sealed;
    }
}
