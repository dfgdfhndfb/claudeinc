package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnLocationTypes;
import net.minecraft.entity.SpawnRestriction;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.util.Identifier;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.BiomeKeys;

import java.util.List;

/**
 * The wild bubble creatures: their entity types, attributes, natural spawns and spawn eggs. Each drops one of
 * the summoner materials, so together they make every summoner weapon and accessory obtainable in survival.
 *
 * <ul>
 *   <li>Bubble Crab: beaches and rivers, by day; bubble crystals.</li>
 *   <li>Foam Golem: swamps and mangroves, at night; dense foam.</li>
 *   <li>Amber Hopper: deserts, badlands and savannas, at night; amber essence.</li>
 *   <li>Soap Moth: forests, flower forests, meadows and plains, on nights under the open sky; rainbow dust and,
 *       rarely, celestial droplets.</li>
 *   <li>Pearl Turtle: beaches; pearl fragments, also shed now and then.</li>
 *   <li>Bubble Mimic: deep underground anywhere in the overworld, more in lush caves; abyssal gel and, rarely,
 *       celestial droplets.</li>
 * </ul>
 */
public final class WildCreatures {

    private static final int TRACKING_RANGE = 8;

    public static final EntityType<BubbleCrabEntity> BUBBLE_CRAB =
            register("bubble_crab", BubbleCrabEntity::new, SpawnGroup.CREATURE, 0.7f, 0.6f);
    public static final EntityType<FoamGolemEntity> FOAM_GOLEM =
            register("foam_golem", FoamGolemEntity::new, SpawnGroup.MONSTER, 1.1f, 1.7f);
    public static final EntityType<AmberHopperEntity> AMBER_HOPPER =
            register("amber_hopper", AmberHopperEntity::new, SpawnGroup.MONSTER, 0.6f, 0.6f);
    public static final EntityType<SoapMothEntity> SOAP_MOTH =
            register("soap_moth", SoapMothEntity::new, SpawnGroup.AMBIENT, 0.6f, 0.4f);
    public static final EntityType<PearlTurtleEntity> PEARL_TURTLE =
            register("pearl_turtle", PearlTurtleEntity::new, SpawnGroup.CREATURE, 0.9f, 0.75f);
    public static final EntityType<BubbleMimicEntity> BUBBLE_MIMIC =
            register("bubble_mimic", BubbleMimicEntity::new, SpawnGroup.MONSTER, 1.1f, 1.1f);
    public static final EntityType<TidefishEntity> TIDEFISH =
            register("tidefish", TidefishEntity::new, SpawnGroup.WATER_CREATURE, 0.9f, 0.55f);

    public static final Item BUBBLE_CRAB_SPAWN_EGG = spawnEgg("bubble_crab", BUBBLE_CRAB, 0x7FD3F0, 0xF29C7A);
    public static final Item FOAM_GOLEM_SPAWN_EGG = spawnEgg("foam_golem", FOAM_GOLEM, 0xEDF3FA, 0x7A9BC8);
    public static final Item AMBER_HOPPER_SPAWN_EGG = spawnEgg("amber_hopper", AMBER_HOPPER, 0xF5A623, 0xFFE08A);
    public static final Item SOAP_MOTH_SPAWN_EGG = spawnEgg("soap_moth", SOAP_MOTH, 0xF4F1FA, 0xB79CF0);
    public static final Item PEARL_TURTLE_SPAWN_EGG = spawnEgg("pearl_turtle", PEARL_TURTLE, 0xE9E3F2, 0x5FB39A);
    public static final Item BUBBLE_MIMIC_SPAWN_EGG = spawnEgg("bubble_mimic", BUBBLE_MIMIC, 0x9FD8F5, 0x2B3270);
    public static final Item TIDEFISH_SPAWN_EGG = spawnEgg("tidefish", TIDEFISH, 0x16C6C3, 0xF28B52);

    /** Spawn eggs, for the creative tab. */
    public static final List<Item> SPAWN_EGGS = List.of(BUBBLE_CRAB_SPAWN_EGG, FOAM_GOLEM_SPAWN_EGG,
            AMBER_HOPPER_SPAWN_EGG, SOAP_MOTH_SPAWN_EGG, PEARL_TURTLE_SPAWN_EGG, BUBBLE_MIMIC_SPAWN_EGG, TIDEFISH_SPAWN_EGG);

    private WildCreatures() {
    }

    private static <T extends WildCreatureEntity> EntityType<T> register(String id, EntityType.EntityFactory<T> factory,
                                                                        SpawnGroup group, float width, float height) {
        return Registry.register(Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, id),
                EntityType.Builder.create(factory, group)
                        .dimensions(width, height)
                        .maxTrackingRange(TRACKING_RANGE)
                        .build(id));
    }

    private static Item spawnEgg(String id, EntityType<? extends MobEntity> type, int primary, int secondary) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, id + "_spawn_egg"),
                new SpawnEggItem(type, primary, secondary, new Item.Settings()));
    }

    /** Registers attributes, spawn rules and biome spawns. Call once during mod initialization. */
    public static void initialize() {
        FabricDefaultAttributeRegistry.register(BUBBLE_CRAB, BubbleCrabEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(FOAM_GOLEM, FoamGolemEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(AMBER_HOPPER, AmberHopperEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(SOAP_MOTH, SoapMothEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(PEARL_TURTLE, PearlTurtleEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(BUBBLE_MIMIC, BubbleMimicEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(TIDEFISH, TidefishEntity.createAttributes());

        Heightmap.Type ground = Heightmap.Type.MOTION_BLOCKING_NO_LEAVES;
        SpawnRestriction.register(BUBBLE_CRAB, SpawnLocationTypes.ON_GROUND, ground, WildSpawns::canSpawnOnShore);
        SpawnRestriction.register(PEARL_TURTLE, SpawnLocationTypes.ON_GROUND, ground, WildSpawns::canSpawnOnShore);
        SpawnRestriction.register(FOAM_GOLEM, SpawnLocationTypes.ON_GROUND, ground, WildSpawns::canSpawnHostile);
        SpawnRestriction.register(AMBER_HOPPER, SpawnLocationTypes.ON_GROUND, ground, WildSpawns::canSpawnHostile);
        SpawnRestriction.register(BUBBLE_MIMIC, SpawnLocationTypes.ON_GROUND, ground, WildSpawns::canSpawnMimic);
        SpawnRestriction.register(SOAP_MOTH, SpawnLocationTypes.ON_GROUND, ground, WildSpawns::canSpawnMoth);

        BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_BEACH).or(BiomeSelectors.tag(BiomeTags.IS_RIVER)),
                SpawnGroup.CREATURE, BUBBLE_CRAB, 8, 2, 4);
        BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_BEACH), SpawnGroup.CREATURE, PEARL_TURTLE,
                4, 1, 2);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BiomeKeys.SWAMP, BiomeKeys.MANGROVE_SWAMP),
                SpawnGroup.MONSTER, FOAM_GOLEM, 25, 1, 1);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BiomeKeys.DESERT)
                        .or(BiomeSelectors.tag(BiomeTags.IS_BADLANDS)).or(BiomeSelectors.tag(BiomeTags.IS_SAVANNA)),
                SpawnGroup.MONSTER, AMBER_HOPPER, 30, 1, 3);
        BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_FOREST)
                        .or(BiomeSelectors.includeByKey(BiomeKeys.MEADOW, BiomeKeys.PLAINS, BiomeKeys.SUNFLOWER_PLAINS)),
                SpawnGroup.AMBIENT, SOAP_MOTH, 12, 1, 2);
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), SpawnGroup.MONSTER, BUBBLE_MIMIC, 4, 1, 1);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BiomeKeys.LUSH_CAVES), SpawnGroup.MONSTER,
                BUBBLE_MIMIC, 8, 1, 1);
    }
}
