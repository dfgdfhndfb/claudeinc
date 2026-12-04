package com.example.bubblegun.accessory;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.component.ComponentType;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.List;

/**
 * Registry of the accessory system: the accessory bag, its window, the accessory rarity component and the
 * bubble amulets.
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

    /** Bubble blower: bigger bubbles. */
    public static final Item AMULET_OF_GROWTH = registerAmulet("amulet_of_growth", AccessoryRarity.EPIC,
            Rarity.EPIC, ModAttributes.BUBBLE_SIZE, 0.5, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    /** Bubble blower: bubbles float twice as long. */
    public static final Item AMULET_OF_ENDURANCE = registerAmulet("amulet_of_endurance", AccessoryRarity.RARE,
            Rarity.RARE, ModAttributes.BUBBLE_LIFETIME, 1.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    /** Bubble blower: brighter colours, more sparkle. */
    public static final Item RAINBOW_AMULET = registerAmulet("rainbow_amulet", AccessoryRarity.MYTHIC,
            Rarity.EPIC, ModAttributes.BUBBLE_SHIMMER, 1.0, EntityAttributeModifier.Operation.ADD_VALUE);
    /** Bubble blower: bubbles follow the crosshair. */
    public static final Item WIND_AMULET = registerAmulet("wind_amulet", AccessoryRarity.LEGENDARY,
            Rarity.EPIC, ModAttributes.BUBBLE_STEERING, 1.0, EntityAttributeModifier.Operation.ADD_VALUE);

    private ModAccessories() {
    }

    private static Item registerAmulet(String name, AccessoryRarity accessoryRarity, Rarity rarity,
                                       RegistryEntry<EntityAttribute> attribute, double value,
                                       EntityAttributeModifier.Operation operation) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, name);
        EntityAttributeModifier modifier = new EntityAttributeModifier(
                Identifier.of(BubbleGunMod.MOD_ID, "amulet/" + name), value, operation);
        // The body slot is never filled on players, so vanilla never applies it; the bag does.
        AttributeModifiersComponent modifiers = AttributeModifiersComponent.builder()
                .add(attribute, modifier, AttributeModifierSlot.BODY)
                .build()
                .withShowInTooltip(false);
        Item amulet = new BubbleAmuletItem(new Item.Settings()
                .rarity(rarity)
                .component(DataComponentTypes.ATTRIBUTE_MODIFIERS, modifiers)
                .component(ACCESSORY_RARITY, accessoryRarity));
        return Registry.register(Registries.ITEM, id, amulet);
    }

    /** The bubble amulets, for the creative tab. */
    public static List<Item> amulets() {
        return List.of(AMULET_OF_GROWTH, AMULET_OF_ENDURANCE, RAINBOW_AMULET, WIND_AMULET);
    }

    /** Registers everything above (via class loading) and starts applying accessory effects. */
    public static void initialize() {
        AccessoryEffects.initialize();
        BubbleGunMod.LOGGER.debug("Registered the accessory bag");
    }
}
