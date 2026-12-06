package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.visual.VisualPalette;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Rainbow Catastrophe: a lash of shifting colours. Every crack that lands blesses the player's minions with one of
 * the rainbow's gifts at random (more damage, faster attacks, faster feet or keener blows), stronger the more
 * Rainbow Marks the creature wears (up to five); the blessings never pass their ceilings
 * ({@link MinionOrders.Buff}).
 *
 * <p><b>Rainbow Storm</b> (ability): five rainbow arcs crash down one after another round the creature the player
 * aims at (or the spot ahead), each striking all near it and marking them; after the last the minions are blessed
 * with strength.
 */
public final class RainbowCatastrophe extends WhipBehavior {

    public static final double LENGTH = 5.5;
    private static final int COLOR = 0xFF7AD9;
    private static final int SECOND = 0x7AE8FF;
    private static final double SPECIAL_REACH = 14.0;
    private static final double STORM_AHEAD = 8.0;
    /** The arcs fall round the spot at this distance from it, each this wide. */
    private static final double STORM_SPREAD = 1.6;
    private static final double ARC_RADIUS = 2.8;
    private static final int BLESSING_TICKS = 100;
    private static final int STORM_BLESSING_TICKS = 160;
    private static final float STORM_BLESSING = 0.25f;
    /** Each gift's base strength (at one stack) and how much each further stack adds of it. */
    private static final float[] GIFTS = {0.08f, 0.12f, 0.12f, 0.06f};
    private static final float PER_STACK = 0.25f;

    public RainbowCatastrophe() {
        super(LENGTH, MarkType.RAINBOW, COLOR, SECOND);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        MinionMarks.Mark mark = MinionMarks.apply(hit.world(), hit.player(), target, MarkType.RAINBOW, 1);
        MinionOrders.Buff[] buffs = MinionOrders.Buff.values();
        int gift = hit.player().getRandom().nextInt(buffs.length);
        float amount = GIFTS[gift] * (1.0f + PER_STACK * (mark.stacks() - 1));
        MinionOrders.buff(hit.player(), buffs[gift], amount, BLESSING_TICKS);
        float hue = gift / (float) buffs.length;
        WarriorFx.burst(hit.world(), middle(target), WarriorFx.rainbow(hue, 1.0f), 8 + 2 * mark.stacks(), 0.35,
                0.05);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        if (strike == 0) {
            LivingEntity aimed = aimed(hit, SPECIAL_REACH);
            if (aimed != null) {
                hit.focus(aimed);
            }
        }
        LivingEntity focus = hit.focus();
        Vec3d spot = focus != null ? focus.getPos() : landing(hit, null, STORM_AHEAD);
        // Each arc falls a fifth of a turn further round the spot, the last one on it.
        double angle = strike * Math.PI * 2.0 / 5.0;
        Vec3d offset = last ? Vec3d.ZERO : new Vec3d(Math.cos(angle), 0.0, Math.sin(angle)).multiply(STORM_SPREAD);
        Vec3d impact = ground(hit.world(), spot.add(offset).add(0.0, 1.0, 0.0));
        Vec3d across = new Vec3d(-Math.sin(angle), 0.0, Math.cos(angle));
        int color = VisualPalette.rainbow(strike / 5.0f);
        CombatWaves.arc(hit.world(), impact, across, ARC_RADIUS, color, last ? 1.2f : 0.9f);
        CombatWaves.ground(hit.world(), impact, ARC_RADIUS * (last ? 1.4 : 1.0), color, COLOR, last ? 1.0f : 0.7f);
        for (LivingEntity target : hit.around(impact.add(0.0, 0.8, 0.0), ARC_RADIUS)) {
            if (hit.hit(target, last ? 1.3f : 0.8f, 0.3, impact)) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.RAINBOW, 1);
            }
        }
        if (last) {
            MinionOrders.buff(hit.player(), MinionOrders.Buff.DAMAGE, STORM_BLESSING, STORM_BLESSING_TICKS);
            MinionOrders.syncStrike(hit.player());
            hit.shake(0.4f);
        }
    }
}
