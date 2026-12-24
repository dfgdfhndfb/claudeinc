package com.example.bubblegun.entity;

import com.example.bubblegun.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Leaves soap solution around a splash: a lumpy puddle on the floor, splotches on nearby walls
 * and blobs that fly off in all directions and leave their own splotches where they land.
 *
 * <p>Every puddle and splotch is a union of a few overlapping circles ("lobes") with a ragged edge,
 * so no two of them have the same shape.
 */
public final class SoapPuddles {

    /** How far down from the splash the ground is searched for, so pops in the air still leave a puddle. */
    private static final int MAX_FALL = 6;
    /** Around the centre the ground may rise this many blocks (slopes, steps)… */
    private static final int MAX_STEP_UP = 1;
    /** …or drop this many. */
    private static final int MAX_STEP_DOWN = 2;
    /** Soap that ends up on a wall also runs down it at most this many blocks to the floor. */
    private static final int MAX_RUN_DOWN = 3;

    private static final int CORE_MIN_LOBES = 3;
    private static final int CORE_EXTRA_LOBES = 3;
    private static final int SPLOTCH_MIN_LOBES = 1;
    private static final int SPLOTCH_EXTRA_LOBES = 2;
    /** Lobe centres lie at most this share of the radius away from the puddle centre. */
    private static final double LOBE_OFFSET_SHARE = 0.65;
    private static final double LOBE_MIN_RADIUS_SHARE = 0.45;
    private static final double LOBE_RADIUS_JITTER_SHARE = 0.45;
    /** Farthest a lobe can reach, as a share of the radius: largest offset plus largest lobe radius. */
    private static final double MAX_REACH_SHARE = LOBE_OFFSET_SHARE + LOBE_MIN_RADIUS_SHARE + LOBE_RADIUS_JITTER_SHARE;
    /** A cell right at a lobe edge is kept with this chance; deeper inside the chance grows to 1. */
    private static final double EDGE_KEEP_CHANCE = 0.3;
    /** Depth, in blocks, from the edge after which every cell is kept. */
    private static final double RAGGED_EDGE_WIDTH = 0.9;
    /** Cells less deep than this inside a puddle are drawn as scattered droplets. */
    private static final double EDGE_DEPTH = 0.7;

    private static final double SPLOTCH_MIN_RADIUS = 0.6;
    private static final double SPLOTCH_RADIUS_JITTER = 1.0;
    /** Chance that a blob hitting a wall also leaves a small puddle on the floor under it. */
    private static final double WALL_DRIP_CHANCE = 0.5;

    /** Walls are splashed up to this many blocks above the floor under the splash. */
    private static final int WALL_COAT_HEIGHT = 2;
    /** Walls are splashed this many times farther than the floor puddle reaches. */
    private static final double WALL_COAT_REACH_SHARE = 1.3;
    /** Chance that a wall face right next to the centre gets a splotch; it drops to 0 at the edge. */
    private static final double WALL_COAT_CHANCE = 0.8;
    /** Inside this share of the wall splash reach the walls get solid splotches, farther out droplets. */
    private static final double WALL_COAT_SOLID_SHARE = 0.5;

    /** Blobs start a little above the splash so they do not hit the floor right away. */
    private static final double LAUNCH_LIFT = 0.3;
    private static final double LAUNCH_MIN_HORIZONTAL = 0.12;
    private static final double LAUNCH_HORIZONTAL_JITTER = 0.22;
    private static final double LAUNCH_MIN_VERTICAL = 0.22;
    private static final double LAUNCH_VERTICAL_JITTER = 0.25;

    private static final Direction[] WALL_SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private SoapPuddles() {
    }

    /** One circle of a puddle in the 2D coordinates of its surface, relative to the puddle centre. */
    private record Lobe(double u, double v, double radius) {
    }

    /**
     * Leaves a lumpy puddle on the ground under {@code center} and splashes the walls around it.
     *
     * @param radius rough puddle radius in blocks; values of 0 or less do nothing
     * @return the number of puddle blocks placed
     */
    public static int spread(ServerWorld world, Vec3d center, double radius) {
        if (radius <= 0.0) {
            return 0;
        }
        BlockPos ground = findFloor(world, BlockPos.ofFloored(center), 0, MAX_FALL);
        if (ground == null) {
            return 0;
        }
        Random random = world.getRandom();
        int lobes = CORE_MIN_LOBES + random.nextInt(CORE_EXTRA_LOBES + 1);
        return blotFloor(world, ground, center.x, center.z, radius, lobes) + coatWalls(world, ground, center, radius);
    }

    /**
     * Leaves a small random splotch on the floor where a flying blob landed.
     *
     * @param landing the empty cell the blob ended up in; soap runs down to the floor below it
     * @param at      exact landing point, used as the splotch centre
     * @return the number of puddle blocks placed
     */
    public static int splatFloor(ServerWorld world, BlockPos landing, Vec3d at) {
        BlockPos ground = findFloor(world, landing, 0, MAX_RUN_DOWN);
        if (ground == null) {
            return 0;
        }
        Random random = world.getRandom();
        return blotFloor(world, ground, at.x, at.z, splotchRadius(random), splotchLobes(random));
    }

    /**
     * Leaves a small random splotch on a wall where a flying blob hit it; sometimes a little of
     * the soap also runs down to the floor.
     *
     * @param landing the empty cell in front of the wall
     * @param wall    direction from {@code landing} to the wall (horizontal)
     * @param at      exact hit point on the wall, used as the splotch centre
     * @return the number of puddle blocks placed
     * @throws IllegalArgumentException if {@code wall} is not horizontal
     */
    public static int splatWall(ServerWorld world, BlockPos landing, Direction wall, Vec3d at) {
        if (!wall.getAxis().isHorizontal()) {
            throw new IllegalArgumentException("a wall must be in a horizontal direction, got " + wall);
        }
        Random random = world.getRandom();
        // u runs along the wall, v up it.
        Direction along = wall.rotateYClockwise();
        double radius = splotchRadius(random);
        List<Lobe> lobes = makeLobes(random, radius, splotchLobes(random));
        Vec3d landingCenter = Vec3d.ofCenter(landing);
        double centerU = along.getOffsetX() * (landingCenter.x - at.x) + along.getOffsetZ() * (landingCenter.z - at.z);
        double centerV = landingCenter.y - at.y;

        int reach = MathHelper.ceil(radius * MAX_REACH_SHARE);
        int placed = 0;
        for (int du = -reach; du <= reach; du++) {
            for (int dv = -reach; dv <= reach; dv++) {
                double depth = depthInside(lobes, du + centerU, dv + centerV);
                if (!keepCell(random, depth)) {
                    continue;
                }
                BlockPos cell = landing.offset(along, du).up(dv);
                if (place(world, cell, ModBlocks.SOAP_PUDDLE.stateFor(wall, isEdge(depth)))) {
                    placed++;
                }
            }
        }
        if (random.nextDouble() < WALL_DRIP_CHANCE) {
            placed += splatFloor(world, landing, at);
        }
        return placed;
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

    /** Fills a lumpy floor puddle around (x, z) at the height of {@code ground}, following small steps. */
    private static int blotFloor(ServerWorld world, BlockPos ground, double x, double z, double radius, int lobeCount) {
        Random random = world.getRandom();
        List<Lobe> lobes = makeLobes(random, radius, lobeCount);
        int reach = MathHelper.ceil(radius * MAX_REACH_SHARE);
        int centerX = MathHelper.floor(x);
        int centerZ = MathHelper.floor(z);
        int placed = 0;

        for (int cellX = centerX - reach; cellX <= centerX + reach; cellX++) {
            for (int cellZ = centerZ - reach; cellZ <= centerZ + reach; cellZ++) {
                double depth = depthInside(lobes, cellX + 0.5 - x, cellZ + 0.5 - z);
                if (!keepCell(random, depth)) {
                    continue;
                }
                BlockPos cell = findFloor(world, new BlockPos(cellX, ground.getY(), cellZ), MAX_STEP_UP, MAX_STEP_DOWN);
                if (cell != null && place(world, cell, ModBlocks.SOAP_PUDDLE.stateFor(Direction.DOWN, isEdge(depth)))) {
                    placed++;
                }
            }
        }
        return placed;
    }

    /** Puts splotches on the wall faces around a splash, more often the closer they are. */
    private static int coatWalls(ServerWorld world, BlockPos ground, Vec3d center, double radius) {
        Random random = world.getRandom();
        double coatRadius = radius * WALL_COAT_REACH_SHARE;
        int reach = MathHelper.ceil(coatRadius);
        int placed = 0;

        for (BlockPos pos : BlockPos.iterate(ground.add(-reach, 0, -reach), ground.add(reach, WALL_COAT_HEIGHT, reach))) {
            double distance = Math.sqrt(MathHelper.square(pos.getX() + 0.5 - center.x)
                    + MathHelper.square(pos.getZ() + 0.5 - center.z));
            if (distance > coatRadius || random.nextDouble() > WALL_COAT_CHANCE * (1.0 - distance / coatRadius)) {
                continue;
            }
            BlockPos cell = pos.toImmutable();
            // Far from the splash only droplets reach the walls.
            boolean thin = distance > coatRadius * WALL_COAT_SOLID_SHARE;
            for (Direction wall : WALL_SIDES) {
                if (place(world, cell, ModBlocks.SOAP_PUDDLE.stateFor(wall, thin))) {
                    placed++;
                    break;
                }
            }
        }
        return placed;
    }

    /**
     * Leaves one small blot of soap in the cell, if it is empty air above solid ground: the slime trail of
     * the soap slug minion.
     *
     * @return whether a blot was placed
     */
    public static boolean placeTrail(ServerWorld world, BlockPos cell) {
        return place(world, cell, ModBlocks.SOAP_PUDDLE.stateFor(Direction.DOWN, true));
    }

    /**
     * Wets one floor cell, if it is empty air above ground soap can lie on: a cell of a spreading spill.
     *
     * @param thin whether it is at the spill's edge (scattered droplets)
     * @return whether a puddle cell was placed
     */
    public static boolean placeFloor(ServerWorld world, BlockPos cell, boolean thin) {
        return place(world, cell, ModBlocks.SOAP_PUDDLE.stateFor(Direction.DOWN, thin));
    }

    /**
     * Whether soap could lie in the cell: empty air (or soap already) above ground a floor puddle can rest on.
     */
    public static boolean isFloorCell(ServerWorld world, BlockPos cell) {
        BlockState state = world.getBlockState(cell);
        if (state.isOf(ModBlocks.SOAP_PUDDLE)) {
            return true;
        }
        return state.isAir() && ModBlocks.SOAP_PUDDLE.stateFor(Direction.DOWN).canPlaceAt(world, cell);
    }

    /**
     * Places {@code state} if the cell is empty air and the state can stay there, joined to the puddles
     * already around it (they join back through the neighbour updates the placement sends).
     */
    private static boolean place(ServerWorld world, BlockPos cell, BlockState state) {
        if (!world.getBlockState(cell).isAir() || !state.canPlaceAt(world, cell)) {
            return false;
        }
        BlockState joined = ModBlocks.SOAP_PUDDLE.withConnections(state, world, cell);
        return world.setBlockState(cell, joined, Block.NOTIFY_LISTENERS);
    }

    private static double splotchRadius(Random random) {
        return SPLOTCH_MIN_RADIUS + random.nextDouble() * SPLOTCH_RADIUS_JITTER;
    }

    private static int splotchLobes(Random random) {
        return SPLOTCH_MIN_LOBES + random.nextInt(SPLOTCH_EXTRA_LOBES + 1);
    }

    /** Random overlapping circles around (0, 0); the first one is always centred on the impact point. */
    private static List<Lobe> makeLobes(Random random, double radius, int count) {
        List<Lobe> lobes = new ArrayList<>(Math.max(1, count));
        lobes.add(new Lobe(0.0, 0.0, radius * (LOBE_MIN_RADIUS_SHARE + LOBE_RADIUS_JITTER_SHARE)));
        for (int i = 1; i < count; i++) {
            float angle = random.nextFloat() * MathHelper.TAU;
            double offset = random.nextDouble() * radius * LOBE_OFFSET_SHARE;
            double lobeRadius = radius * (LOBE_MIN_RADIUS_SHARE + random.nextDouble() * LOBE_RADIUS_JITTER_SHARE);
            lobes.add(new Lobe(MathHelper.cos(angle) * offset, MathHelper.sin(angle) * offset, lobeRadius));
        }
        return lobes;
    }

    /** How far, in blocks, the point (u, v) lies inside the deepest lobe; negative if outside all of them. */
    private static double depthInside(List<Lobe> lobes, double u, double v) {
        double depth = Double.NEGATIVE_INFINITY;
        for (Lobe lobe : lobes) {
            double distance = Math.sqrt(MathHelper.square(u - lobe.u()) + MathHelper.square(v - lobe.v()));
            depth = Math.max(depth, lobe.radius() - distance);
        }
        return depth;
    }

    /** Decides whether a cell at {@code depth} inside the puddle is wet, with a ragged edge. */
    private static boolean keepCell(Random random, double depth) {
        if (depth < 0.0) {
            return false;
        }
        return random.nextDouble() <= Math.min(1.0, EDGE_KEEP_CHANCE + depth / RAGGED_EDGE_WIDTH);
    }

    /** Cells near the edge of a puddle get the thin, droplet-scattered look, so the puddle fades out. */
    private static boolean isEdge(double depth) {
        return depth < EDGE_DEPTH;
    }

    /**
     * Finds the highest empty cell above solid ground in a column, between {@code up} blocks above
     * and {@code down} blocks below {@code start}.
     */
    @Nullable
    private static BlockPos findFloor(ServerWorld world, BlockPos start, int up, int down) {
        BlockState puddle = ModBlocks.SOAP_PUDDLE.stateFor(Direction.DOWN);
        for (int offset = up; offset >= -down; offset--) {
            BlockPos cell = start.up(offset);
            if (world.getBlockState(cell).isAir() && puddle.canPlaceAt(world, cell)) {
                return cell;
            }
        }
        return null;
    }
}
