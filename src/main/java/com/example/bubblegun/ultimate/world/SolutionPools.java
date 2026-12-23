package com.example.bubblegun.ultimate.world;

import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.fluid.ModFluids;
import com.example.bubblegun.ultimate.UltimateConfig;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

/**
 * Pools of soap solution the expansion's ultimates leave behind, which dry up after
 * {@link UltimateConfig.World#poolSeconds}: the wave's wake, the hands' last puddle, the divine meteor's basin. Only
 * open cells resting on solid ground are filled (nothing is replaced but air and soap puddles), never where the
 * caster could not build, never in a dimension where water boils, and not at all if
 * {@link UltimateConfig.World#solutionPools} is off. A pool that someone has meanwhile scooped up or built over is
 * left alone when its time comes; anything still pooled when the server stops is dried there and then, so no
 * ultimate leaves a lasting lake.
 */
public final class SolutionPools {

    /** The most pools waiting to dry at once, across the server; the oldest dry early beyond it. */
    private static final int MAX_POOLED = 1024;
    /** How far below a spot its floor is looked for, blocks. */
    private static final int FLOOR_SEARCH = 6;

    private record Pool(RegistryKey<World> world, BlockPos pos, long dryAt) {
    }

    private static final Deque<Pool> POOLS = new ArrayDeque<>();

    private SolutionPools() {
    }

    /**
     * Pours a pool round {@code centre}: into the lowest open cells within {@code radius} that rest on solid ground,
     * nearest the centre first.
     *
     * @param owner whose ultimate it is (cells they could not build in are skipped); null for no such check
     * @param most  the most sources to pour
     * @return how many were poured
     */
    public static int pour(ServerWorld world, @Nullable ServerPlayerEntity owner, BlockPos centre, double radius,
                           int most) {
        if (!UltimateConfig.get().world.solutionPools || most <= 0 || world.getDimension().ultrawarm()) {
            return 0;
        }
        int reach = Math.max(0, (int) Math.floor(radius));
        List<BlockPos> floor = new ArrayList<>();
        int lowest = Integer.MAX_VALUE;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx * dx + dz * dz > radius * radius) {
                    continue;
                }
                BlockPos cell = floorCell(world, centre.add(dx, 0, dz));
                if (cell == null || cell.getY() > lowest) {
                    continue;
                }
                if (cell.getY() < lowest) {
                    lowest = cell.getY();
                    floor.clear();
                }
                floor.add(cell);
            }
        }
        floor.sort(Comparator.comparingDouble(cell -> cell.getSquaredDistance(centre.getX(), cell.getY(),
                centre.getZ())));
        int poured = 0;
        for (BlockPos cell : floor) {
            if (poured >= most) {
                break;
            }
            if (place(world, owner, cell)) {
                poured++;
            }
        }
        return poured;
    }

    /** Pours one source into an open cell on solid ground; false if it may not or cannot go there. */
    public static boolean place(ServerWorld world, @Nullable ServerPlayerEntity owner, BlockPos pos) {
        if (!UltimateConfig.get().world.solutionPools || world.getDimension().ultrawarm() || !open(world, pos)
                || !world.isChunkLoaded(pos)) {
            return false;
        }
        BlockPos below = pos.down();
        if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) {
            return false;
        }
        if (owner != null && !world.canPlayerModifyAt(owner, pos)) {
            return false;
        }
        world.setBlockState(pos, ModFluids.SOAP_SOLUTION_BLOCK.getDefaultState(), Block.NOTIFY_ALL);
        long dryAt = world.getTime() + UltimateConfig.ticks(UltimateConfig.get().world.poolSeconds);
        POOLS.addLast(new Pool(world.getRegistryKey(), pos.toImmutable(), dryAt));
        while (POOLS.size() > MAX_POOLED) {
            dry(world.getServer(), POOLS.pollFirst());
        }
        return true;
    }

    /** Dries the pools whose time has come. Call once per server tick. */
    public static void tick(MinecraftServer server) {
        while (!POOLS.isEmpty()) {
            Pool pool = POOLS.peekFirst();
            ServerWorld world = server.getWorld(pool.world());
            if (world != null && world.getTime() < pool.dryAt()) {
                return;
            }
            dry(server, POOLS.pollFirst());
        }
    }

    /** Dries every pool there and then and forgets them (the server is stopping: they must not outlive it). */
    public static void clear(MinecraftServer server) {
        for (Pool pool : POOLS) {
            dry(server, pool);
        }
        POOLS.clear();
    }

    /** How many pools are waiting to dry. */
    public static int pooled() {
        return POOLS.size();
    }

    private static void dry(@Nullable MinecraftServer server, @Nullable Pool pool) {
        if (pool == null || server == null) {
            return;
        }
        ServerWorld world = server.getWorld(pool.world());
        if (world == null || !world.isChunkLoaded(pool.pos())) {
            return;
        }
        BlockState state = world.getBlockState(pool.pos());
        if (state.isOf(ModFluids.SOAP_SOLUTION_BLOCK) && world.getFluidState(pool.pos()).isStill()) {
            world.setBlockState(pool.pos(), Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
        }
    }

    /** The lowest open cell of a column resting on a solid top face, looking down from {@code top}; or null. */
    @Nullable
    private static BlockPos floorCell(ServerWorld world, BlockPos top) {
        BlockPos cell = top;
        if (!open(world, cell)) {
            cell = cell.up();
            if (!open(world, cell)) {
                return null;
            }
        }
        for (int down = 0; down < FLOOR_SEARCH; down++) {
            BlockPos below = cell.down();
            if (!open(world, below)) {
                return world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP) ? cell : null;
            }
            cell = below;
        }
        return null;
    }

    private static boolean open(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.isAir() || state.isOf(ModBlocks.SOAP_PUDDLE);
    }
}
