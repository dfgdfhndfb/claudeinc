package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Dragonheart Whip: a lash of red scales with a gold ridge, a molten seam and a dragon's head at its tip. Every
 * crack sets what it hits alight and brands it with the Dragon's Mark; the player's minions burn what wears it.
 * At five brands the mark bursts: a blast of fire strikes everything round the creature, and the brands start
 * over.
 *
 * <p><b>Dragon's Wrath</b> (ability): a spectral dragon dives out of the sky behind the player onto the creature
 * aimed at (or the spot ahead): its strike tears the ground in fire, and the flames it leaves burn once more.
 */
public final class DragonheartWhip extends WhipBehavior {

    public static final double LENGTH = 6.0;
    private static final int COLOR = 0xFF6A2A;
    private static final int GOLD = 0xFFD45A;
    private static final double SPECIAL_REACH = 20.0;
    private static final double WRATH_AHEAD = 10.0;
    private static final float LASH_FIRE_SECONDS = 3.0f;
    private static final float MINION_FIRE_SECONDS = 2.0f;
    private static final double BLAST_RADIUS = 3.0;
    private static final double STRIKE_RADIUS = 4.5;
    private static final double FLAMES_RADIUS = 5.5;
    /** The dragon's size and where it comes from: above and behind the player. */
    private static final double DRAGON_SIZE = 6.0;
    private static final double DRAGON_HEIGHT = 9.0;
    private static final double DRAGON_BEHIND = 6.0;

    public DragonheartWhip() {
        super(LENGTH, MarkType.DRAGON, COLOR, GOLD);
    }

    /** Makes minions set alight what wears the Dragon's Mark. Call once at start-up. */
    public static void registerMarkEffects() {
        MinionMarks.onHit(MarkType.DRAGON, DragonheartWhip::minionBurn);
    }

    private static void minionBurn(ServerWorld world, PlayerEntity owner, LivingEntity target, MinionMarks.Mark mark) {
        target.setOnFireFor(MINION_FIRE_SECONDS);
        Vec3d at = middle(target);
        world.spawnParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 3 + mark.stacks(), 0.25, 0.3, 0.25, 0.02);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        target.setOnFireFor(LASH_FIRE_SECONDS);
        MinionMarks.Mark mark = MinionMarks.apply(hit.world(), hit.player(), target, MarkType.DRAGON, 1);
        Vec3d at = middle(target);
        hit.world().spawnParticles(ParticleTypes.FLAME, at.x, at.y, at.z, hit.particles(4 + mark.stacks()), 0.25,
                0.3, 0.25, 0.03);
        if (mark.stacks() >= MarkType.DRAGON.maxStacks()) {
            blast(hit, target);
        }
    }

    /** The full brand bursts: fire strikes everything round the creature, and its brands start over. */
    private void blast(WarriorCombat.Context hit, LivingEntity center) {
        MinionMarks.remove(center, MarkType.DRAGON, hit.player());
        Vec3d at = middle(center);
        CombatWaves.burst(hit.world(), at, BLAST_RADIUS, COLOR, GOLD, 1.0f);
        CombatWaves.ground(hit.world(), center.getPos(), BLAST_RADIUS * 1.2, COLOR, GOLD, 0.8f);
        hit.world().spawnParticles(ParticleTypes.FLAME, at.x, at.y, at.z, hit.particles(30), 1.0, 0.6, 1.0, 0.12);
        hit.world().spawnParticles(ParticleTypes.LAVA, at.x, at.y, at.z, hit.particles(8), 0.6, 0.4, 0.6, 0.0);
        for (LivingEntity target : hit.around(at, BLAST_RADIUS)) {
            if (hit.hit(target, 1.2f, 0.5, at)) {
                target.setOnFireFor(LASH_FIRE_SECONDS + 1.0f);
            }
        }
        hit.shake(0.4f);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        if (strike == 0) {
            LivingEntity aimed = aimed(hit, SPECIAL_REACH);
            if (aimed != null) {
                hit.focus(aimed);
            }
            Vec3d target = landing(hit, aimed, WRATH_AHEAD);
            Vec3d from = hit.player().getPos().subtract(hit.facing().multiply(DRAGON_BEHIND))
                    .add(0.0, DRAGON_HEIGHT, 0.0);
            CombatWaves.dragon(hit.world(), from, target, DRAGON_SIZE, COLOR, GOLD, 1.0f);
            WarriorFx.burst(hit.world(), WarriorFx.chest(hit.player()), WarriorFx.dust(GOLD, 1.0f), 16, 0.6, 0.1);
            return;
        }
        LivingEntity focus = hit.focus();
        // The dragon was sent at a spot: without a creature its strike lands where it was sent.
        Vec3d spot = focus != null ? focus.getPos() : landing(hit, null, WRATH_AHEAD);
        double radius = last ? FLAMES_RADIUS : STRIKE_RADIUS;
        CombatWaves.ground(hit.world(), spot, radius, COLOR, GOLD, last ? 0.8f : 1.2f);
        CombatWaves.burst(hit.world(), spot.add(0.0, 1.0, 0.0), radius * 0.6, GOLD, COLOR, last ? 0.6f : 1.1f);
        hit.world().spawnParticles(ParticleTypes.FLAME, spot.x, spot.y + 0.3, spot.z, hit.particles(last ? 40 : 60),
                radius * 0.4, 0.3, radius * 0.4, 0.08);
        if (!last) {
            hit.world().spawnParticles(ParticleTypes.LAVA, spot.x, spot.y + 0.5, spot.z, hit.particles(14), 1.2,
                    0.3, 1.2, 0.0);
            hit.shake(0.8f);
        }
        for (LivingEntity target : hit.around(spot.add(0.0, 0.8, 0.0), radius)) {
            if (hit.hit(target, last ? 0.8f : 2.5f, last ? 0.2 : 0.9, spot)) {
                target.setOnFireFor(last ? 4.0f : 6.0f);
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.DRAGON, last ? 1 : 2);
            }
        }
    }
}
