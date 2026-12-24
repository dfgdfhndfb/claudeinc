package com.example.bubblegun.fluid;

import net.minecraft.block.BlockState;
import net.minecraft.block.FluidBlock;
import net.minecraft.entity.Entity;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Soap solution in the world. Its bubbles buoy up whatever is in it: swimmers rise a little on their own and come up
 * easily, dropped things float up; whoever sneaks sinks as usual.
 */
public class SoapSolutionBlock extends FluidBlock {

    /** Upward speed added each tick per block of solution an entity is in, blocks per tick. */
    private static final double LIFT = 0.012;
    /** The buoyancy never pushes anything up faster than this, blocks per tick. */
    private static final double MAX_RISE = 0.09;

    public SoapSolutionBlock(FlowableFluid fluid, Settings settings) {
        super(fluid, settings);
    }

    @Override
    protected void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
        super.onEntityCollision(state, world, pos, entity);
        if (entity.isSneaking() || entity.isSpectator() || entity.hasNoGravity()) {
            return;
        }
        double surface = pos.getY() + world.getFluidState(pos).getHeight(world, pos);
        if (entity.getY() >= surface) {
            return;
        }
        Vec3d velocity = entity.getVelocity();
        if (velocity.y < MAX_RISE) {
            entity.setVelocity(velocity.x, Math.min(MAX_RISE, velocity.y + LIFT), velocity.z);
        }
    }
}
