package com.example.bubblegun.summoner;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.List;

/**
 * Crafting materials of the summoner expansion, dropped by the wild bubble creatures and used in the recipes of
 * the summoner weapons and accessories, from the start of the game (bubble crystal) to its end (celestial
 * droplet).
 */
public final class SummonerMaterials {

    /** The main magic material of early and middle weapons; dropped by bubble crabs and other soap creatures. */
    public static final Item BUBBLE_CRYSTAL = register("bubble_crystal", Rarity.COMMON);
    /** Packed foam for sturdy, heavy things; dropped by foam golems. */
    public static final Item DENSE_FOAM = register("dense_foam", Rarity.COMMON);
    /** Fizzing amber for orange and explosive things; dropped by amber hoppers. */
    public static final Item AMBER_ESSENCE = register("amber_essence", Rarity.UNCOMMON);
    /** Rare glittering dust for magical and legendary things; dropped by soap moths. */
    public static final Item RAINBOW_DUST = register("rainbow_dust", Rarity.RARE);
    /** Mother-of-pearl for accessories and protective artefacts; shed by pearl turtles. */
    public static final Item PEARL_FRAGMENT = register("pearl_fragment", Rarity.UNCOMMON);
    /** Rare gel of the deep for late weapons; dropped by bubble mimics. */
    public static final Item ABYSSAL_GEL = register("abyssal_gel", Rarity.RARE);
    /** A very rare drop of starlight for mythic things. */
    public static final Item CELESTIAL_DROPLET = register("celestial_droplet", Rarity.EPIC);
    /** Dark silver chain forged round abyssal gel, for the heavy whips; made at a crafting table. */
    public static final Item ABYSSAL_CHAIN = register("abyssal_chain", Rarity.RARE);
    /** A scale of the Ender Dragon, still warm; a handful fall each time the dragon dies. */
    public static final Item DRAGON_SCALE = register("dragon_scale", Rarity.EPIC);
    /** Thread spun from starlight and gold; made at a crafting table from a celestial droplet. */
    public static final Item CELESTIAL_THREAD = register("celestial_thread", Rarity.EPIC);
    /** The living essence of the sea's oldest guardians; Elder Guardians leave some when they die. */
    public static final Item HYDRA_ESSENCE = register("hydra_essence", Rarity.EPIC);
    /** A shard of stopped time; made at a crafting table from a clock and echo shards. */
    public static final Item CHRONO_FRAGMENT = register("chrono_fragment", Rarity.EPIC);
    /** The heart of the last whip: every rare material bound round a nether star; made at a crafting table. */
    public static final Item SOVEREIGN_CORE = register("sovereign_core", Rarity.EPIC);

    /** All materials, in progression order. */
    public static final List<Item> ALL = List.of(BUBBLE_CRYSTAL, DENSE_FOAM, AMBER_ESSENCE, PEARL_FRAGMENT,
            RAINBOW_DUST, ABYSSAL_GEL, ABYSSAL_CHAIN, DRAGON_SCALE, CELESTIAL_DROPLET, CELESTIAL_THREAD,
            HYDRA_ESSENCE, CHRONO_FRAGMENT, SOVEREIGN_CORE);

    private SummonerMaterials() {
    }

    private static Item register(String name, Rarity rarity) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, name),
                new Item(new Item.Settings().rarity(rarity)));
    }

    /** Registers the materials (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered {} summoner materials", ALL.size());
    }
}
