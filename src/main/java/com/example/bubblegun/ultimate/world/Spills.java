package com.example.bubblegun.ultimate.world;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ultimate.core.SpillFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Spilled bubble liquid: soap solution running out over the ground from a blast, made of the mod's own soap
 * puddles ({@link SoapPuddles}), so it joins the puddles around it, shows bubbles and shine like them and dries out
 * the way they do. Where it runs is worked out by {@link SpillFlow}: never uphill, round walls and rises, hollows
 * first. It spreads a few cells a tick, so it is seen to flow.
 */
public final class Spills {

    /** Cells wetted per tick of a spreading spill. */
    public static final int CELLS_PER_TICK = 10;
    /** The most spills spreading at once; more are dropped (their blasts still leave puddles). */
    private static final int MAX_FLOWS = 64;

    /** A spreading spill: its batches still to wet, one a tick. */
    private record Flow(ServerWorld world, ArrayDeque<List<SpillFlow.Cell>> batches) {
    }

    private static final List<Flow> FLOWS = new ArrayList<>();

    private Spills() {
    }

    /**
     * Plans a spill from a point and starts it.
     *
     * @param cells  how many cells it wets at most
     * @param radius how far it runs, blocks
     * @return how many cells it will wet
     */
    public static int spill(ServerWorld world, Vec3d from, int cells, double radius) {
        if (cells <= 0 || radius <= 0.0) {
            return 0;
        }
        BlockPos start = BlockPos.ofFloored(from);
        SpillFlow.Floor floor = (x, z, y, up, down) -> {
            for (int cell = y + up; cell >= y - down; cell--) {
                if (SoapPuddles.isFloorCell(world, new BlockPos(x, cell, z))) {
                    return cell;
                }
            }
            return null;
        };
        List<SpillFlow.Cell> wet = SpillFlow.spread(floor, start.getX(), start.getY(), start.getZ(), cells, radius);
        if (wet.isEmpty()) {
            return 0;
        }
        if (FLOWS.size() >= MAX_FLOWS) {
            return 0;
        }
        // A spill shows in waves: each tick wets a few cells, so it is seen to creep outwards.
        ArrayDeque<List<SpillFlow.Cell>> batches = new ArrayDeque<>();
        for (int index = 0; index < wet.size(); index += CELLS_PER_TICK) {
            batches.add(wet.subList(index, Math.min(wet.size(), index + CELLS_PER_TICK)));
        }
        FLOWS.add(new Flow(world, batches));
        return wet.size();
    }

    /** Spreads every spill by one batch. Call at the end of every server tick. */
    public static void tick(MinecraftServer server) {
        Iterator<Flow> iterator = FLOWS.iterator();
        while (iterator.hasNext()) {
            Flow flow = iterator.next();
            List<SpillFlow.Cell> batch = flow.batches.poll();
            if (batch == null || server.getWorld(flow.world.getRegistryKey()) != flow.world) {
                iterator.remove();
                continue;
            }
            for (SpillFlow.Cell cell : batch) {
                BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
                if (flow.world.isChunkLoaded(pos)) {
                    SoapPuddles.placeFloor(flow.world, pos, cell.thin());
                }
            }
            if (flow.batches.isEmpty()) {
                iterator.remove();
            }
        }
    }

    /** Drops every spill (the server stopping). */
    public static void clear() {
        FLOWS.clear();
    }

    /** How many spills are spreading. */
    public static int flowing() {
        return FLOWS.size();
    }
}
