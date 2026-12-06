package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionSummoning;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Marionette Strings: a wooden control cross strung with threads of light that run from the player's hand to every
 * minion (the client draws them while it is held). A flick sends a thread at the creature aimed at: it is struck,
 * marked with the Puppet Mark and, for a while, every minion's first target (the minions' priority changes to it).
 *
 * <p><b>Puppet Master</b> (ability): the player jerks the strings: every minion's next attack is ready at once and
 * faster, the minions are flung at the creature, each strikes it on a pull of its string, and the last pull is
 * every string at once.
 */
public final class MarionetteStrings extends WhipBehavior {

    public static final double LENGTH = 8.0;
    private static final int COLOR = 0xFF9AC8;
    private static final int SECOND = 0xFFE7F4;
    private static final int FOCUS_TICKS = 120;
    private static final double SPECIAL_REACH = 16.0;
    private static final int MAX_PUPPETS = 8;
    private static final double DASH = 1.1;
    private static final float PULL_SHARE = 0.4f;
    private static final float FINALE_SHARE = 0.3f;
    private static final float HASTE = 1.0f;
    private static final float STRENGTH = 0.3f;
    private static final int BLESSING_TICKS = 120;

    public MarionetteStrings() {
        super(LENGTH, MarkType.PUPPET, COLOR, SECOND);
    }

    @Override
    protected List<LivingEntity> crack(WarriorCombat.Context hit, WarriorMove move, float multiplier,
                                       double knockback, double reach) {
        LivingEntity target = aimed(hit, reach);
        Vec3d hand = WarriorFx.chest(hit.player());
        if (target == null) {
            CombatWaves.cut(hit.world(), hand, hand.add(hit.look().multiply(reach * 0.6)), COLOR, SECOND, 0.4f);
            return List.of();
        }
        CombatWaves.cut(hit.world(), hand, middle(target), COLOR, SECOND, 0.7f + 0.2f * multiplier);
        if (hit.hit(target, multiplier, knockback * 0.5)) {
            onLash(hit, move, target);
        }
        return List.of(target);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        MinionOrders.focus(hit.player(), target, FOCUS_TICKS);
        Vec3d at = middle(target);
        hit.world().spawnParticles(ParticleTypes.NOTE, at.x, at.y + 0.4, at.z, hit.particles(3), 0.3, 0.2, 0.3, 1.0);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        if (strike == 0) {
            LivingEntity aimed = aimed(hit, SPECIAL_REACH);
            if (aimed != null) {
                hit.focus(aimed);
                MinionOrders.focus(hit.player(), aimed, BLESSING_TICKS);
            }
            MinionOrders.syncStrike(hit.player());
            MinionOrders.buff(hit.player(), MinionOrders.Buff.ATTACK_SPEED, HASTE, BLESSING_TICKS);
            MinionOrders.buff(hit.player(), MinionOrders.Buff.DAMAGE, STRENGTH, BLESSING_TICKS);
            CombatWaves.burst(hit.world(), WarriorFx.chest(hit.player()), 1.6, COLOR, SECOND, 0.9f);
        }
        LivingEntity target = hit.focus();
        List<MinionEntity> puppets = MinionSummoning.minionsOf(hit.world(), hit.player());
        int count = Math.min(MAX_PUPPETS, puppets.size());
        if (target == null) {
            return;
        }
        Vec3d at = middle(target);
        for (int index = 0; index < count; index++) {
            MinionEntity puppet = puppets.get(index);
            Vec3d from = puppet.getPos().add(0.0, puppet.getHeight() * 0.5, 0.0);
            if (strike == 0) {
                // Flung at the creature on their strings.
                Vec3d toward = at.subtract(from);
                if (toward.lengthSquared() > 1.0e-4) {
                    Vec3d dash = toward.normalize().multiply(DASH);
                    puppet.setVelocity(dash.x, Math.max(0.25, dash.y), dash.z);
                    puppet.velocityModified = true;
                }
                CombatWaves.cut(hit.world(), WarriorFx.chest(hit.player()), from, COLOR, SECOND, 0.5f);
            } else {
                CombatWaves.cut(hit.world(), from, at, COLOR, SECOND, last ? 0.9f : 0.6f);
                if (!last) {
                    hit.hit(target, PULL_SHARE, 0.1, from);
                }
            }
        }
        if (last) {
            CombatWaves.burst(hit.world(), at, 1.5 + 0.2 * count, COLOR, SECOND, 1.0f);
            hit.hit(target, 1.0f + FINALE_SHARE * count, 0.5);
            MinionMarks.apply(hit.world(), hit.player(), target, MarkType.PUPPET, 1);
            hit.shake(0.4f);
        }
    }
}
