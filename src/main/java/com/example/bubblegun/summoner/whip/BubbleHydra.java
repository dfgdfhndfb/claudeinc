package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Bubble Hydra: a whip ending in three living hydra heads round a bubble heart. A crack is three bites: each head
 * snaps at the creature nearest its own line (the left, middle and right of the crack), so one crack can bite three
 * creatures, or one creature three times. Every bite marks its creature with the Hydra Mark, a stack per head, and
 * the minions hit a creature bitten by more heads harder.
 *
 * <p><b>Triple Devour</b> (ability): the heads lunge at up to three creatures in turn, each bite bursting round its
 * creature; then all three bite together and the last bites explode.
 */
public final class BubbleHydra extends WhipBehavior {

    public static final double LENGTH = 5.5;
    private static final int COLOR = 0x46EBA0;
    private static final int SECOND = 0x7AE8FF;
    /** How far apart the heads strike (degrees from the crack's middle) and how wide each one's line is. */
    private static final double HEAD_SPREAD = 16.0;
    private static final double HEAD_WIDTH = 14.0;
    private static final double HEADS_HALF_ANGLE = 40.0;
    private static final float BITE_SHARE = 0.5f;
    private static final double SPECIAL_REACH = 12.0;
    private static final double PREY_RANGE = 10.0;
    private static final int HEADS = 3;
    private static final double BITE_RADIUS = 1.8;
    private static final double BLAST_RADIUS = 3.0;

    public BubbleHydra() {
        super(LENGTH, MarkType.HYDRA, COLOR, SECOND);
    }

    @Override
    protected List<LivingEntity> crack(WarriorCombat.Context hit, WarriorMove move, float multiplier,
                                       double knockback, double reach) {
        List<LivingEntity> ahead = hit.sweep(reach, HEADS_HALF_ANGLE);
        Vec3d facing = hit.facing();
        List<LivingEntity> bitten = new ArrayList<>();
        for (int head = 0; head < HEADS; head++) {
            Vec3d line = turned(facing, (head - 1) * HEAD_SPREAD);
            LivingEntity prey = nearestOnLine(hit, ahead, line);
            Vec3d tip = hit.player().getEyePos().add(line.multiply(reach * 0.9)).add(0.0, -0.3, 0.0);
            CombatWaves.burst(hit.world(), prey != null ? middle(prey) : tip, 0.6, COLOR, SECOND, 0.4f);
            if (prey != null && hit.hit(prey, multiplier * BITE_SHARE, knockback)) {
                onLash(hit, move, prey);
                if (!bitten.contains(prey)) {
                    bitten.add(prey);
                }
            }
        }
        return bitten;
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        Vec3d at = middle(target);
        hit.world().spawnParticles(ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, hit.particles(6), 0.3, 0.3, 0.3,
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
        List<LivingEntity> prey = prey(hit);
        if (prey.isEmpty()) {
            if (strike == 0) {
                CombatWaves.burst(hit.world(), landing(hit, null, 5.0).add(0.0, 1.0, 0.0), 1.2, COLOR, SECOND, 0.6f);
            }
            return;
        }
        Vec3d chest = WarriorFx.chest(hit.player());
        if (strike < HEADS) {
            // One head after another, each at its own creature (round again if there are fewer).
            bite(hit, prey.get(strike % prey.size()), chest, 0.9f, BITE_RADIUS, false);
        } else if (!last) {
            for (LivingEntity target : prey) {
                bite(hit, target, chest, 0.6f, BITE_RADIUS, false);
            }
        } else {
            for (LivingEntity target : prey) {
                bite(hit, target, chest, 1.4f, BLAST_RADIUS, true);
            }
            hit.shake(0.6f);
        }
    }

    /** A head lunging from the player at a creature: its bite bursts round it, striking all there. */
    private void bite(WarriorCombat.Context hit, LivingEntity target, Vec3d from, float multiplier, double radius,
                      boolean explode) {
        Vec3d at = middle(target);
        CombatWaves.cut(hit.world(), from, at, COLOR, SECOND, 0.8f);
        CombatWaves.burst(hit.world(), at, radius, COLOR, SECOND, explode ? 1.1f : 0.8f);
        if (explode) {
            CombatWaves.ground(hit.world(), target.getPos(), radius * 1.2, COLOR, SECOND, 0.9f);
        }
        hit.world().spawnParticles(ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, hit.particles(explode ? 30 : 12),
                radius * 0.4, 0.5, radius * 0.4, 0.1);
        for (LivingEntity near : hit.around(at, radius)) {
            if (hit.hit(near, multiplier, explode ? 0.6 : 0.2, at)) {
                MinionMarks.apply(hit.world(), hit.player(), near, MarkType.HYDRA, 1);
            }
        }
    }

    /** The creatures the heads go for: the focused one first, then the nearest others round it. */
    private List<LivingEntity> prey(WarriorCombat.Context hit) {
        List<LivingEntity> prey = new ArrayList<>();
        LivingEntity first = hit.focus();
        Vec3d center = first != null ? first.getPos() : hit.player().getPos();
        if (first != null) {
            prey.add(first);
        }
        for (LivingEntity near : hit.around(center, PREY_RANGE)) {
            if (prey.size() == HEADS) {
                break;
            }
            if (!prey.contains(near)) {
                prey.add(near);
            }
        }
        return prey;
    }

    /** The creature nearest along a head's line, within its width, if any. */
    @Nullable
    private static LivingEntity nearestOnLine(WarriorCombat.Context hit, List<LivingEntity> ahead, Vec3d line) {
        double cos = Math.cos(Math.toRadians(HEAD_WIDTH));
        for (LivingEntity target : ahead) {
            Vec3d to = target.getPos().subtract(hit.player().getPos()).multiply(1.0, 0.0, 1.0);
            // Something right on top of the player is on every head's line.
            if (to.lengthSquared() <= 0.25 || to.normalize().dotProduct(line) >= cos) {
                return target;
            }
        }
        return null;
    }

    /** A level direction turned {@code degrees} about the vertical. */
    private static Vec3d turned(Vec3d facing, double degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new Vec3d(facing.x * cos - facing.z * sin, 0.0, facing.x * sin + facing.z * cos);
    }
}
