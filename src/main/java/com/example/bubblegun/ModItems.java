package com.example.bubblegun;

import com.example.bubblegun.item.BubbleGunItem;
import com.example.bubblegun.item.FireMode;
import com.example.bubblegun.item.SoapGrenadeItem;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
import com.example.bubblegun.summon.MinionSummonItem;
import com.example.bubblegun.summon.SoapSlugEntity;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvents;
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

    /** Summoner weapon: summons a bubble jellyfish minion. */
    public static final Item JELLYFISH_STAFF = register(
            "jellyfish_staff",
            new MinionSummonItem(new Item.Settings().maxCount(1), () -> ModEntities.BUBBLE_JELLYFISH,
                    SoundEvents.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, BubbleJellyfishEntity.BASE_DAMAGE));

    /** Summoner weapon: summons a soap slug minion. */
    public static final Item SLUG_BELL = register(
            "slug_bell",
            new MinionSummonItem(new Item.Settings().maxCount(1), () -> ModEntities.SOAP_SLUG,
                    SoundEvents.BLOCK_BELL_USE, SoapSlugEntity.BASE_DAMAGE));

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
     * Registers the items (via class loading) and puts the weapons into the Combat creative tab.
     */
    public static void initialize() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT)
                .register(entries -> {
                    entries.add(BUBBLE_GUN);
                    entries.add(SOAP_GRENADE);
                    entries.add(JELLYFISH_STAFF);
                    entries.add(SLUG_BELL);
                });
    }
}
