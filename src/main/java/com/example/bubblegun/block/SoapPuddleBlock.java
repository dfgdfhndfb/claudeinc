package com.example.bubblegun.block;

import com.example.bubblegun.ModEffects;
import com.example.bubblegun.ModParticles;
import com.mojang.serialization.MapCodec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

/**
 * A puddle of soap solution lying on top of a solid block.
 *
 * <p>Creatures standing in it get soaped for a short while, bubbles keep rising from it,
 * and it dries out by itself after a random time. It has no outline, so it never gets in the way
 * of aiming at or breaking the block underneath, and any placed block simply replaces it.
 */
public class SoapPuddleBlock extends Block {

    public static final MapCodec<SoapPuddleBlock> CODEC = createCodec(SoapPuddleBlock::new);

    /** Shortest time, in ticks, before a puddle dries out: ten seconds. */
    public static final int MIN_LIFETIME_TICKS = 200;
    /** Extra random time on top of {@link #MIN_LIFETIME_TICKS}, so a puddle dries out unevenly. */
    public static final int LIFETIME_JITTER_TICKS = 100;

    /** Soaking from a puddle is short: it only lasts while you stand in it and a little after. */
    private static final int SOAK_TICKS = 40;
    /** The soaking is refreshed once less than this is left, so it is not re-sent every tick. */
    private static final int SOAK_REFRESH_BELOW_TICKS = SOAK_TICKS / 2;

    /** Chance per display tick that a bubble rises from the puddle. */
    private static final float BUBBLE_CHANCE = 0.35f;
    /** Chance per display tick of a tiny pop on the surface. */
    private static final float POP_CHANCE = 0.08f;
    private static final double SURFACE_HEIGHT = 0.05;
    private static final double BUBBLE_RISE_SPEED = 0.02;
    private static final double BUBBLE_DRIFT = 0.01;
    private static final int DRY_OUT_PARTICLES = 3;

    public SoapPuddleBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.empty();
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        BlockPos below = pos.down();
        return world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                   WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        // A puddle cannot hang in the air: it vanishes as soon as the block below is gone.
        if (direction == Direction.DOWN && !state.canPlaceAt(world, pos)) {
            return Blocks.AIR.getDefaultState();
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }

    @Override
    protected void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        if (!oldState.isOf(this)) {
            int lifetime = MIN_LIFETIME_TICKS + world.getRandom().nextInt(LIFETIME_JITTER_TICKS + 1);
            world.scheduleBlockTick(pos, this, lifetime);
        }
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        world.removeBlock(pos, false);
        world.spawnParticles(ModParticles.SOAP_BUBBLE,
                pos.getX() + 0.5, pos.getY() + SURFACE_HEIGHT, pos.getZ() + 0.5,
                DRY_OUT_PARTICLES, 0.3, 0.0, 0.3, BUBBLE_RISE_SPEED);
    }

    @Override
    protected void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
        if (world.isClient() || !(entity instanceof LivingEntity living)) {
            return;
        }
        StatusEffectInstance current = living.getStatusEffect(ModEffects.SOAKED);
        if (current == null || current.getDuration() < SOAK_REFRESH_BELOW_TICKS) {
            living.addStatusEffect(new StatusEffectInstance(ModEffects.SOAKED, SOAK_TICKS, 0, false, true, true));
        }
        living.extinguish();
    }

    @Override
    @Environment(EnvType.CLIENT)
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        double x = pos.getX() + random.nextDouble();
        double y = pos.getY() + SURFACE_HEIGHT;
        double z = pos.getZ() + random.nextDouble();

        if (random.nextFloat() < BUBBLE_CHANCE) {
            world.addParticle(ModParticles.SOAP_BUBBLE, x, y, z,
                    random.nextGaussian() * BUBBLE_DRIFT,
                    BUBBLE_RISE_SPEED + random.nextDouble() * BUBBLE_RISE_SPEED,
                    random.nextGaussian() * BUBBLE_DRIFT);
        }
        if (random.nextFloat() < POP_CHANCE) {
            world.addParticle(ParticleTypes.BUBBLE_POP, x, y, z, 0.0, 0.0, 0.0);
        }
    }
}
