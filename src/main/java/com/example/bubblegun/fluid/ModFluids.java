package com.example.bubblegun.fluid;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.visual.BubbleParticles;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.DispenserBlock;
import net.minecraft.block.dispenser.ItemDispenserBehavior;
import net.minecraft.block.MapColor;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.BucketItem;
import net.minecraft.item.FluidModificationItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPointer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * The soap solution: its still and flowing fluid, its block and its bucket. Besides the pools that gather in the
 * Divine Tidebreaker's craters, a soap blob thrown into still water ({@link #dissolveSoap}) turns a patch of it into
 * solution.
 */
public final class ModFluids {

    private static final String ID = "soap_solution";
    /** How many water sources one soap blob turns into solution, at most. */
    private static final int SOURCES_PER_BLOB = 9;
    /** How far from the spot the soap reaches through connected water, blocks. */
    private static final int DISSOLVE_REACH = 2;
    /** How far a player can drop a soap blob into water, blocks. */
    private static final double DISSOLVE_RANGE = 5.0;

    public static final FlowableFluid SOAP_SOLUTION = Registry.register(Registries.FLUID,
            Identifier.of(BubbleGunMod.MOD_ID, ID), new SoapSolutionFluid.Still());
    public static final FlowableFluid FLOWING_SOAP_SOLUTION = Registry.register(Registries.FLUID,
            Identifier.of(BubbleGunMod.MOD_ID, "flowing_" + ID), new SoapSolutionFluid.Flowing());

    public static final Block SOAP_SOLUTION_BLOCK = Registry.register(Registries.BLOCK,
            Identifier.of(BubbleGunMod.MOD_ID, ID),
            new SoapSolutionBlock(SOAP_SOLUTION, AbstractBlock.Settings.copy(Blocks.WATER).mapColor(MapColor.CYAN)));

    public static final Item SOAP_SOLUTION_BUCKET = Registry.register(Registries.ITEM,
            Identifier.of(BubbleGunMod.MOD_ID, ID + "_bucket"),
            new BucketItem(SOAP_SOLUTION, new Item.Settings().recipeRemainder(Items.BUCKET).maxCount(1)));

    private ModFluids() {
    }

    /** Registers the fluid, its block and bucket, and soap blobs dissolving in water. Call after the items. */
    public static void initialize() {
        UseItemCallback.EVENT.register(ModFluids::dissolveSoap);
        DispenserBlock.registerBehavior(SOAP_SOLUTION_BUCKET, new BucketDispenserBehavior());
        BubbleGunMod.LOGGER.debug("Registered fluid {}", ID);
    }

    /**
     * A player using a soap blob on still water drops it in: the water source they look at and the connected sources
     * round it (up to {@link #SOURCES_PER_BLOB}, at most {@link #DISSOLVE_REACH} blocks away) turn into soap
     * solution, and the blob is used up.
     */
    private static TypedActionResult<ItemStack> dissolveSoap(PlayerEntity player, World world, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (!stack.isOf(ModItems.SOAP_BLOB) || player.isSpectator()) {
            return TypedActionResult.pass(stack);
        }
        HitResult hit = player.raycast(DISSOLVE_RANGE, 0.0f, true);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return TypedActionResult.pass(stack);
        }
        BlockPos start = blockHit.getBlockPos();
        if (!isWaterSource(world, start) || !world.canPlayerModifyAt(player, start)) {
            return TypedActionResult.pass(stack);
        }
        if (world instanceof ServerWorld server) {
            int turned = dissolve(server, player, start);
            server.playSound(null, start, SoundEvents.ENTITY_GENERIC_SPLASH, SoundCategory.BLOCKS, 0.6f, 1.3f);
            server.playSound(null, start, SoundEvents.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundCategory.BLOCKS,
                    0.8f, 1.2f);
            server.spawnParticles(BubbleParticles.IRIDESCENT_BUBBLE, start.getX() + 0.5, start.getY() + 1.0,
                    start.getZ() + 0.5, 6 + turned, 0.8, 0.2, 0.8, 0.02);
            if (!player.getAbilities().creativeMode) {
                stack.decrement(1);
            }
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    /** Turns the source at {@code start} and connected ones round it into solution; returns how many turned. */
    private static int dissolve(ServerWorld world, PlayerEntity player, BlockPos start) {
        Deque<BlockPos> open = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        open.add(start);
        seen.add(start);
        int turned = 0;
        while (!open.isEmpty() && turned < SOURCES_PER_BLOB) {
            BlockPos pos = open.poll();
            if (!isWaterSource(world, pos) || !world.canPlayerModifyAt(player, pos)) {
                continue;
            }
            world.setBlockState(pos, SOAP_SOLUTION_BLOCK.getDefaultState(), Block.NOTIFY_ALL);
            turned++;
            for (BlockPos next : new BlockPos[] {pos.north(), pos.south(), pos.east(), pos.west(), pos.down()}) {
                if (next.getManhattanDistance(start) <= DISSOLVE_REACH && seen.add(next)) {
                    open.add(next);
                }
            }
        }
        return turned;
    }

    /** A dispenser pours a bucket of solution out in front of it, like a water bucket, and keeps the bucket. */
    private static final class BucketDispenserBehavior extends ItemDispenserBehavior {

        private final ItemDispenserBehavior fallback = new ItemDispenserBehavior();

        @Override
        protected ItemStack dispenseSilently(BlockPointer pointer, ItemStack stack) {
            if (!(stack.getItem() instanceof FluidModificationItem bucket)) {
                return fallback.dispense(pointer, stack);
            }
            BlockPos target = pointer.pos().offset(pointer.state().get(DispenserBlock.FACING));
            World world = pointer.world();
            if (bucket.placeFluid(null, world, target, null)) {
                bucket.onEmptied(null, world, stack, target);
                return decrementStackWithRemainder(pointer, stack, new ItemStack(Items.BUCKET));
            }
            return fallback.dispense(pointer, stack);
        }
    }

    /** Whether a cell is a plain water source block (not waterlogged: that water belongs to another block). */
    private static boolean isWaterSource(World world, BlockPos pos) {
        return world.getBlockState(pos).isOf(Blocks.WATER) && world.getFluidState(pos).isOf(Fluids.WATER)
                && world.getFluidState(pos).isStill();
    }
}
