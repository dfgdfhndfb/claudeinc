package com.example.bubblegun.fluid;

import com.example.bubblegun.visual.BubbleParticles;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Soap solution: water thick with soap, full of bubbles that rise through it and pop at the surface. It flows like
 * water but not as far, never makes new sources of itself, and counts as water ({@code minecraft:water}) for
 * swimming, putting out fire and the like. Bubbles buoy up whatever is in it ({@link SoapSolutionBlock}).
 */
public abstract class SoapSolutionFluid extends FlowableFluid {

    /** How far it runs from a source on flat ground, blocks (water: 4, that is 7 cells). */
    private static final int FLOW_DISTANCE = 3;
    /** Ticks between flow steps (water: 5); soapy water is a little thicker. */
    private static final int TICK_RATE = 7;
    private static final float BLAST_RESISTANCE = 100.0f;
    /** One display tick in this many lets a bubble rise through the surface. */
    private static final int SURFACE_BUBBLE_EVERY = 2;
    /** One display tick in this many sends a big rainbow bubble floating off the surface. */
    private static final int BIG_BUBBLE_EVERY = 24;
    /** One display tick in this many plays the soft fizz of popping bubbles. */
    private static final int FIZZ_EVERY = 90;

    @Override
    public Fluid getFlowing() {
        return ModFluids.FLOWING_SOAP_SOLUTION;
    }

    @Override
    public Fluid getStill() {
        return ModFluids.SOAP_SOLUTION;
    }

    @Override
    public Item getBucketItem() {
        return ModFluids.SOAP_SOLUTION_BUCKET;
    }

    @Override
    public boolean matchesType(Fluid fluid) {
        return fluid == getStill() || fluid == getFlowing();
    }

    @Override
    protected boolean isInfinite(World world) {
        return false;
    }

    @Override
    protected void beforeBreakingBlock(WorldAccess world, BlockPos pos, BlockState state) {
        BlockEntity blockEntity = state.hasBlockEntity() ? world.getBlockEntity(pos) : null;
        Block.dropStacks(state, world, pos, blockEntity);
    }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockView world, BlockPos pos, Fluid fluid,
                                        Direction direction) {
        return direction == Direction.DOWN && !matchesType(fluid);
    }

    @Override
    protected int getMaxFlowDistance(WorldView world) {
        return FLOW_DISTANCE;
    }

    @Override
    protected int getLevelDecreasePerBlock(WorldView world) {
        return 1;
    }

    @Override
    public int getTickRate(WorldView world) {
        return TICK_RATE;
    }

    @Override
    protected float getBlastResistance() {
        return BLAST_RESISTANCE;
    }

    @Override
    protected BlockState toBlockState(FluidState state) {
        return ModFluids.SOAP_SOLUTION_BLOCK.getDefaultState().with(Properties.LEVEL_15, getBlockStateLevel(state));
    }

    @Override
    public Optional<SoundEvent> getBucketFillSound() {
        return Optional.of(SoundEvents.ITEM_BUCKET_FILL);
    }

    @Nullable
    @Override
    protected ParticleEffect getParticle() {
        return BubbleParticles.SOAP_DROPLET;
    }

    /** Bubbles rising through the surface, now and then a big one floating off, and a soft fizz. */
    @Override
    protected void randomDisplayTick(World world, BlockPos pos, FluidState state, Random random) {
        if (!world.getFluidState(pos.up()).isEmpty()) {
            return;
        }
        double surface = pos.getY() + state.getHeight(world, pos);
        if (random.nextInt(SURFACE_BUBBLE_EVERY) == 0) {
            world.addParticle(BubbleParticles.TINY_BUBBLE, pos.getX() + random.nextDouble(), surface - 0.15,
                    pos.getZ() + random.nextDouble(), 0.0, 0.03 + random.nextDouble() * 0.02, 0.0);
        }
        if (state.isStill() && random.nextInt(BIG_BUBBLE_EVERY) == 0) {
            world.addParticle(BubbleParticles.IRIDESCENT_BUBBLE, pos.getX() + 0.2 + random.nextDouble() * 0.6,
                    surface + 0.05, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0.0, 0.02, 0.0);
        }
        if (!state.isStill() && random.nextInt(SURFACE_BUBBLE_EVERY * 2) == 0) {
            world.addParticle(BubbleParticles.FOAM_PUFF, pos.getX() + random.nextDouble(), surface,
                    pos.getZ() + random.nextDouble(), 0.0, 0.005, 0.0);
        }
        if (random.nextInt(FIZZ_EVERY) == 0) {
            world.playSound(pos.getX() + 0.5, surface, pos.getZ() + 0.5, SoundEvents.BLOCK_BUBBLE_COLUMN_BUBBLE_POP,
                    SoundCategory.BLOCKS, 0.25f + random.nextFloat() * 0.15f, 0.9f + random.nextFloat() * 0.4f,
                    false);
        }
    }

    /** Soap solution still in a pool: a full source. */
    public static class Still extends SoapSolutionFluid {

        @Override
        public int getLevel(FluidState state) {
            return 8;
        }

        @Override
        public boolean isStill(FluidState state) {
            return true;
        }
    }

    /** Soap solution running out of a pool, shallower the farther it gets. */
    public static class Flowing extends SoapSolutionFluid {

        @Override
        protected void appendProperties(StateManager.Builder<Fluid, FluidState> builder) {
            super.appendProperties(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getLevel(FluidState state) {
            return state.get(LEVEL);
        }

        @Override
        public boolean isStill(FluidState state) {
            return false;
        }
    }
}
