package com.example.bubblegun;

import com.example.bubblegun.blower.BubbleBlowerItem;
import com.example.bubblegun.item.BubbleGunItem;
import com.example.bubblegun.item.FireMode;
import com.example.bubblegun.item.SoapGrenadeItem;
import com.example.bubblegun.mop.BubbleMopItem;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
import com.example.bubblegun.summon.KamikazeJellyfishEntity;
import com.example.bubblegun.summon.MinionSummonItem;
import com.example.bubblegun.summon.MinionVariant;
import com.example.bubblegun.summon.SoapSlugEntity;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import java.util.List;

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

    /** Summoner weapon: summons a bubble jellyfish; sneak + right click picks a stinging or a kamikaze one. */
    public static final Item JELLYFISH_STAFF = register(
            "jellyfish_staff",
            new MinionSummonItem(new Item.Settings().maxCount(1), List.of(
                    new MinionVariant("stinging_jellyfish", () -> ModEntities.BUBBLE_JELLYFISH,
                            BubbleJellyfishEntity.BASE_DAMAGE),
                    new MinionVariant("kamikaze_jellyfish", () -> ModEntities.KAMIKAZE_JELLYFISH,
                            KamikazeJellyfishEntity.BASE_DAMAGE)),
                    SoundEvents.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE));

    /** Summoner weapon: summons a soap slug minion. */
    public static final Item SLUG_BELL = register(
            "slug_bell",
            new MinionSummonItem(new Item.Settings().maxCount(1), List.of(
                    new MinionVariant("soap_slug", () -> ModEntities.SOAP_SLUG, SoapSlugEntity.BASE_DAMAGE)),
                    SoundEvents.BLOCK_BELL_USE));

    /** Soap (durability) of the bubble blower; a bubble uses one or more depending on how long it was blown. */
    private static final int BUBBLE_BLOWER_SOAP = 200;

    /** Hold right click to blow a soap bubble that grows the longer you blow; let go to set it free. */
    public static final Item BUBBLE_BLOWER = register(
            "bubble_blower",
            new BubbleBlowerItem(new Item.Settings().maxDamage(BUBBLE_BLOWER_SOAP)));

    /** The Bubble Mop Spear: a long battle mop with its own moves; see {@link BubbleMopItem}. */
    public static final Item BUBBLE_MOP = register("bubble_mop", new BubbleMopItem(new Item.Settings()));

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
     * Registers the items (via class loading); they are listed in the mod's own tab, see {@link ModItemGroup}.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered items");
    }
}
