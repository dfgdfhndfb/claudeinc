package com.example.bubblegun;

import com.mojang.serialization.Codec;
import net.minecraft.component.ComponentType;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Registry of the item data components added by the mod.
 */
public final class ModComponents {

    private static final String FIRE_MODE_ID = "fire_mode";

    /** Index of the current {@link com.example.bubblegun.item.FireMode}; stored in the gun itself. */
    public static final ComponentType<Integer> FIRE_MODE = Registry.register(
            Registries.DATA_COMPONENT_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, FIRE_MODE_ID),
            ComponentType.<Integer>builder()
                    .codec(Codec.INT)
                    .packetCodec(PacketCodecs.VAR_INT)
                    .build());

    private static final String MINION_VARIANT_ID = "minion_variant";

    /** Index of the minion variant a summoner weapon summons; switched with sneak + right click. */
    public static final ComponentType<Integer> MINION_VARIANT = Registry.register(
            Registries.DATA_COMPONENT_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, MINION_VARIANT_ID),
            ComponentType.<Integer>builder()
                    .codec(Codec.INT)
                    .packetCodec(PacketCodecs.VAR_INT)
                    .build());

    private ModComponents() {
    }

    /**
     * Forces class loading so that the static fields above are registered
     * at a well-defined point of mod initialization.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered data components {}, {}", FIRE_MODE_ID, MINION_VARIANT_ID);
    }
}
