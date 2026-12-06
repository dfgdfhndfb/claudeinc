package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * World Eater Tendril: a huge living tendril of some ancient creature, dark and slick, turquoise light moving
 * inside it, small eyes along it. It is slow, and it is made to crush one creature: the first creature on a crack's
 * line takes the whole blow, any others behind it only a part. Now and then a crack makes a small tentacle burst
 * out of the ground under another creature near its victim. The minions hit creatures with large health pools
 * harder while they wear its mark.
 *
 * <p><b>World Devour</b> (ability): four giant tentacles burst out of the ground round the aimed spot one after
 * another, each striking what is near it, and a fifth, greater one rises in the middle and slams down on it all.
 */
public final class WorldEaterTendril extends WhipBehavior {

    public static final double LENGTH = 6.5;
    private static final int COLOR = 0x2EC4C4;
    private static final int DARK = 0x3A2448;
    private static final float BEHIND_SHARE = 0.4f;
    private static final float TENTACLE_CHANCE = 0.35f;
    private static final double TENTACLE_RANGE = 5.0;
    private static final float TENTACLE_SHARE = 0.4f;
    private static final double SPECIAL_REACH = 16.0;
    private static final double DEVOUR_AHEAD = 9.0;
    /** The tentacles rise this far round the spot, this tall and this thick; the last one taller still. */
    private static final double DEVOUR_SPREAD = 3.0;
    private static final double TENTACLE_HEIGHT = 4.5;
    private static final double TENTACLE_THICKNESS = 0.9;
    private static final double TENTACLE_REACH = 2.6;
    private static final double SLAM_RADIUS = 5.0;
    /** Minions' extra damage share against a creature with a large health pool: per point above the threshold. */
    private static final float BIG_HEALTH = 40.0f;
    private static final float BONUS_PER_HEALTH = 1.0f / 300.0f;
    private static final float MAX_BIG_BONUS = 0.3f;

    public WorldEaterTendril() {
        super(LENGTH, MarkType.WORLD_EATER, COLOR, DARK);
    }

    /** Makes minions hit creatures with large health pools harder when they wear the mark. Call once at start-up. */
    public static void registerMarkEffects() {
        MinionMarks.bonus(MarkType.WORLD_EATER, (target, mark) ->
                Math.min(MAX_BIG_BONUS, Math.max(0.0f, (target.getMaxHealth() - BIG_HEALTH) * BONUS_PER_HEALTH)));
    }

    @Override
    protected List<LivingEntity> crack(WarriorCombat.Context hit, WarriorMove move, float multiplier,
                                       double knockback, double reach) {
        List<LivingEntity> targets = hit.sweep(reach, 22.0);
        Vec3d tip = hit.player().getEyePos().add(hit.facing().multiply(reach * 0.9)).add(0.0, -0.3, 0.0);
        CombatWaves.burst(hit.world(), tip, 0.8 + 0.2 * multiplier, COLOR, DARK, 0.45f + 0.15f * multiplier);
        for (int index = 0; index < targets.size(); index++) {
            LivingEntity target = targets.get(index);
            float share = index == 0 ? 1.0f : BEHIND_SHARE;
            if (hit.hit(target, multiplier * share, knockback)) {
                onLash(hit, move, target);
            }
        }
        return targets;
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        Vec3d at = middle(target);
        hit.world().spawnParticles(ParticleTypes.SCULK_SOUL, at.x, at.y, at.z, hit.particles(4), 0.3, 0.3, 0.3,
                0.03);
        if (hit.player().getRandom().nextFloat() >= TENTACLE_CHANCE) {
            return;
        }
        for (LivingEntity near : hit.around(target.getPos(), TENTACLE_RANGE)) {
            if (near != target) {
                CombatWaves.tentacle(hit.world(), near.getPos(), new Vec3d(0.0, 2.2, 0.0), 0.35, COLOR, DARK, 0.8f);
                hit.hit(near, TENTACLE_SHARE, 0.2, near.getPos());
                break;
            }
        }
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
        Vec3d spot = focus != null ? focus.getPos() : landing(hit, null, DEVOUR_AHEAD);
        if (last) {
            CombatWaves.tentacle(hit.world(), spot, new Vec3d(0.0, TENTACLE_HEIGHT * 1.6, 0.0),
                    TENTACLE_THICKNESS * 1.6, COLOR, DARK, 1.2f);
            CombatWaves.ground(hit.world(), spot, SLAM_RADIUS, COLOR, DARK, 1.2f);
            CombatWaves.burst(hit.world(), spot.add(0.0, 1.0, 0.0), SLAM_RADIUS * 0.6, COLOR, DARK, 1.0f);
            strikeAround(hit, spot, SLAM_RADIUS, 1.8f);
            hit.shake(0.9f);
            return;
        }
        double angle = strike * Math.PI * 0.5 + Math.PI * 0.25;
        Vec3d foot = ground(hit.world(), spot.add(Math.cos(angle) * DEVOUR_SPREAD, 1.0,
                Math.sin(angle) * DEVOUR_SPREAD));
        // Each tentacle leans in over the spot.
        Vec3d reach = new Vec3d(-Math.cos(angle) * 1.5, TENTACLE_HEIGHT, -Math.sin(angle) * 1.5);
        CombatWaves.tentacle(hit.world(), foot, reach, TENTACLE_THICKNESS, COLOR, DARK, 1.0f);
        CombatWaves.ground(hit.world(), foot, 1.6, COLOR, DARK, 0.7f);
        strikeAround(hit, foot, TENTACLE_REACH, 1.0f);
        hit.shake(0.3f);
    }

    private void strikeAround(WarriorCombat.Context hit, Vec3d at, double radius, float multiplier) {
        hit.world().spawnParticles(ParticleTypes.SCULK_SOUL, at.x, at.y + 0.5, at.z, hit.particles(12),
                radius * 0.4, 0.5, radius * 0.4, 0.05);
        for (LivingEntity target : hit.around(at.add(0.0, 0.8, 0.0), radius)) {
            if (hit.hit(target, multiplier, 0.4, at)) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.WORLD_EATER, 1);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 2), hit.player());
            }
        }
    }
}
