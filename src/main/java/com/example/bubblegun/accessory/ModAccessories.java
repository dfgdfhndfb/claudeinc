package com.example.bubblegun.accessory;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.component.ComponentType;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.Identifier;

/**
 * Registry of the accessory system: the accessory bag, its window and the accessory rarity component.
 */
public final class ModAccessories {

    /** Rarity of an accessory, shown by its frame in the bag; see {@link AccessoryRarity#of}. */
    public static final ComponentType<AccessoryRarity> ACCESSORY_RARITY = Registry.register(
            Registries.DATA_COMPONENT_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "accessory_rarity"),
            ComponentType.<AccessoryRarity>builder()
                    .codec(AccessoryRarity.CODEC)
                    .packetCodec(AccessoryRarity.PACKET_CODEC)
                    .build());

    public static final Item ACCESSORY_BAG = Registry.register(Registries.ITEM,
            Identifier.of(BubbleGunMod.MOD_ID, "accessory_bag"), new AccessoryBagItem(new Item.Settings()));

    public static final ScreenHandlerType<AccessoryBagScreenHandler> ACCESSORY_BAG_SCREEN = Registry.register(
            Registries.SCREEN_HANDLER, Identifier.of(BubbleGunMod.MOD_ID, "accessory_bag"),
            new ScreenHandlerType<>(AccessoryBagScreenHandler::new, FeatureFlags.VANILLA_FEATURES));

    private ModAccessories() {
    }

    /** Registers everything above (via class loading) and starts applying accessory effects. */
    public static void initialize() {
        AccessoryEffects.initialize();
        BubbleGunMod.LOGGER.debug("Registered the accessory bag");
    }
}
