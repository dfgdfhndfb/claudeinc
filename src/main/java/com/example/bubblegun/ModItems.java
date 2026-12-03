package com.example.bubblegun;

import com.example.bubblegun.item.BubbleGunItem;
import com.example.bubblegun.item.FireMode;
import com.example.bubblegun.item.SoapGrenadeItem;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Registry of the items added by the mod.
 */
public final class ModItems {

    /** Durability points; the cost of a shot depends on the fire mode. */
    private static final int BUBBLE_GUN_DURABILITY = 300;

    public static final Item BUBBLE_GUN = register(
            "bubble_gun",
            new BubbleGunItem(new Item.Settings()
                    .maxDamage(BUBBLE_GUN_DURABILITY)
                    .component(ModComponents.FIRE_MODE, FireMode.SINGLE.ordinal())));

    private static final int GRENADE_STACK_SIZE = 16;

    public static final Item SOAP_GRENADE = register(
            "soap_grenade",
            new SoapGrenadeItem(new Item.Settings().maxCount(GRENADE_STACK_SIZE)));

    /** Technical item: only used as the visual model of the flying bubble. */
    public static final Item BUBBLE_SHOT = register("bubble_shot", new Item(new Item.Settings()));

    /** Technical item: only used as the visual model of the flying soap blob. */
    public static final Item SOAP_BLOB = register("soap_blob", new Item(new Item.Settings()));

    private ModItems() {
    }

    private static Item register(String name, Item item) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, name), item);
    }

    /**
     * Registers the items (via class loading) and puts the gun into the Combat creative tab.
     */
    public static void initialize() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT)
                .register(entries -> {
                    entries.add(BUBBLE_GUN);
                    entries.add(SOAP_GRENADE);
                });
    }
}
