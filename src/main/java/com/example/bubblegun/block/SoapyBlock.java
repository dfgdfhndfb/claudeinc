package com.example.bubblegun.block;

import com.example.bubblegun.visual.BubbleParticles;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/**
 * A natural block soaked through with soap: the same block underneath a wet film with bubbles caught in it, as
 * slippery as its glaze is thick. Now and then a bubble works its way out of the top and floats off.
 */
public class SoapyBlock extends Block {

    public static final MapCodec<SoapyBlock> CODEC = createCodec(SoapyBlock::new);
    /** One random display tick in this many lets a bubble out (they come often, so keep it rare). */
    private static final int BUBBLE_EVERY = 6;
    /** One bubble in this many is a big rainbow one rather than a tiny clear one. */
    private static final int BIG_BUBBLE_EVERY = 9;

    public SoapyBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (random.nextInt(BUBBLE_EVERY) != 0) {
            return;
        }
        BlockPos above = pos.up();
        BlockState over = world.getBlockState(above);
        if (over.isSideSolidFullSquare(world, above, Direction.DOWN)) {
            return;
        }
        double x = pos.getX() + 0.15 + random.nextDouble() * 0.7;
        double z = pos.getZ() + 0.15 + random.nextDouble() * 0.7;
        double y = pos.getY() + 1.02;
        boolean big = random.nextInt(BIG_BUBBLE_EVERY) == 0;
        world.addParticle(big ? BubbleParticles.IRIDESCENT_BUBBLE : BubbleParticles.TINY_BUBBLE, x, y, z,
                (random.nextDouble() - 0.5) * 0.01, 0.015 + random.nextDouble() * 0.02,
                (random.nextDouble() - 0.5) * 0.01);
    }
}
