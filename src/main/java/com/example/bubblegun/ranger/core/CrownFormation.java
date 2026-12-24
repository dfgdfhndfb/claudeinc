package com.example.bubblegun.ranger.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The crown of Bubble Armageddon: cores on two tilted rings over the shooter, turning as the attack gathers, and
 * which foe each core is loosed at (round the list of targets, nearest first, so every target is hit before any is
 * hit twice).
 */
public final class CrownFormation {

    /** Cores in a full crown. */
    public static final int CORES = 20;
    /** Height of the crown's centre over the shooter's eyes, blocks. */
    public static final double HEIGHT = 3.2;

    private CrownFormation() {
    }

    /**
     * Where the cores are {@code turn} radians into their spin.
     *
     * @param count how many (at most {@link #CORES})
     */
    public static List<SpecialGeometry.Point> cores(SpecialGeometry.Point eye, int count, double turn) {
        int safe = Math.max(0, Math.min(CORES, count));
        List<SpecialGeometry.Point> cores = new ArrayList<>(safe);
        int inner = safe / 2;
        for (int index = 0; index < safe; index++) {
            boolean outer = index >= inner;
            int place = outer ? index - inner : index;
            int ring = Math.max(1, outer ? safe - inner : inner);
            double angle = Math.PI * 2.0 * place / ring + (outer ? -turn * 0.7 : turn);
            double radius = outer ? 4.6 : 2.8;
            double lift = outer ? 0.6 + 0.5 * Math.sin(angle * 2.0) : 1.4;
            cores.add(eye.add(new SpecialGeometry.Point(Math.cos(angle) * radius, HEIGHT + lift,
                    Math.sin(angle) * radius)));
        }
        return cores;
    }

    /** Which target (index into a list of {@code targets}) core {@code core} is loosed at, or -1 with none. */
    public static int targetOf(int core, int targets) {
        return targets <= 0 || core < 0 ? -1 : core % targets;
    }
}
