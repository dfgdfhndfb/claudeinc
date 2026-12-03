package com.example.bubblegun;

import com.example.bubblegun.entity.BigBubbleEntity;
import com.example.bubblegun.entity.BubbleProjectileEntity;
import com.example.bubblegun.entity.SoapBlobEntity;
import com.example.bubblegun.entity.SoapGrenadeEntity;
import com.example.bubblegun.entity.SoapZoneEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Registry of the entity types added by the mod.
 */
public final class ModEntities {

    private static final String BUBBLE_PROJECTILE_ID = "bubble_projectile";
    private static final String BIG_BUBBLE_ID = "big_bubble";
    private static final String SOAP_GRENADE_ID = "soap_grenade";
    private static final String SOAP_BLOB_ID = "soap_blob";
    private static final String SOAP_ZONE_ID = "soap_zone";

    public static final EntityType<BubbleProjectileEntity> BUBBLE_PROJECTILE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, BUBBLE_PROJECTILE_ID),
            EntityType.Builder.<BubbleProjectileEntity>create(BubbleProjectileEntity::new, SpawnGroup.MISC)
                    .dimensions(0.3f, 0.3f)
                    .maxTrackingRange(4)
                    .trackingTickInterval(10)
                    .build(BUBBLE_PROJECTILE_ID));

    public static final EntityType<BigBubbleEntity> BIG_BUBBLE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, BIG_BUBBLE_ID),
            EntityType.Builder.<BigBubbleEntity>create(BigBubbleEntity::new, SpawnGroup.MISC)
                    .dimensions(1.0f, 1.0f)
                    .maxTrackingRange(4)
                    .trackingTickInterval(10)
                    .build(BIG_BUBBLE_ID));

    public static final EntityType<SoapGrenadeEntity> SOAP_GRENADE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_GRENADE_ID),
            EntityType.Builder.<SoapGrenadeEntity>create(SoapGrenadeEntity::new, SpawnGroup.MISC)
                    .dimensions(0.3f, 0.3f)
                    .maxTrackingRange(4)
                    .trackingTickInterval(2)
                    .build(SOAP_GRENADE_ID));

    /** A flying blob of soap solution that leaves a splotch where it lands. */
    public static final EntityType<SoapBlobEntity> SOAP_BLOB = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_BLOB_ID),
            EntityType.Builder.<SoapBlobEntity>create(SoapBlobEntity::new, SpawnGroup.MISC)
                    .dimensions(0.25f, 0.25f)
                    .maxTrackingRange(4)
                    .trackingTickInterval(5)
                    .build(SOAP_BLOB_ID));

    /** The invisible soap zone a grenade leaves: hurts and soaps everybody inside for a few seconds. */
    public static final EntityType<SoapZoneEntity> SOAP_ZONE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_ZONE_ID),
            EntityType.Builder.<SoapZoneEntity>create(SoapZoneEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f)
                    .makeFireImmune()
                    .maxTrackingRange(8)
                    .trackingTickInterval(20)
                    .build(SOAP_ZONE_ID));

    private ModEntities() {
    }

    /**
     * Forces class loading so that the static fields above are registered
     * at a well-defined point of mod initialization.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered entity type {}", BUBBLE_PROJECTILE_ID);
    }
}
