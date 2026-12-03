package com.example.bubblegun.entity;

import com.example.bubblegun.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Leaves soap solution on the ground: a lumpy puddle under the splash and blobs that fly off
 * in all directions and leave their own splotches where they land.
 *
 * <p>Every puddle is a union of a few overlapping circles ("lobes") with a ragged edge,
 * so no two puddles have the same shape.
 */
public final class SoapPuddles {

    /** How far down from the splash the ground is searched for, so pops in the air still leave a puddle. */
    private static final int MAX_FALL = 6;
    /** Around the centre the ground may rise this many blocks (slopes, steps)… */
    private static final int MAX_STEP_UP = 1;
    /** …or drop this many. */
    private static final int MAX_STEP_DOWN = 2;
    /** A blob that hits a wall runs down it at most this many blocks before it settles. */
    private static final int MAX_RUN_DOWN = 3;

    private static final int CORE_MIN_LOBES = 3;
    private static final int CORE_EXTRA_LOBES = 3;
    private static final int SPLOTCH_MIN_LOBES = 1;
    private static final int SPLOTCH_EXTRA_LOBES = 2;
    /** Lobe centres lie at most this share of the radius away from the puddle centre. */
    private static final double LOBE_OFFSET_SHARE = 0.65;
    private static final double LOBE_MIN_RADIUS_SHARE = 0.45;
    private static final double LOBE_RADIUS_JITTER_SHARE = 0.45;
    /** A cell right at a lobe edge is kept with this chance; deeper inside the chance grows to 1. */
    private static final double EDGE_KEEP_CHANCE = 0.3;
    /** Depth, in blocks, from the edge after which every cell is kept. */
    private static final double RAGGED_EDGE_WIDTH = 0.9;

    private static final double SPLOTCH_MIN_RADIUS = 0.6;
    private static final double SPLOTCH_RADIUS_JITTER = 1.0;

    /** Blobs start a little above the splash so they do not hit the floor right away. */
    private static final double LAUNCH_LIFT = 0.3;
    private static final double LAUNCH_MIN_HORIZONTAL = 0.12;
    private static final double LAUNCH_HORIZONTAL_JITTER = 0.22;
    private static final double LAUNCH_MIN_VERTICAL = 0.22;
    private static final double LAUNCH_VERTICAL_JITTER = 0.25;

    private SoapPuddles() {
    }

    /** One circle of a puddle, in world coordinates. */
    private record Lobe(double x, double z, double radius) {
    }

    /**
     * Leaves a lumpy puddle on the ground under {@code center}.
     *
     * @param radius rough puddle radius in blocks; values of 0 or less do nothing
     * @return the number of puddle blocks placed
     */
    public static int spread(ServerWorld world, Vec3d center, double radius) {
        if (radius <= 0.0) {
            return 0;
        }
        BlockPos ground = findSurface(world, BlockPos.ofFloored(center), 0, MAX_FALL);
        if (ground == null) {
            return 0;
        }
        Random random = world.getRandom();
        int lobes = CORE_MIN_LOBES + random.nextInt(CORE_EXTRA_LOBES + 1);
        return blot(world, ground, center.x, center.z, radius, lobes);
    }

    /**
     * Leaves a small random splotch where a flying blob landed. A blob that hit a wall or a ceiling
     * runs down to the nearest floor below {@code landing} first.
     *
     * @param landing the empty cell the blob ended up in
     * @param at      exact landing point, used as the splotch centre
     * @return the number of puddle blocks placed
     */
    public static int splat(ServerWorld world, BlockPos landing, Vec3d at) {
        BlockPos ground = findSurface(world, landing, 0, MAX_RUN_DOWN);
        if (ground == null) {
            return 0;
        }
        Random random = world.getRandom();
        double radius = SPLOTCH_MIN_RADIUS + random.nextDouble() * SPLOTCH_RADIUS_JITTER;
        int lobes = SPLOTCH_MIN_LOBES + random.nextInt(SPLOTCH_EXTRA_LOBES + 1);
        return blot(world, ground, at.x, at.z, radius, lobes);
    }

    /**
     * Throws {@code count} soap blobs out of {@code center} in random directions and at random speeds.
     *
     * @param owner whoever caused the splash; their own blobs do not soap them
     */
    public static void launchBlobs(ServerWorld world, Vec3d center, int count, @Nullable Entity owner) {
        Random random = world.getRandom();
        for (int i = 0; i < count; i++) {
            float angle = random.nextFloat() * MathHelper.TAU;
            double horizontal = LAUNCH_MIN_HORIZONTAL + random.nextDouble() * LAUNCH_HORIZONTAL_JITTER;
            double vertical = LAUNCH_MIN_VERTICAL + random.nextDouble() * LAUNCH_VERTICAL_JITTER;

            SoapBlobEntity blob = new SoapBlobEntity(world, center.x, center.y + LAUNCH_LIFT, center.z);
            blob.setOwner(owner);
            blob.setVelocity(MathHelper.cos(angle) * horizontal, vertical, MathHelper.sin(angle) * horizontal);
            world.spawnEntity(blob);
        }
    }

    /** Fills the union of {@code lobeCount} random circles around (x, z) at the height of {@code ground}. */
    private static int blot(ServerWorld world, BlockPos ground, double x, double z, double radius, int lobeCount) {
        Random random = world.getRandom();
        List<Lobe> lobes = new ArrayList<>(lobeCount);
        // The first lobe is always centred, so the puddle covers the impact point itself.
        lobes.add(new Lobe(x, z, radius * (LOBE_MIN_RADIUS_SHARE + LOBE_RADIUS_JITTER_SHARE)));
        for (int i = 1; i < lobeCount; i++) {
            float angle = random.nextFloat() * MathHelper.TAU;
            double offset = random.nextDouble() * radius * LOBE_OFFSET_SHARE;
            double lobeRadius = radius * (LOBE_MIN_RADIUS_SHARE + random.nextDouble() * LOBE_RADIUS_JITTER_SHARE);
            lobes.add(new Lobe(x + MathHelper.cos(angle) * offset, z + MathHelper.sin(angle) * offset, lobeRadius));
        }

        // Lobes reach at most offset + radius = radius * (0.65 + 0.9) from the centre.
        int reach = MathHelper.ceil(radius * (LOBE_OFFSET_SHARE + LOBE_MIN_RADIUS_SHARE + LOBE_RADIUS_JITTER_SHARE));
        int centerX = MathHelper.floor(x);
        int centerZ = MathHelper.floor(z);
        int placed = 0;

        for (int cellX = centerX - reach; cellX <= centerX + reach; cellX++) {
            for (int cellZ = centerZ - reach; cellZ <= centerZ + reach; cellZ++) {
                double depth = depthInside(lobes, cellX + 0.5, cellZ + 0.5);
                if (depth < 0.0) {
                    continue;
                }
                double keepChance = Math.min(1.0, EDGE_KEEP_CHANCE + depth / RAGGED_EDGE_WIDTH);
                if (random.nextDouble() > keepChance) {
                    continue;
                }
                BlockPos start = new BlockPos(cellX, ground.getY(), cellZ);
                BlockPos cell = findSurface(world, start, MAX_STEP_UP, MAX_STEP_DOWN);
                if (cell != null && world.setBlockState(cell, ModBlocks.SOAP_PUDDLE.getDefaultState(),
                        Block.NOTIFY_LISTENERS)) {
                    placed++;
                }
            }
        }
        return placed;
    }

    /** How far, in blocks, the point lies inside the deepest lobe; negative if it is outside all of them. */
    private static double depthInside(List<Lobe> lobes, double x, double z) {
        double best = Double.NEGATIVE_INFINITY;
        for (Lobe lobe : lobes) {
            double distance = Math.sqrt(MathHelper.square(x - lobe.x()) + MathHelper.square(z - lobe.z()));
            best = Math.max(best, lobe.radius() - distance);
        }
        return best;
    }

    /**
     * Finds the highest empty cell above solid ground in a column, between {@code up} blocks above
     * and {@code down} blocks below {@code start}.
     */
    @Nullable
    private static BlockPos findSurface(ServerWorld world, BlockPos start, int up, int down) {
        BlockState puddle = ModBlocks.SOAP_PUDDLE.getDefaultState();
        for (int offset = up; offset >= -down; offset--) {
            BlockPos cell = start.up(offset);
            if (world.getBlockState(cell).isAir() && puddle.canPlaceAt(world, cell)) {
                return cell;
            }
        }
        return null;
    }
}
