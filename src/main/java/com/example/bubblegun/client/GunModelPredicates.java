package com.example.bubblegun.client;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.item.BubbleGunItem;
import com.example.bubblegun.item.FireMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/**
 * Item predicates that switch the 3D model of the gun (see {@code tools/generate_gun_models.py}):
 * the soap level in the tank drops as the gun wears out, the big bubble mode shows a wide ring,
 * and the soap sloshes in the tank while the gun is moved (see {@link GunSway}).
 */
@Environment(EnvType.CLIENT)
public final class GunModelPredicates {

    /** Wear of the gun from 0 (new) to 1 (about to break); the tank empties with it. */
    public static final Identifier USED = Identifier.of(BubbleGunMod.MOD_ID, "used");
    /** 1 in the big bubble mode, 0 otherwise. */
    public static final Identifier BIG_NOZZLE = Identifier.of(BubbleGunMod.MOD_ID, "big_nozzle");
    /** Lean of the soap from 0 (thrown left) over 0.5 (level) to 1 (thrown right). */
    public static final Identifier SLOSH = Identifier.of(BubbleGunMod.MOD_ID, "slosh");

    private GunModelPredicates() {
    }

    /** Registers the predicates. Call once from the client entrypoint. */
    public static void register() {
        ModelPredicateProviderRegistry.register(ModItems.BUBBLE_GUN, USED,
                (stack, world, entity, seed) -> wear(stack));
        ModelPredicateProviderRegistry.register(ModItems.BUBBLE_GUN, BIG_NOZZLE,
                (stack, world, entity, seed) -> BubbleGunItem.getMode(stack) == FireMode.BIG_BUBBLE ? 1.0f : 0.0f);
        ModelPredicateProviderRegistry.register(ModItems.BUBBLE_GUN, SLOSH,
                (stack, world, entity, seed) -> GunSway.sloshPredicate(entity));
    }

    private static float wear(ItemStack stack) {
        int maxDamage = stack.getMaxDamage();
        if (maxDamage <= 0) {
            return 0.0f;
        }
        return Math.min(1.0f, (float) stack.getDamage() / maxDamage);
    }
}
