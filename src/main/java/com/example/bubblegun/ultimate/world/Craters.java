package com.example.bubblegun.ultimate.world;

import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.ultimate.UltimateConfig;
import com.example.bubblegun.ultimate.core.CraterShape;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldEvents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Turns a {@link CraterShape} into world changes: blown-away cells, a lining of bubble blocks, a splash ring on the
 * surface around it and a few shards of burst shell stuck upright at its edge. The changes are queued with
 * {@link WorldWork} nearest first, so the crater opens outwards; every one is checked with
 * {@link BubbleTerrain#mayChange} as it happens (the world may have changed in between).
 */
public final class Craters {

    /** One in this many blown-away blocks shows the vanilla break burst (fragments and sound). */
    private static final int BREAK_BURST_EVERY = 5;
    /** How far down from a blast point the ground is looked for, blocks. */
    private static final int GROUND_SEARCH = 12;

    private Craters() {
    }

    /**
     * The surface block under (or at) a point: the highest solid block with open space above it, at most
     * {@link #GROUND_SEARCH} blocks down. Null if there is none (a blast in the air).
     */
    @Nullable
    public static BlockPos ground(ServerWorld world, Vec3d at) {
        BlockPos start = BlockPos.ofFloored(at).up();
        for (int down = 0; down <= GROUND_SEARCH; down++) {
            BlockPos cell = start.down(down);
            BlockState state = world.getBlockState(cell);
            if (state.isSolidBlock(world, cell) && !world.getBlockState(cell.up()).isSolidBlock(world, cell.up())) {
                return cell;
            }
        }
        return null;
    }

    /**
     * Blows a crater around the surface block {@code ground} and queues it.
     *
     * @param then run once the last change is made (puddles go in then, on the finished crater)
     * @return how many changes were queued (0 if block changes are off here; {@code then} still runs)
     */
    public static int blast(ServerWorld world, @Nullable ServerPlayerEntity caster, BlockPos ground,
                            CraterShape shape, Runnable then) {
        if (!BubbleTerrain.blocksAllowed(world) || caster == null) {
            then.run();
            return 0;
        }
        boolean drop = UltimateConfig.get().world.dropBlocks;
        List<Change> changes = new ArrayList<>();
        int reach = shape.reach();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                for (int dy = shape.top(); dy >= shape.bottom(); dy--) {
                    CraterShape.Cell cell = shape.at(dx, dy, dz);
                    if (cell != CraterShape.Cell.KEEP) {
                        double distance = Math.sqrt((double) dx * dx + (double) dz * dz + dy * dy * 0.25);
                        changes.add(new Change(ground.add(dx, dy, dz), cell, shape.hash(dx, dy, dz, 7),
                                distance));
                    }
                }
                if (shape.shard(dx, dz)) {
                    double distance = Math.sqrt((double) dx * dx + (double) dz * dz) + 0.5;
                    changes.add(new Change(ground.add(dx, 0, dz), null, shape.shardHeight(dx, dz), distance));
                }
            }
        }
        changes.sort(Comparator.comparingDouble(Change::distance));
        List<WorldWork.Step> steps = new ArrayList<>(changes.size());
        int[] broken = {0};
        for (Change change : changes) {
            steps.add(target -> apply(target, caster, change, drop, broken));
        }
        WorldWork.queue(world, steps, then);
        return steps.size();
    }

    /** One planned change: a crater cell, or a shard ({@code cell} null, {@code pick} its height). */
    private record Change(BlockPos pos, @Nullable CraterShape.Cell cell, double pick, double distance) {
    }

    private static void apply(ServerWorld world, ServerPlayerEntity caster, Change change, boolean drop,
                              int[] broken) {
        if (!world.isChunkLoaded(change.pos)) {
            return;
        }
        if (change.cell == null) {
            shard(world, caster, change.pos, (int) change.pick);
            return;
        }
        BlockState state = world.getBlockState(change.pos);
        if (!BubbleTerrain.mayChange(world, caster, change.pos, state)) {
            return;
        }
        switch (change.cell) {
            case BREAK -> blowAway(world, change.pos, state, drop, broken);
            case LINE -> soak(world, change.pos, state, change.pick, drop, broken);
            case SPLASH -> {
                BlockPos above = change.pos.up();
                BlockState over = world.getBlockState(above);
                if (over.isAir() || over.isReplaceable()) {
                    soak(world, change.pos, state, change.pick, drop, broken);
                }
            }
            default -> {
            }
        }
    }

    private static void blowAway(ServerWorld world, BlockPos pos, BlockState state, boolean drop, int[] broken) {
        if (drop) {
            Block.dropStacks(state, world, pos);
        }
        if (broken[0]++ % BREAK_BURST_EVERY == 0) {
            world.syncWorldEvent(WorldEvents.BLOCK_BROKEN, pos, Block.getRawIdFromState(state));
        }
        world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
    }

    private static void soak(ServerWorld world, BlockPos pos, BlockState state, double pick, boolean drop,
                             int[] broken) {
        BlockState turned = BubbleTerrain.soaked(world, pos, state, pick);
        if (turned == null) {
            blowAway(world, pos, state, drop, broken);
        } else if (turned != state) {
            world.setBlockState(pos, turned, Block.NOTIFY_ALL);
        }
    }

    /** Sticks a shard of set film upright in the surface of a column. */
    private static void shard(ServerWorld world, ServerPlayerEntity caster, BlockPos column, int height) {
        BlockPos base = null;
        for (int dy = 2; dy >= -3; dy--) {
            BlockPos cell = column.up(dy);
            if (world.getBlockState(cell).isSolidBlock(world, cell) && world.getBlockState(cell.up()).isAir()) {
                base = cell.up();
                break;
            }
        }
        if (base == null) {
            return;
        }
        BlockState film = ModBlocks.HARDENED_BUBBLE.getDefaultState();
        for (int up = 0; up < height; up++) {
            BlockPos cell = base.up(up);
            if (!world.getBlockState(cell).isAir() || !world.canPlayerModifyAt(caster, cell)) {
                return;
            }
            world.setBlockState(cell, film, Block.NOTIFY_ALL);
        }
    }
}
