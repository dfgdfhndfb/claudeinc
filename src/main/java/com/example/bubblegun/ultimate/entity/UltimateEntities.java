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

    private static final String ABYSS_HAND_ID = "abyss_hand";

    /**
     * A giant hand of Hands of the Abyss: a real hitbox (1.8 × 5 blocks at scale 1, scaled by its tracked size),
     * moved by the server every tick, never saved. Tracked far and every tick so the hands move smoothly.
     */
    public static final EntityType<AbyssHandEntity> ABYSS_HAND = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, ABYSS_HAND_ID),
            EntityType.Builder.<AbyssHandEntity>create(AbyssHandEntity::new, SpawnGroup.MISC)
                    .dimensions(AbyssHandEntity.BASE_WIDTH, AbyssHandEntity.BASE_HEIGHT)
                    .makeFireImmune()
                    .disableSaving()
                    .maxTrackingRange(10)
                    .trackingTickInterval(1)
                    .build(ABYSS_HAND_ID));

    private UltimateEntities() {
    }

    /** Registers the types (through class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered entities {} and {}", CASCADE_BUBBLE_ID, ABYSS_HAND_ID);
    }
}
