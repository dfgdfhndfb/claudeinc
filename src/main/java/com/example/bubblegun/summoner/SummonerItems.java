package com.example.bubblegun.summoner;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summon.MinionVariant;
import com.example.bubblegun.summoner.minion.BubblelingEntity;
import com.example.bubblegun.summoner.minion.CrystalGuardianEntity;
import com.example.bubblegun.summoner.minion.FoamRamEntity;
import com.example.bubblegun.summoner.minion.GlowJellyfishEntity;
import com.example.bubblegun.summoner.minion.SoapBeeEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.List;
import java.util.function.Supplier;

/**
 * Items of the summoner expansion: the summoner weapons and the look of the minions' shots.
 */
public final class SummonerItems {

    /** Starter weapon: little flying bubbles that shoot small bubbles. */
    public static final Item BUBBLE_WAND = register("bubble_wand", new SummonerWeaponItem(
            weaponSettings(Rarity.COMMON), variant("bubbleling", BubblelingEntity.STATS, () -> SummonerEntities.BUBBLELING),
            BubblelingEntity.STATS.role(), SummonerSounds.BUBBLE_WAND_SUMMON, ParticleTypes.BUBBLE_POP));
    /** Early melee weapon: a sturdy ram of dense foam. */
    public static final Item FOAM_BELL = register("foam_bell", new SummonerWeaponItem(
            weaponSettings(Rarity.COMMON), variant("foam_ram", FoamRamEntity.STATS, () -> SummonerEntities.FOAM_RAM),
            FoamRamEntity.STATS.role(), SummonerSounds.FOAM_BELL_SUMMON, ParticleTypes.CLOUD));
    /** Support weapon: a glowing jellyfish that shocks enemies and makes monsters glow. */
    public static final Item JELLYFISH_LANTERN = register("jellyfish_lantern", new SummonerWeaponItem(
            weaponSettings(Rarity.UNCOMMON),
            variant("glow_jellyfish", GlowJellyfishEntity.STATS, () -> SummonerEntities.GLOW_JELLYFISH),
            GlowJellyfishEntity.STATS.role(), SummonerSounds.JELLYFISH_LANTERN_SUMMON, ParticleTypes.GLOW));
    /** Swarm weapon: three quick soap bees for one slot. */
    public static final Item BUBBLE_HIVE = register("bubble_hive", new BubbleHiveItem(
            weaponSettings(Rarity.UNCOMMON), variant("soap_bee", SoapBeeEntity.STATS, () -> SummonerEntities.SOAP_BEE),
            SoapBeeEntity.STATS.role(), SummonerSounds.BUBBLE_HIVE_SUMMON, ParticleTypes.WAX_ON));
    /** Heavy weapon: a slow crystal golem with splashing energy bubbles, two slots. */
    public static final Item CRYSTAL_SOAP_ORB = register("crystal_soap_orb", new SummonerWeaponItem(
            weaponSettings(Rarity.RARE),
            variant("crystal_guardian", CrystalGuardianEntity.STATS, () -> SummonerEntities.CRYSTAL_GUARDIAN),
            CrystalGuardianEntity.STATS.role(), SummonerSounds.CRYSTAL_ORB_SUMMON, ParticleTypes.END_ROD));

    /** Summoner weapons, in progression order. */
    public static final List<Item> WEAPONS = List.of(BUBBLE_WAND, FOAM_BELL, JELLYFISH_LANTERN, BUBBLE_HIVE,
            CRYSTAL_SOAP_ORB);

    /** Look of the Bubbleling's shot (never obtainable). */
    public static final Item MINION_BUBBLE = register("minion_bubble", new Item(new Item.Settings()));
    /** Look of the Glow Jellyfish's electric bubble (never obtainable). */
    public static final Item SPARK_BUBBLE = register("spark_bubble", new Item(new Item.Settings()));
    /** Look of the Crystal Guardian's energy bubble (never obtainable). */
    public static final Item CRYSTAL_BOLT = register("crystal_bolt", new Item(new Item.Settings()));

    private SummonerItems() {
    }

    private static Item.Settings weaponSettings(Rarity rarity) {
        return new Item.Settings().maxCount(1).rarity(rarity);
    }

    private static MinionVariant variant(String id, MinionStats stats,
                                         Supplier<? extends EntityType<? extends MinionEntity>> type) {
        return new MinionVariant(id, type, stats.damage(), stats.slotCost());
    }

    private static Item register(String name, Item item) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, name), item);
    }

    /** Registers the items (via class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered {} summoner weapons", WEAPONS.size());
    }
}
