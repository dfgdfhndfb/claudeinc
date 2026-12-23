package com.example.bubblegun.ranger.entity;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Entity types of the ranger class. None of them is ever saved: a chunk unloading with one inside simply loses it.
 */
public final class RangerEntities {

    /** Every ranger projectile: arrows, bolts, bubbles, pearls, harpoons, stars, dragon bolts... */
    public static final EntityType<RangerProjectileEntity> PROJECTILE = Registry.register(Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, "ranger_projectile"),
            EntityType.Builder.<RangerProjectileEntity>create(RangerProjectileEntity::new, SpawnGroup.MISC)
                    .dimensions(0.25f, 0.25f)
                    .maxTrackingRange(8)
                    .trackingTickInterval(1)
                    .disableSaving()
                    .build("ranger_projectile"));

    /** Lingering areas: frost zones, venom clouds, rifts, portals, singularities, time marks, bursts. */
    public static final EntityType<RangerFieldEntity> FIELD = Registry.register(Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, "ranger_field"),
            EntityType.Builder.<RangerFieldEntity>create(RangerFieldEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f)
                    .maxTrackingRange(8)
                    .trackingTickInterval(2)
                    .disableSaving()
                    .build("ranger_field"));

    /** The little bubble creatures shots turn into. */
    public static final EntityType<RangerCritterEntity> CRITTER = Registry.register(Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, "ranger_critter"),
            EntityType.Builder.<RangerCritterEntity>create(RangerCritterEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f)
                    .maxTrackingRange(8)
                    .trackingTickInterval(1)
                    .disableSaving()
                    .build("ranger_critter"));

    /**
     * The Leviathan Tide's sea dragon: its head, moved by the server every tick (its body is worked out from its
     * path). Tracked far and every tick, so the dragon swims smoothly for everyone around.
     */
    public static final EntityType<LeviathanEntity> LEVIATHAN = Registry.register(Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, "leviathan_tide"),
            EntityType.Builder.<LeviathanEntity>create(LeviathanEntity::new, SpawnGroup.MISC)
                    .dimensions(LeviathanEntity.BASE_WIDTH, LeviathanEntity.BASE_HEIGHT)
                    .makeFireImmune()
                    .maxTrackingRange(10)
                    .trackingTickInterval(1)
                    .disableSaving()
                    .build("leviathan_tide"));

    private RangerEntities() {
    }

    /** Registers the types (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered ranger entity types");
    }
}
