package com.example.bubblegun.ultimate.entity;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** Entity types of the ultimates. */
public final class UltimateEntities {

    private static final String CASCADE_BUBBLE_ID = "cascade_bubble";

    /** A flying bubble of an ultimate's cascade. Tracked far, so the whole cascade is seen from afar. */
    public static final EntityType<CascadeBubbleEntity> CASCADE_BUBBLE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, CASCADE_BUBBLE_ID),
            EntityType.Builder.<CascadeBubbleEntity>create(CascadeBubbleEntity::new, SpawnGroup.MISC)
                    .dimensions(0.8f, 0.8f)
                    .maxTrackingRange(10)
                    .trackingTickInterval(2)
                    .build(CASCADE_BUBBLE_ID));

    private UltimateEntities() {
    }

    /** Registers the types (through class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered entity {}", CASCADE_BUBBLE_ID);
    }
}
