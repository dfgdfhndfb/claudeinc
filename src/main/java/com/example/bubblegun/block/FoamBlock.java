package com.example.bubblegun.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Ground soaked through with set bubble foam, left where an ultimate's blast landed: soft underfoot, so a fall onto
 * it hurts only a fifth as much (like a hay bale).
 */
public class FoamBlock extends Block {

    public static final MapCodec<FoamBlock> CODEC = createCodec(FoamBlock::new);
    /** Share of fall damage taken when landing on foam. */
    private static final float FALL_DAMAGE_SHARE = 0.2f;

    public FoamBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    public void onLandedUpon(World world, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        entity.handleFallDamage(fallDistance, FALL_DAMAGE_SHARE, world.getDamageSources().fall());
    }
}
