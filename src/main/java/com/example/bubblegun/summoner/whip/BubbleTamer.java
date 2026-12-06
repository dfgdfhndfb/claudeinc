package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Bubble Tamer: the first whip, a plaited grip and a soapy lash with a glowing bubble at its tip. Every crack
 * bursts in soap and marks what it hits (Bubble Mark: the player's minions hit it harder).
 *
 * <p><b>Bubble Mark</b> (ability): the lash snaps out to the creature the player aims at and seals it with a big
 * rainbow mark: every minion turns on it at once, their next attacks ready, for {@value #FOCUS_TICKS} ticks.
 */
public final class BubbleTamer extends WhipBehavior {

    public static final double LENGTH = 4.5;
    private static final int COLOR = 0x6ED8FF;
    private static final int SECOND = 0xFFFFFF;
    private static final int FOCUS_TICKS = 200;
    private static final double SPECIAL_REACH = 9.0;
    private static final int SPLASH_BUBBLES = 8;

    public BubbleTamer() {
        super(LENGTH, MarkType.BUBBLE, COLOR, SECOND);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        Vec3d at = middle(target);
        hit.world().spawnParticles(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, hit.particles(SPLASH_BUBBLES),
                0.3, 0.3, 0.3, 0.08);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        LivingEntity target = aimed(hit, SPECIAL_REACH);
        if (target == null) {
            CombatWaves.burst(hit.world(), hit.player().getEyePos().add(hit.facing().multiply(LENGTH)), 1.0, COLOR,
                    SECOND, 0.6f);
            return;
        }
        hit.hit(target, 1.2f, 0.2);
        MinionMarks.apply(hit.world(), hit.player(), target, MarkType.BUBBLE, 1);
        MinionOrders.focus(hit.player(), target, FOCUS_TICKS);
        MinionOrders.syncStrike(hit.player());
        Vec3d at = middle(target);
        CombatWaves.pulse(hit.world(), at, new Vec3d(0.0, 1.0, 0.0), 2.4, COLOR, 0xFF7AD9, 1.0f);
        CombatWaves.burst(hit.world(), at, 1.6, COLOR, SECOND, 0.9f);
        hit.world().spawnParticles(ModParticles.BIG_SOAP_BUBBLE, at.x, at.y, at.z, hit.particles(12), 0.6, 0.6,
                0.6, 0.05);
    }
}
