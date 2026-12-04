package com.example.bubblegun.accessory;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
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
 * amulets.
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

    /** Bigger blown bubbles, and a wider mop slam, sweep and strike. */
    public static final Item AMULET_OF_GROWTH = registerAmulet("amulet_of_growth", AccessoryRarity.EPIC,
            Rarity.EPIC, new Bonus(ModAttributes.BUBBLE_SIZE, 0.5, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    /** Bubbles float twice as long; soap tools and weapons often use no durability. */
    public static final Item AMULET_OF_ENDURANCE = registerAmulet("amulet_of_endurance", AccessoryRarity.RARE,
            Rarity.RARE,
            new Bonus(ModAttributes.BUBBLE_LIFETIME, 1.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.SOAP_SAVING, 0.5, EntityAttributeModifier.Operation.ADD_VALUE));
    /** Brighter colours and more sparkle for bubbles and the mop. */
    public static final Item RAINBOW_AMULET = registerAmulet("rainbow_amulet", AccessoryRarity.MYTHIC,
            Rarity.EPIC, new Bonus(ModAttributes.BUBBLE_SHIMMER, 1.0, EntityAttributeModifier.Operation.ADD_VALUE));
    /** Bubbles follow the crosshair; the mop's thrust reaches further. */
    public static final Item WIND_AMULET = registerAmulet("wind_amulet", AccessoryRarity.LEGENDARY,
            Rarity.EPIC,
            new Bonus(ModAttributes.BUBBLE_STEERING, 1.0, EntityAttributeModifier.Operation.ADD_VALUE),
            new Bonus(ModAttributes.THRUST_REACH, 1.5, EntityAttributeModifier.Operation.ADD_VALUE));
    /** More melee damage. */
    public static final Item AMULET_OF_STRENGTH = registerAmulet("amulet_of_strength", AccessoryRarity.RARE,
            Rarity.RARE, new Bonus(EntityAttributes.GENERIC_ATTACK_DAMAGE, 0.15,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** Faster attacks, and faster mop charging. */
    public static final Item AMULET_OF_SWIFTNESS = registerAmulet("amulet_of_swiftness", AccessoryRarity.UNCOMMON,
            Rarity.UNCOMMON, new Bonus(EntityAttributes.GENERIC_ATTACK_SPEED, 0.15,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE));

    /** One attribute bonus (or, with a negative value, drawback) of an accessory. */
    public record Bonus(RegistryEntry<EntityAttribute> attribute, double value,
                        EntityAttributeModifier.Operation operation) {
    }

    private ModAccessories() {
    }

    private static Item registerAmulet(String name, AccessoryRarity accessoryRarity, Rarity rarity,
                                       Bonus... bonuses) {
        Item amulet = new BubbleAmuletItem(accessorySettings("amulet/" + name, accessoryRarity, rarity, bonuses));
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, name), amulet);
    }

    /**
     * Item settings of an accessory: one stack, its rarities and its bonuses as hidden attribute modifiers that
     * {@link AccessoryEffects} applies while it is worn.
     *
     * @param modifierPrefix unique path prefix of the modifier ids, such as {@code amulet/wind_amulet}
     */
    public static Item.Settings accessorySettings(String modifierPrefix, AccessoryRarity accessoryRarity,
                                                  Rarity rarity, Bonus... bonuses) {
        // The body slot is never filled on players, so vanilla never applies these; the bag does.
        AttributeModifiersComponent.Builder modifiers = AttributeModifiersComponent.builder();
        for (Bonus bonus : bonuses) {
            String attributePath = bonus.attribute().getKey()
                    .map(key -> key.getValue().getPath())
                    .orElseThrow(() -> new IllegalStateException("unregistered attribute on " + modifierPrefix));
            modifiers.add(bonus.attribute(), new EntityAttributeModifier(
                    Identifier.of(BubbleGunMod.MOD_ID, modifierPrefix + "/" + attributePath), bonus.value(),
                    bonus.operation()), AttributeModifierSlot.BODY);
        }
        return new Item.Settings()
                .maxCount(1)
                .rarity(rarity)
                .component(DataComponentTypes.ATTRIBUTE_MODIFIERS, modifiers.build().withShowInTooltip(false))
                .component(ACCESSORY_RARITY, accessoryRarity);
    }

    /** The amulets, for the creative tab. */
    public static List<Item> amulets() {
        return List.of(AMULET_OF_GROWTH, AMULET_OF_ENDURANCE, RAINBOW_AMULET, WIND_AMULET, AMULET_OF_STRENGTH,
                AMULET_OF_SWIFTNESS);
    }

    /** Registers everything above (via class loading) and starts applying accessory effects. */
    public static void initialize() {
        AccessoryEffects.initialize();
        BubbleGunMod.LOGGER.debug("Registered the accessory bag");
    }
}
