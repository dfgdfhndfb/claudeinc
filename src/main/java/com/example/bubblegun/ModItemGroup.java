package com.example.bubblegun;

import com.example.bubblegun.accessory.ModAccessories;
import com.example.bubblegun.armor.ModArmor;
import com.example.bubblegun.block.SoapyBlocks;
import com.example.bubblegun.fluid.ModFluids;
import com.example.bubblegun.ranger.RangerItems;
import com.example.bubblegun.ranger.armor.RangerArmor;
import com.example.bubblegun.summoner.SummonerAccessories;
import com.example.bubblegun.summoner.SummonerItems;
import com.example.bubblegun.summoner.SummonerMaterials;
import com.example.bubblegun.summoner.whip.SummonerWhips;
import com.example.bubblegun.summoner.wild.WildCreatures;
import com.example.bubblegun.ultimate.item.UltimateItems;
import com.example.bubblegun.warrior.weapon.WarriorWeapons;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * The mod's own creative inventory tab with everything it adds, shown with the bubble gun as its icon.
 */
public final class ModItemGroup {

    private static final String ID = "main";

    public static final ItemGroup BUBBLE_GUN = Registry.register(
            Registries.ITEM_GROUP,
            Identifier.of(BubbleGunMod.MOD_ID, ID),
            FabricItemGroup.builder()
                    .icon(() -> new ItemStack(ModItems.BUBBLE_GUN))
                    .displayName(Text.translatable("itemGroup." + BubbleGunMod.MOD_ID + "." + ID))
                    .entries((context, entries) -> {
                        entries.add(ModItems.BUBBLE_GUN);
                        entries.add(ModItems.SOAP_GRENADE);
                        entries.add(ModItems.BUBBLE_BLOWER);
                        entries.add(ModItems.BUBBLE_MOP);
                        entries.add(ModItems.JELLYFISH_STAFF);
                        entries.add(ModItems.SLUG_BELL);
                        entries.add(ModAccessories.ACCESSORY_BAG);
                        ModAccessories.amulets().forEach(entries::add);
                        ModArmor.all().forEach(entries::add);
                        ModArmor.warrior().forEach(entries::add);
                        WarriorWeapons.ALL.forEach(entries::add);
                        SummonerItems.WEAPONS.forEach(entries::add);
                        SummonerWhips.ALL.forEach(entries::add);
                        SummonerAccessories.ALL.forEach(entries::add);
                        SummonerMaterials.ALL.forEach(entries::add);
                        WildCreatures.SPAWN_EGGS.forEach(entries::add);
                        RangerItems.WEAPONS.forEach(entries::add);
                        RangerItems.AMMO.forEach(entries::add);
                        RangerArmor.ALL.forEach(entries::add);
                        ModBlocks.BUBBLE_TERRAIN.forEach(entries::add);
                        SoapyBlocks.ALL.forEach(entries::add);
                        entries.add(ModFluids.SOAP_SOLUTION_BUCKET);
                        UltimateItems.ALL.forEach(entries::add);
                        RangerItems.MATERIALS.forEach(entries::add);
                    })
                    .build());

    private ModItemGroup() {
    }

    /** Registers the tab (via class loading). Call after the items are registered. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered creative tab {}", ID);
    }
}
