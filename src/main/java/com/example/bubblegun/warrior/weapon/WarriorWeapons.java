package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.TideboundArcItem;
import com.example.bubblegun.warrior.WeaponSounds;
import com.example.bubblegun.warrior.tide.TidalBreakerItem;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.List;

/**
 * The warrior weapons and the entities their moves create.
 */
public final class WarriorWeapons {

    public static final Item ABYSSAL_GLAIVE = register(new WarriorWeaponItem(AbyssalGlaive.SPEC, new AbyssalGlaive(),
            WeaponSounds.register(AbyssalGlaive.SPEC.id()), Rarity.RARE, 16));

    public static final Item DRAGON_SLAYER = register(new WarriorWeaponItem(DragonSlayer.SPEC, new DragonSlayer(),
            WeaponSounds.register(DragonSlayer.SPEC.id()), Rarity.EPIC, 12));
    public static final Item CATACLYSM_MAUL = register(new WarriorWeaponItem(CataclysmMaul.SPEC, new CataclysmMaul(),
            WeaponSounds.register(CataclysmMaul.SPEC.id()), Rarity.RARE, 12));
    public static final Item TITANBREAKER_AXE = register(new WarriorWeaponItem(TitanbreakerAxe.SPEC,
            new TitanbreakerAxe(), WeaponSounds.register(TitanbreakerAxe.SPEC.id()), Rarity.RARE, 13));

    public static final Item TWIN_ABYSS_BLADES = register(new WarriorWeaponItem(TwinAbyssBlades.SPEC,
            new TwinAbyssBlades(), WeaponSounds.register(TwinAbyssBlades.SPEC.id()), Rarity.RARE, 18));
    public static final Item BUBBLEBREAKER_GAUNTLETS = register(new WarriorWeaponItem(BubblebreakerGauntlets.SPEC,
            new BubblebreakerGauntlets(), WeaponSounds.register(BubblebreakerGauntlets.SPEC.id()), Rarity.UNCOMMON,
            15));

    public static final Item ROYAL_CHAKRAMS = register(new WarriorWeaponItem(RoyalChakrams.SPEC, new RoyalChakrams(),
            WeaponSounds.register(RoyalChakrams.SPEC.id()), Rarity.RARE, 17));
    public static final Item SERPENT_CHAINBLADE = register(new WarriorWeaponItem(SerpentChainblade.SPEC,
            new SerpentChainblade(), WeaponSounds.register(SerpentChainblade.SPEC.id()), Rarity.RARE, 15));

    public static final Item ECLIPSE_SCYTHE = register(new WarriorWeaponItem(EclipseScythe.SPEC, new EclipseScythe(),
            WeaponSounds.register(EclipseScythe.SPEC.id()), Rarity.EPIC, 16));
    public static final Item QUADRUPLE_REAPER = register(new WarriorWeaponItem(QuadrupleReaper.SPEC,
            new QuadrupleReaper(), WeaponSounds.register(QuadrupleReaper.SPEC.id()), Rarity.EPIC, 16));
    public static final Item WORLDSPLITTER_GREATBLADE = register(new WarriorWeaponItem(WorldsplitterGreatblade.SPEC,
            new WorldsplitterGreatblade(), WeaponSounds.register(WorldsplitterGreatblade.SPEC.id()), Rarity.EPIC,
            20));

    /** One weapon with a blade form and a ranged emitter form, sharing one mastery record. */
    public static final Item TIDEBOUND_ARC = Registry.register(Registries.ITEM,
            Identifier.of(BubbleGunMod.MOD_ID, TideboundArcItem.ID), new TideboundArcItem());

    /** The legendary ocean hammer; keeps its Ocean Pressure in the item ({@link TidalBreakerItem}). */
    public static final Item TIDAL_BREAKER = register(new TidalBreakerItem(TidalBreaker.SPEC, new TidalBreaker(),
            WeaponSounds.register(TidalBreaker.SPEC.id()), Rarity.EPIC, 15));

    /** The warrior weapons, in progression order (see each spec's stage), for the creative tab. */
    public static final List<Item> ALL = List.of(BUBBLEBREAKER_GAUNTLETS, CATACLYSM_MAUL, TITANBREAKER_AXE,
            ROYAL_CHAKRAMS, ABYSSAL_GLAIVE, TWIN_ABYSS_BLADES, SERPENT_CHAINBLADE, ECLIPSE_SCYTHE, DRAGON_SLAYER,
            QUADRUPLE_REAPER, WORLDSPLITTER_GREATBLADE, TIDAL_BREAKER, TIDEBOUND_ARC);

    public static final EntityType<AbyssalCrescentEntity> ABYSSAL_CRESCENT = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "abyssal_crescent"),
            EntityType.Builder.<AbyssalCrescentEntity>create(AbyssalCrescentEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f)
                    .maxTrackingRange(6)
                    .trackingTickInterval(1)
                    .build("abyssal_crescent"));

    public static final EntityType<ShockwaveEntity> SHOCKWAVE = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "shockwave"),
            EntityType.Builder.<ShockwaveEntity>create(ShockwaveEntity::new, SpawnGroup.MISC)
                    .dimensions(0.1f, 0.1f)
                    .maxTrackingRange(4)
                    .disableSaving()
                    .build("shockwave"));

    public static final EntityType<ChakramEntity> CHAKRAM = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "chakram"),
            EntityType.Builder.<ChakramEntity>create(ChakramEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.2f)
                    .maxTrackingRange(8)
                    .trackingTickInterval(1)
                    .disableSaving()
                    .build("chakram"));

    public static final EntityType<ChainBladeEntity> CHAIN_BLADE = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "chain_blade"),
            EntityType.Builder.<ChainBladeEntity>create(ChainBladeEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f)
                    .maxTrackingRange(8)
                    .trackingTickInterval(1)
                    .disableSaving()
                    .build("chain_blade"));

    public static final EntityType<HarvestWispEntity> HARVEST_WISP = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "harvest_wisp"),
            EntityType.Builder.<HarvestWispEntity>create(HarvestWispEntity::new, SpawnGroup.MISC)
                    .dimensions(0.1f, 0.1f)
                    .maxTrackingRange(4)
                    .disableSaving()
                    .build("harvest_wisp"));

    public static final EntityType<RiftEntity> RIFT = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "rift"),
            EntityType.Builder.<RiftEntity>create(RiftEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f)
                    .maxTrackingRange(8)
                    .disableSaving()
                    .build("rift"));

    private WarriorWeapons() {
    }

    private static Item register(WarriorWeaponItem weapon) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, weapon.spec().id()), weapon);
    }

    /** Registers the weapons and entities (via class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered {} warrior weapons", ALL.size());
    }
}
