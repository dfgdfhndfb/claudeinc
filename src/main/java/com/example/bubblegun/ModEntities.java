package com.example.bubblegun;

import com.example.bubblegun.entity.BubbleProjectileEntity;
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

    public static final EntityType<BubbleProjectileEntity> BUBBLE_PROJECTILE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, BUBBLE_PROJECTILE_ID),
            EntityType.Builder.<BubbleProjectileEntity>create(BubbleProjectileEntity::new, SpawnGroup.MISC)
                    .dimensions(0.3f, 0.3f)
                    .maxTrackingRange(4)
                    .trackingTickInterval(10)
                    .build(BUBBLE_PROJECTILE_ID));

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
