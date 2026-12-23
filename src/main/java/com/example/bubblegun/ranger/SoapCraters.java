package com.example.bubblegun.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.block.SoapyBlocks;
import com.example.bubblegun.fluid.ModFluids;
import com.example.bubblegun.ultimate.core.CraterShape;
import com.example.bubblegun.ultimate.world.BubbleTerrain;
import com.example.bubblegun.ultimate.world.Craters;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The small crater a ranger projectile with a crater ({@code ProjectileTraits#crater}) blows where it lands on the
 * ground: a ragged bowl lined with soapy versions of the blocks it was dug into (soapy sand in sand, soapy stone in
 * stone...), a ring of splashed soapy ground round it and a pool of soap solution gathering at its bottom.
 *
 * <p>It follows the ultimates' world rules ({@link BubbleTerrain}): only natural terrain, nothing protected, and
 * nothing at all where block changes or mob griefing are off: there it leaves neither crater nor pool, and the shot
 * just soaks the ground.
 */
public final class SoapCraters {

    /** The ground must be at most this far below the landing point, blocks, or there is no crater (a hit mid-air). */
    private static final double MAX_DROP = 2.0;
    /** The bowl's depth at its centre, as a share of its radius (the crater shape allows at most 0.4). */
    private static final double DEPTH_SHARE = 0.4;
    /** How high above the surface the blast clears plants and snow, as a share of the radius. */
    private static final double CEILING_SHARE = 0.4;
    /** How far the splash ring of soapy ground reaches beyond the bowl, as a share of the radius. */
    private static final double SPLASH = 0.35;
    /** The most solution sources poured into the bottom of one crater. */
    private static final int MAX_POOL = 5;
    /** How far below the crater's surface its bottom is looked for, blocks. */
    private static final int BOTTOM_SEARCH = 6;

    private SoapCraters() {
    }

    /**
     * Blows a soapy crater where a projectile landed, if there is ground right under it.
     *
     * @param owner  who shot it (the world rules check what they may change)
     * @param at     where it landed
     * @param radius the crater's radius, blocks
     * @param seed   picks the crater's ragged shape
     * @param then   run once the crater is finished (or at once, if no block may be changed here)
     * @return whether there was ground for a crater; if not, {@code then} is not run
     */
    public static boolean blow(ServerWorld world, ServerPlayerEntity owner, Vec3d at, float radius, long seed,
                               Runnable then) {
        BlockPos ground = Craters.ground(world, at);
        if (ground == null || at.y - (ground.getY() + 1.0) > MAX_DROP) {
            return false;
        }
        CraterShape shape = new CraterShape(radius, radius * DEPTH_SHARE, radius * CEILING_SHARE, SPLASH, seed);
        boolean allowed = BubbleTerrain.blocksAllowed(world);
        Craters.blast(world, owner, ground, shape, SoapCraters::soaped, () -> {
            // The ground is soaked first: its puddles would otherwise settle over (and replace) the pool.
            then.run();
            if (allowed) {
                int poured = pool(world, owner, ground, radius);
                BubbleGunMod.LOGGER.debug("Soap crater at {}: {} solution sources", ground.toShortString(), poured);
            }
        });
        return true;
    }

    /**
     * What a block lining the crater turns into: its soapy version, else (for other terrain such as netherrack or
     * terracotta) the ultimates' bubble blocks; plants, leaves and anything not a full block are blown away. A
     * {@link Craters.Lining}, also used by the expansion's ultimates for the ground they soak.
     */
    @Nullable
    public static BlockState soaped(ServerWorld world, BlockPos pos, BlockState state, double pick) {
        if (state.isIn(BlockTags.LEAVES) || !state.isFullCube(world, pos)) {
            return null;
        }
        BlockState soapy = SoapyBlocks.soapyFor(state);
        return soapy != null ? soapy : BubbleTerrain.soaked(world, pos, state, pick);
    }

    /**
     * Pours a little pool of soap solution into the bottom of the finished crater: into the lowest open cells of the
     * bowl that rest on solid ground, those nearest its centre first. Not in a dimension where water boils away.
     *
     * @return how many solution sources were poured
     */
    private static int pool(ServerWorld world, ServerPlayerEntity owner, BlockPos ground, float radius) {
        if (world.getDimension().ultrawarm()) {
            world.playSound(null, ground, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.6f, 1.4f);
            return 0;
        }
        int reach = Math.max(1, (int) Math.floor(radius) - 1);
        List<BlockPos> floor = new ArrayList<>();
        int lowest = Integer.MAX_VALUE;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx * dx + dz * dz > reach * reach) {
                    continue;
                }
                BlockPos cell = bottom(world, ground.add(dx, 0, dz));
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
        floor.sort(Comparator.comparingDouble(cell -> cell.getSquaredDistance(ground.getX(), cell.getY(),
                ground.getZ())));
        BlockState solution = ModFluids.SOAP_SOLUTION_BLOCK.getDefaultState();
        int poured = 0;
        for (BlockPos cell : floor) {
            if (poured >= MAX_POOL) {
                break;
            }
            if (world.canPlayerModifyAt(owner, cell)) {
                world.setBlockState(cell, solution, Block.NOTIFY_ALL);
                poured++;
            }
        }
        if (poured > 0) {
            world.playSound(null, floor.get(0), SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 0.7f, 0.8f);
        }
        return poured;
    }

    /**
     * The lowest open cell of a crater column that rests on a solid top face (a soap puddle counts as open), looking
     * down from just above the old surface; null if the column was not dug.
     */
    @Nullable
    private static BlockPos bottom(ServerWorld world, BlockPos surface) {
        BlockPos cell = surface;
        if (!open(world, cell)) {
            return null;
        }
        for (int down = 0; down < BOTTOM_SEARCH; down++) {
            BlockPos below = cell.down();
            if (!open(world, below)) {
                BlockState floor = world.getBlockState(below);
                return floor.isSideSolidFullSquare(world, below, Direction.UP) ? cell : null;
            }
            cell = below;
        }
        return null;
    }

    /** Whether a cell is empty but for, at most, a film of soap puddle. */
    private static boolean open(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.isAir() || state.isOf(ModBlocks.SOAP_PUDDLE);
    }
}
