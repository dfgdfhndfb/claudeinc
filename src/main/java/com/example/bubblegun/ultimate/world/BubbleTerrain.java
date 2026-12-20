package com.example.bubblegun.ultimate.world;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.ultimate.UltimateConfig;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameRules;
import org.jetbrains.annotations.Nullable;

/**
 * The rules for what the ultimates may do to blocks, and what a block turns into. Every change goes through
 * {@link #mayChange}: the config's switch and the mobGriefing rule, no block entities, nothing unbreakable or
 * harder than the config allows, nothing in {@code bubblegun:ultimate_immune}, no liquids, only natural terrain
 * ({@code bubblegun:ultimate_terrain}) unless the config allows more, nothing the caster could not change
 * themselves (spawn protection, the world border) and nothing another mod refuses through Fabric's block break
 * event (claims and protected regions).
 */
public final class BubbleTerrain {

    /** Blocks the ultimates never change. */
    public static final TagKey<Block> IMMUNE = TagKey.of(RegistryKeys.BLOCK,
            Identifier.of(BubbleGunMod.MOD_ID, "ultimate_immune"));
    /** Natural terrain: the only blocks the ultimates change unless the config allows every block. */
    public static final TagKey<Block> TERRAIN = TagKey.of(RegistryKeys.BLOCK,
            Identifier.of(BubbleGunMod.MOD_ID, "ultimate_terrain"));

    /** Share of turned stone that becomes glowing rainbow foam instead. */
    private static final double STONE_RAINBOW = 0.07;
    /** Shares of turned soil that become rainbow foam and wet soap instead. */
    private static final double SOIL_RAINBOW = 0.09;
    private static final double SOIL_WET = 0.17;

    private BubbleTerrain() {
    }

    /** Whether the ultimates may change blocks in this world at all right now. */
    public static boolean blocksAllowed(ServerWorld world) {
        UltimateConfig.World rules = UltimateConfig.get().world;
        if (!rules.changeBlocks) {
            return false;
        }
        return !rules.respectMobGriefing || world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING);
    }

    /**
     * Whether an ultimate of {@code caster} may break or turn the block at {@code pos}.
     *
     * @param caster whoever cast it; null (they left) means no changes
     */
    public static boolean mayChange(ServerWorld world, @Nullable ServerPlayerEntity caster, BlockPos pos,
                                    BlockState state) {
        if (caster == null || caster.isRemoved() || state.isAir() || !world.isInBuildLimit(pos)) {
            return false;
        }
        if (state.hasBlockEntity() || !state.getFluidState().isEmpty() || state.isIn(IMMUNE)
                || state.isOf(ModBlocks.SOAP_PUDDLE)) {
            return false;
        }
        UltimateConfig.World rules = UltimateConfig.get().world;
        float hardness = state.getHardness(world, pos);
        if (hardness < 0.0f || hardness > rules.maxHardness) {
            return false;
        }
        if (!rules.affectAllBlocks && !state.isIn(TERRAIN)) {
            return false;
        }
        if (!world.canPlayerModifyAt(caster, pos)) {
            return false;
        }
        return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, caster, pos, state, null);
    }

    /**
     * What a block turns into when a blast soaks it, or null if it is too flimsy to turn and is blown away
     * instead (plants, leaves, snow layers, anything not a full block).
     *
     * @param pick a number from 0 to 1 that picks between the variants, the same for the same cell
     */
    @Nullable
    public static BlockState soaked(ServerWorld world, BlockPos pos, BlockState state, double pick) {
        if (ModBlocks.BUBBLE_TERRAIN.contains(state.getBlock())) {
            return state;
        }
        if (!state.isFullCube(world, pos)) {
            return null;
        }
        if (state.isIn(BlockTags.LEAVES)) {
            return null;
        }
        if (state.isIn(BlockTags.DIRT) || state.isIn(BlockTags.SAND) || state.isOf(Blocks.GRAVEL)
                || state.isOf(Blocks.CLAY) || state.isOf(Blocks.SNOW_BLOCK) || state.isOf(Blocks.MUD)
                || state.isOf(Blocks.SOUL_SAND) || state.isOf(Blocks.SOUL_SOIL) || state.isOf(Blocks.MOSS_BLOCK)) {
            if (pick < SOIL_RAINBOW) {
                return ModBlocks.RAINBOW_FOAM.getDefaultState();
            }
            if (pick < SOIL_WET) {
                return ModBlocks.WET_SOAP.getDefaultState();
            }
            return ModBlocks.FOAMY_GROUND.getDefaultState();
        }
        if (pick < STONE_RAINBOW) {
            return ModBlocks.RAINBOW_FOAM.getDefaultState();
        }
        return ModBlocks.BUBBLE_STONE.getDefaultState();
    }
}
