package com.example.bubblegun;

import com.example.bubblegun.blower.BlownBubbleEntity;
import com.example.bubblegun.entity.BigBubbleEntity;
import com.example.bubblegun.mop.SoapStrikeEntity;
import com.example.bubblegun.entity.BubbleProjectileEntity;
import com.example.bubblegun.entity.SoapBlobEntity;
import com.example.bubblegun.entity.SoapGrenadeEntity;
import com.example.bubblegun.entity.SoapZoneEntity;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
import com.example.bubblegun.summon.KamikazeJellyfishEntity;
import com.example.bubblegun.summon.SoapSlugEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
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
    private static final String BUBBLE_JELLYFISH_ID = "bubble_jellyfish";
    private static final String SOAP_SLUG_ID = "soap_slug";
    private static final String KAMIKAZE_JELLYFISH_ID = "kamikaze_jellyfish";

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
    /** Summoner minion: a jellyfish of soap film that floats by its owner and stings enemies. */
    public static final EntityType<BubbleJellyfishEntity> BUBBLE_JELLYFISH = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, BUBBLE_JELLYFISH_ID),
            EntityType.Builder.<BubbleJellyfishEntity>create(BubbleJellyfishEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.7f)
                    .makeFireImmune()
                    .maxTrackingRange(8)
                    .build(BUBBLE_JELLYFISH_ID));

    /** Summoner minion: a jellyfish that bursts on its target and re-inflates by its owner. */
    public static final EntityType<KamikazeJellyfishEntity> KAMIKAZE_JELLYFISH = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, KAMIKAZE_JELLYFISH_ID),
            EntityType.Builder.<KamikazeJellyfishEntity>create(KamikazeJellyfishEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.7f)
                    .makeFireImmune()
                    .maxTrackingRange(8)
                    .build(KAMIKAZE_JELLYFISH_ID));

    /** Summoner minion: a soap slug that crawls after enemies, leaves a soap trail and leaps at them. */
    public static final EntityType<SoapSlugEntity> SOAP_SLUG = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_SLUG_ID),
            EntityType.Builder.<SoapSlugEntity>create(SoapSlugEntity::new, SpawnGroup.MISC)
                    .dimensions(0.7f, 0.5f)
                    .makeFireImmune()
                    .maxTrackingRange(8)
                    .build(SOAP_SLUG_ID));

    private static final String BLOWN_BUBBLE_ID = "blown_bubble";

    /** A soap bubble blown with the bubble blower; its size is set per bubble. Never saved. */
    public static final EntityType<BlownBubbleEntity> BLOWN_BUBBLE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, BLOWN_BUBBLE_ID),
            EntityType.Builder.<BlownBubbleEntity>create(BlownBubbleEntity::new, SpawnGroup.MISC)
                    .dimensions(0.2f, 0.2f)
                    .disableSaving()
                    .disableSummon()
                    .maxTrackingRange(8)
                    .trackingTickInterval(2)
                    .build(BLOWN_BUBBLE_ID));

    private static final String SOAP_STRIKE_ID = "soap_strike";

    /** The charged bubble of the mop's Soap Strike. Never saved. */
    public static final EntityType<SoapStrikeEntity> SOAP_STRIKE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_STRIKE_ID),
            EntityType.Builder.<SoapStrikeEntity>create(SoapStrikeEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.6f)
                    .disableSaving()
                    .disableSummon()
                    .maxTrackingRange(8)
                    .trackingTickInterval(1)
                    .build(SOAP_STRIKE_ID));

    /** Registers the entity types (via class loading) and the attributes of the minions. */
    public static void initialize() {
        FabricDefaultAttributeRegistry.register(BUBBLE_JELLYFISH, BubbleJellyfishEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(SOAP_SLUG, SoapSlugEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(KAMIKAZE_JELLYFISH, BubbleJellyfishEntity.createAttributes());
        BubbleGunMod.LOGGER.debug("Registered entity types, last {}", SOAP_SLUG_ID);
    }
}
