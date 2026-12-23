package com.example.bubblegun.ultimate.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Which grasp takes which foe: the foes come best target first, each gets the next grasp of a rotation (grip, twin,
 * rising, crushing; where it starts depends on the seed), the first two creatures standing close together are
 * clashed into each other, bosses always get a single grip (they shake it off), and no more hands are raised than
 * the budget allows (a two-handed grasp falls back to a grip when only one hand is left). Pure and deterministic.
 */
public final class GraspPlan {

    /** Two creatures at most this far apart (level) can be clashed together, blocks. */
    public static final double CLASH_REACH = 8.0;
    /** At most this many clashes in one batch. */
    public static final int MAX_CLASHES = 1;

    private static final GraspType[] ROTATION = {GraspType.GRIP, GraspType.TWIN, GraspType.RISING,
            GraspType.CRUSHING};

    private GraspPlan() {
    }

    /**
     * One grasp of the plan.
     *
     * @param type   the grasp
     * @param first  the index of its (first) target
     * @param second the index of a clash's second target, −1 for the others
     */
    public record Assignment(GraspType type, int first, int second) {
    }

    /**
     * Plans the grasps of a batch of foes.
     *
     * @param targets    what sort each foe is, best target first
     * @param x          each foe's x
     * @param z          each foe's z
     * @param seed       picks where the rotation starts
     * @param maxTargets the most foes to take hold of
     * @param hands      the most hands to raise
     * @return the grasps, in the order of their first targets
     * @throws IllegalArgumentException if the arrays differ in length
     */
    public static List<Assignment> assign(GraspTarget[] targets, double[] x, double[] z, long seed, int maxTargets,
                                          int hands) {
        if (x.length != targets.length || z.length != targets.length) {
            throw new IllegalArgumentException("positions for " + x.length + "/" + z.length + " of "
                    + targets.length + " foes");
        }
        List<Assignment> plan = new ArrayList<>();
        boolean[] taken = new boolean[targets.length];
        int budget = Math.max(0, hands);
        int held = 0;
        int clashes = 0;
        int turn = (int) Math.floorMod(seed ^ (seed >>> 32), (long) ROTATION.length);
        for (int index = 0; index < targets.length && budget > 0 && held < maxTargets; index++) {
            if (taken[index]) {
                continue;
            }
            taken[index] = true;
            if (targets[index] == GraspTarget.BOSS) {
                plan.add(new Assignment(GraspType.GRIP, index, -1));
                budget--;
                held++;
                continue;
            }
            if (clashes < MAX_CLASHES && targets[index] == GraspTarget.CREATURE && budget >= 2
                    && held + 2 <= maxTargets) {
                int partner = partner(targets, x, z, taken, index);
                if (partner >= 0) {
                    taken[partner] = true;
                    plan.add(new Assignment(GraspType.CLASH, index, partner));
                    budget -= 2;
                    held += 2;
                    clashes++;
                    continue;
                }
            }
            GraspType type = ROTATION[turn % ROTATION.length];
            turn++;
            if (type.hands() > budget) {
                type = GraspType.GRIP;
            }
            plan.add(new Assignment(type, index, -1));
            budget -= type.hands();
            held++;
        }
        return plan;
    }

    /** The nearest creature not yet taken within {@link #CLASH_REACH} of foe {@code index}, or −1. */
    private static int partner(GraspTarget[] targets, double[] x, double[] z, boolean[] taken, int index) {
        int best = -1;
        double bestDistance = CLASH_REACH * CLASH_REACH;
        for (int other = 0; other < targets.length; other++) {
            if (taken[other] || targets[other] != GraspTarget.CREATURE) {
                continue;
            }
            double dx = x[other] - x[index];
            double dz = z[other] - z[index];
            double distance = dx * dx + dz * dz;
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = other;
            }
        }
        return best;
    }
}
