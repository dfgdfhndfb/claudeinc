package com.example.bubblegun.client.accessory;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.accessory.AccessoryBagItem;
import com.example.bubblegun.accessory.ModAccessories;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.util.Identifier;

/**
 * Client side of the accessory bag: its window and the {@code bubblegun:fill} model predicate that swells the
 * bag icon as accessories go in.
 */
@Environment(EnvType.CLIENT)
public final class AccessoryBagClient {

    /** Fill stage of the bag as 0..1 in steps of {@code 1 / FILL_STAGES}. */
    public static final Identifier FILL = Identifier.of(BubbleGunMod.MOD_ID, "fill");

    private AccessoryBagClient() {
    }

    /** Registers the window and the predicate. Call once from the client entrypoint. */
    public static void register() {
        HandledScreens.register(ModAccessories.ACCESSORY_BAG_SCREEN, AccessoryBagScreen::new);
        ModelPredicateProviderRegistry.register(ModAccessories.ACCESSORY_BAG, FILL,
                (stack, world, entity, seed) ->
                        AccessoryBagItem.fillStage(stack) / (float) AccessoryBagItem.FILL_STAGES);
    }
}
