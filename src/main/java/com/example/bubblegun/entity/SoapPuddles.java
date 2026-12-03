package com.example.bubblegun.entity;

import com.example.bubblegun.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

/**
 * Leaves a round, ragged-edged puddle of soap solution on the ground under a splash.
 */
public final class SoapPuddles {

    /** How far down from the splash the ground is searched for, so pops in the air still leave a puddle. */
    private static final int MAX_FALL = 6;
    /** Around the centre the ground may rise this many blocks (slopes, steps)… */
    private static final int MAX_STEP_UP = 1;
    /** …or drop this many. */
    private static final int MAX_STEP_DOWN = 2;
    /** Outer share of the radius where cells are skipped more and more often, so the edge looks splashed. */
    private static final double RAGGED_EDGE_SHARE = 0.4;

    private SoapPuddles() {
    }

    /**
     * Covers the ground around {@code center} with soap puddle blocks.
     * Only empty air cells above solid ground are used; nothing else is replaced.
     *
     * @param radius puddle radius in blocks; values of 0 or less do nothing
     * @return the number of puddle blocks placed
     */
    public static int spread(ServerWorld world, Vec3d center, double radius) {
        if (radius <= 0.0) {
            return 0;
        }
        BlockState puddle = ModBlocks.SOAP_PUDDLE.getDefaultState();
        BlockPos ground = findSurface(world, puddle, BlockPos.ofFloored(center), 0, MAX_FALL);
        if (ground == null) {
            return 0;
        }

        Random random = world.getRandom();
        int reach = (int) Math.ceil(radius);
        double raggedWidth = radius * RAGGED_EDGE_SHARE;
        int placed = 0;

        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double distance = Math.sqrt((double) dx * dx + (double) dz * dz);
                if (distance > radius) {
                    continue;
                }
                // 1 inside the solid core, falling to 0 at the very edge.
                double keepChance = Math.min(1.0, (radius - distance) / raggedWidth);
                if (random.nextDouble() > keepChance) {
                    continue;
                }
                BlockPos cell = findSurface(world, puddle, ground.add(dx, 0, dz), MAX_STEP_UP, MAX_STEP_DOWN);
                if (cell != null && world.setBlockState(cell, puddle, Block.NOTIFY_LISTENERS)) {
                    placed++;
                }
            }
        }
        return placed;
    }

    /**
     * Finds the highest empty cell above solid ground in a column, between {@code up} blocks above
     * and {@code down} blocks below {@code start}.
     */
    @Nullable
    private static BlockPos findSurface(ServerWorld world, BlockState puddle, BlockPos start, int up, int down) {
        for (int offset = up; offset >= -down; offset--) {
            BlockPos cell = start.up(offset);
            if (world.getBlockState(cell).isAir() && puddle.canPlaceAt(world, cell)) {
                return cell;
            }
        }
        return null;
    }
}
