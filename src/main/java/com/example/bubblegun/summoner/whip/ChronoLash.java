package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

/**
 * Chrono Lash: a dark blue lash ringed with gold, dials glowing along it, clock shards trailing it. Every crack that
 * lands slows its creature and adds a Chrono Mark; the marks are time gathered on it (the minions attack it faster
 * the more there are), and at {@value #STOP_STACKS} its time stands still for a moment before it starts gathering
 * again.
 *
 * <p><b>Time Collapse</b> (ability): time collapses round the aimed spot: for {@value #ZONE_TICKS} ticks every enemy
 * there is slowed hard ({@link TimeZones}), while the player's minions attack faster; two pulses of the collapse
 * add marks to everything in it.
 */
public final class ChronoLash extends WhipBehavior {

    public static final double LENGTH = 6.0;
    private static final int COLOR = 0xF0C060;
    private static final int NAVY = 0x1E2A66;
    private static final int SLOW_TICKS = 60;
    private static final int STOP_STACKS = 5;
    private static final int STOP_TICKS = 30;
    private static final double SPECIAL_REACH = 14.0;
    private static final double COLLAPSE_AHEAD = 7.0;
    private static final double ZONE_RADIUS = 6.0;
    /** How long the collapse lasts, ticks (the clock the clients draw lasts as long: WhipWaves.CLOCK_LIFE). */
    public static final int ZONE_TICKS = 160;
    private static final float MINION_HASTE = 0.6f;

    public ChronoLash() {
        super(LENGTH, MarkType.CHRONO, COLOR, NAVY);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        MinionMarks.Mark mark = MinionMarks.apply(hit.world(), hit.player(), target, MarkType.CHRONO, 1);
        Vec3d at = middle(target);
        if (mark.stacks() >= STOP_STACKS) {
            // Its time stands still, and starts gathering again.
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, STOP_TICKS, 6), hit.player());
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, STOP_TICKS, 1), hit.player());
            MinionMarks.remove(target, MarkType.CHRONO, hit.player());
            CombatWaves.pulse(hit.world(), at, hit.facing(), target.getWidth() + 1.0, COLOR, NAVY, 1.0f);
            CombatWaves.flash(hit.world(), at, 1.4, COLOR, NAVY, 0.9f);
        } else {
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, SLOW_TICKS,
                    mark.stacks() >= 3 ? 1 : 0), hit.player());
        }
        hit.world().spawnParticles(ParticleTypes.ENCHANT, at.x, at.y, at.z, hit.particles(10), 0.4, 0.4, 0.4, 0.4);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        if (strike == 0) {
            LivingEntity aimed = aimed(hit, SPECIAL_REACH);
            Vec3d spot = landing(hit, aimed, COLLAPSE_AHEAD);
            if (aimed != null) {
                hit.focus(aimed);
            }
            TimeZones.open(hit.world(), hit.player(), spot, ZONE_RADIUS, ZONE_TICKS);
            CombatWaves.clock(hit.world(), spot.add(0.0, 0.05, 0.0), ZONE_RADIUS, COLOR, NAVY, 1.0f);
            CombatWaves.ground(hit.world(), spot, ZONE_RADIUS, COLOR, NAVY, 0.9f);
            MinionOrders.buff(hit.player(), MinionOrders.Buff.ATTACK_SPEED, MINION_HASTE, ZONE_TICKS);
            MinionOrders.syncStrike(hit.player());
            hit.shake(0.3f);
            return;
        }
        LivingEntity focus = hit.focus();
        Vec3d spot = focus != null ? focus.getPos() : landing(hit, null, COLLAPSE_AHEAD);
        CombatWaves.pulse(hit.world(), spot.add(0.0, 1.0, 0.0), new Vec3d(0.0, 1.0, 0.0), ZONE_RADIUS, COLOR, NAVY,
                last ? 1.0f : 0.7f);
        for (LivingEntity target : TimeZones.inside(hit.world(), spot, ZONE_RADIUS, hit.player())) {
            if (hit.hit(target, last ? 0.6f : 0.4f, 0.0, spot)) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.CHRONO, 1);
            }
        }
    }
}
