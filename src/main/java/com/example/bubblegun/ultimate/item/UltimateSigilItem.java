package com.example.bubblegun.ultimate.item;

import com.example.bubblegun.ultimate.Ultimates;
import com.example.bubblegun.ultimate.core.UltimateKind;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * The sigil of one of the expansion's late-game ultimates. Breaking it (using it) unseals that ultimate for good
 * and makes it the player's choice; a sigil of an ultimate already unsealed only switches to it and is kept.
 */
public class UltimateSigilItem extends Item {

    private final UltimateKind kind;

    public UltimateSigilItem(UltimateKind kind, Settings settings) {
        super(settings);
        if (!kind.expansion()) {
            throw new IllegalArgumentException(kind.id() + " needs no sigil");
        }
        this.kind = kind;
    }

    /** The ultimate it unseals. */
    public UltimateKind kind() {
        return kind;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(user instanceof ServerPlayerEntity player) || !(world instanceof ServerWorld server)) {
            return TypedActionResult.success(stack, true);
        }
        boolean wasSealed = Ultimates.unseal(player, kind);
        if (wasSealed) {
            server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_BEACON_ACTIVATE,
                    SoundCategory.PLAYERS, 1.0f, 1.4f);
            server.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.PLAYERS, 0.8f, 0.8f);
            if (!player.getAbilities().creativeMode) {
                stack.decrement(1);
            }
        }
        return TypedActionResult.success(stack, false);
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return true;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("ultimate.bubblegun." + kind.id() + ".name").formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("item.bubblegun.ultimate_sigil.tooltip").formatted(Formatting.GRAY));
    }
}
