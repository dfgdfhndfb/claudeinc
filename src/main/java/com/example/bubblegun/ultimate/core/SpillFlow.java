package com.example.bubblegun.ultimate.core;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Where spilled soap runs: from where it lands over the floor around it, the way a liquid does. It never climbs a
 * step, so walls and rises turn it aside; it drops down steps of up to {@link #MAX_DROP} blocks; and of all the
 * cells it could run into next it always takes the lowest (then the nearest), so hollows fill before the spill
 * spreads on. The cells come out in the order they get wet, which is the order they are shown in.
 *
 * <p>Pure: the world is asked through {@link Floor}.
 */
public final class SpillFlow {

    /** The farthest down a spill runs from one cell to the next, blocks. */
    public static final int MAX_DROP = 2;

    /** The world, as far as the spill needs it. */
    @FunctionalInterface
    public interface Floor {
        /**
         * The height of the floor cell (an empty cell above something soap can lie on) in column (x, z) at most
         * {@code up} above and {@code down} below {@code y}, the highest such; null if there is none.
         */
        @Nullable
        Integer at(int x, int z, int y, int up, int down);
    }

    /**
     * One wet cell.
     *
     * @param thin whether it is at the spill's edge, next to a dry column (drawn as scattered droplets)
     */
    public record Cell(int x, int y, int z, boolean thin) {
    }

    private record Candidate(int x, int y, int z, double distance, int order) implements Comparable<Candidate> {
        @Override
        public int compareTo(Candidate other) {
            if (y != other.y) {
                return Integer.compare(y, other.y);
            }
            int byDistance = Double.compare(distance, other.distance);
            return byDistance != 0 ? byDistance : Integer.compare(order, other.order);
        }
    }

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private SpillFlow() {
    }

    /**
     * The cells a spill wets.
     *
     * @param x        the column it lands in
     * @param y        about the height it lands at
     * @param z        the column it lands in
     * @param maxCells the most cells it wets
     * @param radius   the farthest from where it lands it runs, blocks
     * @return the wet cells, in the order they get wet; empty if there is no floor where it lands
     */
    public static List<Cell> spread(Floor floor, int x, int y, int z, int maxCells, double radius) {
        List<Cell> wet = new ArrayList<>();
        if (maxCells <= 0 || !(radius >= 0.0)) {
            return wet;
        }
        Integer start = floor.at(x, z, y, 2, 4);
        if (start == null) {
            return wet;
        }
        double reach = radius * radius;
        PriorityQueue<Candidate> next = new PriorityQueue<>();
        Set<Long> seen = new HashSet<>();
        int order = 0;
        next.add(new Candidate(x, start, z, 0.0, order++));
        seen.add(key(x, z));
        List<int[]> cells = new ArrayList<>();
        while (!next.isEmpty() && cells.size() < maxCells) {
            Candidate cell = next.poll();
            cells.add(new int[]{cell.x, cell.y, cell.z});
            for (int[] side : SIDES) {
                int nx = cell.x + side[0];
                int nz = cell.z + side[1];
                double dx = nx - x;
                double dz = nz - z;
                double distance = dx * dx + dz * dz;
                if (distance > reach || !seen.add(key(nx, nz))) {
                    continue;
                }
                // Never up a step: a liquid goes round a rise or stops at a wall.
                Integer height = floor.at(nx, nz, cell.y, 0, MAX_DROP);
                if (height == null) {
                    seen.remove(key(nx, nz));
                    continue;
                }
                next.add(new Candidate(nx, height, nz, distance, order++));
            }
        }
        Set<Long> wetColumns = new HashSet<>();
        for (int[] cell : cells) {
            wetColumns.add(key(cell[0], cell[2]));
        }
        for (int[] cell : cells) {
            boolean edge = false;
            for (int[] side : SIDES) {
                edge |= !wetColumns.contains(key(cell[0] + side[0], cell[2] + side[1]));
            }
            wet.add(new Cell(cell[0], cell[1], cell[2], edge));
        }
        return wet;
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }
}
