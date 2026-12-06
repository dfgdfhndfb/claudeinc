package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionSummoning;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Arm;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Marionette Strings: a wooden control cross strung with threads of light that run from the player's hand to every
 * minion (the client draws them while it is held). Its attacks are all pulls on threads of light, never swings: a
 * thread snapped out at the creature aimed at, two tugs that drag it a step closer, a hoist that lifts the creatures
 * ahead like puppets and slams them down, a yank down from the air, and the charged reel that ties the creature to
 * the hand and every minion and drags it in. What a thread strikes is marked with the Puppet Mark and, for a while,
 * is every minion's first target (the minions' priority changes to it).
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
    /** How thick a thread of light is, blocks. */
    private static final double THREAD = 0.05;
    /** Speeds (blocks a tick) of a tug, a reel at full charge, a hoist and a slam. */
    private static final double TUG = 0.45;
    private static final double REEL = 1.3;
    private static final double HOIST_SPEED = 0.55;
    private static final double SLAM_SPEED = 1.2;
    /** How far the charged attack reaches further at full charge, blocks. */
    private static final double REEL_EXTRA_REACH = 4.0;
    /** The third attack: how wide it hooks, how many creatures at most, its blows' shares of the damage. */
    private static final double HOIST_HALF_ANGLE = 40.0;
    private static final int MAX_HOISTED = 3;
    private static final float HOOK_SHARE = 0.4f;
    private static final float SLAM_SHARE = 0.75f;

    public MarionetteStrings() {
        super(LENGTH, MarkType.PUPPET, COLOR, SECOND);
    }

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        switch (move) {
            case COMBO_1 -> snap(hit, move);
            case COMBO_2 -> tug(hit, move, hit.strike() == 0 ? 1.0 : -1.0, hit.strike() == 0 ? 0.85f : 1.0f);
            case COMBO_3 -> hoist(hit, move, hit.strike(), hit.lastStrike());
            case AIR -> drop(hit, move);
            case CHARGED -> reel(hit, move, power);
            default -> super.impact(hit, move, power);
        }
    }

    /** Attack: the wrist snaps up and a thread shoots out, hooking the creature aimed at. */
    private void snap(WarriorCombat.Context hit, WarriorMove move) {
        Vec3d hand = hand(hit, 0.0);
        LivingEntity target = aimed(hit, LENGTH);
        if (target == null) {
            CombatWaves.thread(hit.world(), hand, hand.add(hit.look().multiply(LENGTH * 0.6)), THREAD, COLOR, SECOND,
                    0.5f);
            return;
        }
        CombatWaves.thread(hit.world(), hand, middle(target), THREAD, COLOR, SECOND, 0.9f);
        if (hit.hit(target, 1.0f, 0.0)) {
            onLash(hit, move, target);
        }
    }

    /**
     * Double attack: a thread from one side of the cross, then from the other ({@code side} +1 the hand's side, -1
     * the far side), each hooking the creature aimed at and tugging it a step towards the player.
     */
    private void tug(WarriorCombat.Context hit, WarriorMove move, double side, float multiplier) {
        LivingEntity target = aimed(hit, LENGTH);
        Vec3d hand = hand(hit, side * 0.25);
        if (target == null) {
            CombatWaves.thread(hit.world(), hand, hand.add(hit.look().multiply(LENGTH * 0.6)), THREAD, COLOR, SECOND,
                    0.5f);
            return;
        }
        CombatWaves.thread(hit.world(), hand, middle(target), THREAD, COLOR, SECOND, 0.8f);
        if (hit.hit(target, multiplier, 0.0)) {
            onLash(hit, move, target);
            pull(target, hit.player().getPos(), TUG, 0.15);
        }
    }

    /**
     * Third attack: threads hook every creature ahead ({@code strike} 0), hoist them up into the air like puppets
     * (1) and slam them down (the last).
     */
    private void hoist(WarriorCombat.Context hit, WarriorMove move, int strike, boolean last) {
        List<LivingEntity> puppets = hit.sweep(LENGTH * 0.8, HOIST_HALF_ANGLE);
        int count = Math.min(MAX_HOISTED, puppets.size());
        Vec3d hand = hand(hit, 0.0);
        for (int index = 0; index < count; index++) {
            LivingEntity target = puppets.get(index);
            Vec3d at = middle(target);
            if (last) {
                CombatWaves.thread(hit.world(), hand, at, THREAD, COLOR, SECOND, 0.7f);
                CombatWaves.ground(hit.world(), ground(hit.world(), target.getPos()), 1.4, COLOR, SECOND, 0.7f);
                if (hit.hit(target, SLAM_SHARE, 0.0)) {
                    onLash(hit, move, target);
                }
                if (!WhipTargets.isBoss(target)) {
                    target.setVelocity(target.getVelocity().x, -SLAM_SPEED, target.getVelocity().z);
                    target.velocityModified = true;
                }
            } else {
                CombatWaves.thread(hit.world(), hand, at, THREAD, COLOR, SECOND, strike == 0 ? 0.8f : 0.6f);
                if (hit.hit(target, HOOK_SHARE, 0.0) && strike == 0) {
                    onLash(hit, move, target);
                }
                if (strike > 0 && !WhipTargets.isBoss(target)) {
                    target.setVelocity(target.getVelocity().multiply(0.3, 0.0, 0.3).add(0.0, HOIST_SPEED, 0.0));
                    target.velocityModified = true;
                }
            }
        }
        if (last && count > 0) {
            hit.shake(0.2f);
        }
    }

    /** From the air: the strings are yanked down and the creature aimed at is slammed into the ground. */
    private void drop(WarriorCombat.Context hit, WarriorMove move) {
        LivingEntity target = aimed(hit, LENGTH);
        Vec3d hand = hand(hit, 0.0);
        if (target == null) {
            CombatWaves.thread(hit.world(), hand, hand.add(0.0, -2.0, 0.0).add(hit.look().multiply(2.0)), THREAD,
                    COLOR, SECOND, 0.5f);
            return;
        }
        CombatWaves.thread(hit.world(), hand, middle(target), THREAD, COLOR, SECOND, 0.9f);
        CombatWaves.ground(hit.world(), ground(hit.world(), target.getPos()), 1.8, COLOR, SECOND, 0.8f);
        if (hit.hit(target, 1.1f, 0.0)) {
            onLash(hit, move, target);
            if (!WhipTargets.isBoss(target)) {
                target.setVelocity(target.getVelocity().x, -SLAM_SPEED, target.getVelocity().z);
                target.velocityModified = true;
            }
        }
    }

    /**
     * Charged attack: the creature aimed at is tied to the player's hand and to every minion at once, and reeled
     * in hand over hand: the harder the charge, the further it is dragged (bosses only feel the blow).
     */
    private void reel(WarriorCombat.Context hit, WarriorMove move, float power) {
        LivingEntity target = aimed(hit, LENGTH + REEL_EXTRA_REACH * power);
        Vec3d hand = hand(hit, 0.0);
        if (target == null) {
            CombatWaves.thread(hit.world(), hand, hand.add(hit.look().multiply(LENGTH * 0.7)), THREAD * 1.5, COLOR,
                    SECOND, 0.6f);
            return;
        }
        Vec3d at = middle(target);
        CombatWaves.thread(hit.world(), hand, at, THREAD * 1.6, COLOR, SECOND, 1.0f);
        List<MinionEntity> minions = MinionSummoning.minionsOf(hit.world(), hit.player());
        for (int index = 0; index < Math.min(MAX_PUPPETS, minions.size()); index++) {
            MinionEntity minion = minions.get(index);
            CombatWaves.thread(hit.world(), minion.getPos().add(0.0, minion.getHeight() * 0.6, 0.0), at, THREAD,
                    COLOR, SECOND, 0.7f);
        }
        if (hit.hit(target, 1.0f + power, 0.0)) {
            onLash(hit, move, target);
            pull(target, hit.player().getPos(), REEL * (0.4 + 0.6 * power), 0.3);
            MinionOrders.syncStrike(hit.player());
        }
        hit.shake(0.2f + 0.2f * power);
    }

    /**
     * Where the strings leave the player's hand: before the chest at the height of the raised cross,
     * {@code across} blocks further to the side of the hand (negative: towards the other side).
     */
    private static Vec3d hand(WarriorCombat.Context hit, double across) {
        Vec3d look = hit.look();
        Vec3d right = look.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        right = right.lengthSquared() < 1.0e-6 ? Vec3d.ZERO : right.normalize();
        double side = hit.player().getMainArm() == Arm.RIGHT ? 1.0 : -1.0;
        return WarriorFx.chest(hit.player()).add(look.multiply(0.5)).add(0.0, 0.35, 0.0)
                .add(right.multiply(side * (0.35 + across)));
    }

    /**
     * Drags a creature (not a boss) {@code speed} towards {@code toward} along the ground, lifting it a little so it
     * does not catch on the ground.
     */
    private static void pull(LivingEntity target, Vec3d toward, double speed, double lift) {
        if (WhipTargets.isBoss(target)) {
            return;
        }
        Vec3d to = toward.subtract(target.getPos()).multiply(1.0, 0.0, 1.0);
        if (to.lengthSquared() < 1.0e-4) {
            return;
        }
        Vec3d pull = to.normalize().multiply(speed);
        target.setVelocity(pull.x, Math.max(target.getVelocity().y, lift), pull.z);
        target.velocityModified = true;
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        MinionOrders.focus(hit.player(), target, FOCUS_TICKS);
        Vec3d at = middle(target);
        hit.world().spawnParticles(ParticleTypes.END_ROD, at.x, at.y + 0.3, at.z, hit.particles(3), 0.25, 0.25, 0.25,
                0.02);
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
                CombatWaves.thread(hit.world(), WarriorFx.chest(hit.player()), from, THREAD, COLOR, SECOND, 0.5f);
            } else {
                CombatWaves.thread(hit.world(), from, at, THREAD, COLOR, SECOND, last ? 0.9f : 0.6f);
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
