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
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

/**
 * A film of soap solution stuck to the floor or to a wall.
 *
 * <p>{@link #SUPPORT} points from the puddle to the block holding it: {@code DOWN} for a puddle
 * on the floor, a horizontal direction for a splotch on a wall. Creatures touching it get soaped
 * for a short while, bubbles rise from it (drops run down a wall one), and it dries out by itself.
 * It has no outline, so it never gets in the way of aiming at or breaking the block behind it,
 * and any placed block simply replaces it.
 */
public class SoapPuddleBlock extends Block {

    public static final MapCodec<SoapPuddleBlock> CODEC = createCodec(SoapPuddleBlock::new);

    /** Side the puddle is stuck to: the floor or one of the four walls. */
    public static final DirectionProperty SUPPORT = DirectionProperty.of("support",
            Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);

    /** Scattered droplets instead of a mostly covered film: used at the edges, so a puddle fades out. */
    public static final BooleanProperty THIN = BooleanProperty.of("thin");

    /** Shortest time, in ticks, before a puddle dries out: ten seconds. */
    public static final int MIN_LIFETIME_TICKS = 200;
    /** Extra random time on top of {@link #MIN_LIFETIME_TICKS}, so a puddle dries out unevenly. */
    public static final int LIFETIME_JITTER_TICKS = 100;

    /** Soaking from a puddle is short: it only lasts while you touch it and a little after. */
    private static final int SOAK_TICKS = 40;
    /** The soaking is refreshed once less than this is left, so it is not re-sent every tick. */
    private static final int SOAK_REFRESH_BELOW_TICKS = SOAK_TICKS / 2;

    /** Chance per display tick that a bubble rises from a floor puddle. */
    private static final float BUBBLE_CHANCE = 0.35f;
    /** Chance per display tick of a tiny pop on the surface. */
    private static final float POP_CHANCE = 0.08f;
    /** Chance per display tick that a drop runs off a wall splotch. */
    private static final float DRIP_CHANCE = 0.2f;
    /** Distance from the block centre to the film, slightly less than half a block. */
    private static final double FILM_OFFSET = 0.45;
    private static final double BUBBLE_RISE_SPEED = 0.02;
    private static final double BUBBLE_DRIFT = 0.01;
    private static final int DRY_OUT_PARTICLES = 3;

    public SoapPuddleBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(SUPPORT, Direction.DOWN).with(THIN, false));
    }

    /**
     * The state of a puddle held by the block on the given side.
     *
     * @param support {@code DOWN} or a horizontal direction
     * @throws IllegalArgumentException for {@code UP}: puddles never hang from a ceiling
     */
    public BlockState stateFor(Direction support) {
        return stateFor(support, false);
    }

    /**
     * The state of a puddle held by the block on the given side, solid or {@linkplain #THIN thin}.
     *
     * @param support {@code DOWN} or a horizontal direction
     * @throws IllegalArgumentException for {@code UP}: puddles never hang from a ceiling
     */
    public BlockState stateFor(Direction support, boolean thin) {
        if (!SUPPORT.getValues().contains(support)) {
            throw new IllegalArgumentException("a soap puddle cannot be supported from " + support);
        }
        return getDefaultState().with(SUPPORT, support).with(THIN, thin);
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(SUPPORT, THIN);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.empty();
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        Direction support = state.get(SUPPORT);
        BlockPos holder = pos.offset(support);
        return world.getBlockState(holder).isSideSolidFullSquare(world, holder, support.getOpposite());
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                   WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        // A puddle cannot hang in the air: it vanishes as soon as the block holding it is gone.
        if (direction == state.get(SUPPORT) && !state.canPlaceAt(world, pos)) {
            return Blocks.AIR.getDefaultState();
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }

    @Override
    protected BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(SUPPORT, rotation.rotate(state.get(SUPPORT)));
    }

    @Override
    protected BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(SUPPORT)));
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
        Vec3d film = filmCenter(state, pos);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, film.x, film.y, film.z,
                DRY_OUT_PARTICLES, 0.3, 0.1, 0.3, BUBBLE_RISE_SPEED);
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
        Direction support = state.get(SUPPORT);
        Vec3d film = filmCenter(state, pos);
        // A random point on the film: spread along the two axes the film lies in.
        double x = film.x + (support.getAxis() == Direction.Axis.X ? 0.0 : random.nextDouble() - 0.5);
        double y = film.y + (support == Direction.DOWN ? 0.0 : random.nextDouble() - 0.5);
        double z = film.z + (support.getAxis() == Direction.Axis.Z ? 0.0 : random.nextDouble() - 0.5);

        if (support == Direction.DOWN) {
            if (random.nextFloat() < BUBBLE_CHANCE) {
                world.addParticle(ModParticles.SOAP_BUBBLE, x, y, z,
                        random.nextGaussian() * BUBBLE_DRIFT,
                        BUBBLE_RISE_SPEED + random.nextDouble() * BUBBLE_RISE_SPEED,
                        random.nextGaussian() * BUBBLE_DRIFT);
            }
        } else if (random.nextFloat() < DRIP_CHANCE) {
            world.addParticle(ParticleTypes.DRIPPING_WATER, x, y, z, 0.0, 0.0, 0.0);
        }
        if (random.nextFloat() < POP_CHANCE) {
            world.addParticle(ParticleTypes.BUBBLE_POP, x, y, z, 0.0, 0.0, 0.0);
        }
    }

    /** Middle of the film: just off the floor, or just off the wall the puddle is stuck to. */
    private static Vec3d filmCenter(BlockState state, BlockPos pos) {
        Direction support = state.get(SUPPORT);
        return Vec3d.ofCenter(pos).add(
                support.getOffsetX() * FILM_OFFSET,
                support.getOffsetY() * FILM_OFFSET,
                support.getOffsetZ() * FILM_OFFSET);
    }
}
