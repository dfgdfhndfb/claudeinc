package com.example.bubblegun.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/**
 * See-through soap left by the ultimates: set film (the rainbow-sheened shell of a burst giant bubble, left as
 * shards and linings) and wet soap. Drawn like glass: faces between two blocks of the same kind are hidden, so a
 * patch of it reads as one sheet, light passes through, and the camera is not pushed in front of it.
 */
public class HardenedBubbleBlock extends Block {

    public static final MapCodec<HardenedBubbleBlock> CODEC = createCodec(HardenedBubbleBlock::new);

    public HardenedBubbleBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    protected boolean isSideInvisible(BlockState state, BlockState neighbour, Direction direction) {
        return neighbour.isOf(this) || super.isSideInvisible(state, neighbour, direction);
    }

    @Override
    protected VoxelShape getCameraCollisionShape(BlockState state, BlockView world, BlockPos pos,
                                                 ShapeContext context) {
        return VoxelShapes.empty();
    }

    @Override
    protected float getAmbientOcclusionLightLevel(BlockState state, BlockView world, BlockPos pos) {
        return 1.0f;
    }

    @Override
    protected boolean isTransparent(BlockState state, BlockView world, BlockPos pos) {
        return true;
    }
}
