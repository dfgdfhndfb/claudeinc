package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.BubbleGunMod;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.component.ComponentType;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Item data components of the tide weapons. {@link #OCEAN_PRESSURE} lives in the Tidal Breaker and goes to every
 * client with the held item, so the core's glow and rings follow it; it only changes when stacks are gained or
 * spent (draining is worked out from the world's time, {@link OceanPressure#at}).
 */
public final class TideComponents {

    private static final String OCEAN_PRESSURE_ID = "ocean_pressure";

    private static final Codec<OceanPressure> PRESSURE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("stacks").forGetter(OceanPressure::stacks),
            Codec.LONG.fieldOf("last_gain").forGetter(OceanPressure::lastGain)
    ).apply(instance, OceanPressure::new));

    private static final PacketCodec<RegistryByteBuf, OceanPressure> PRESSURE_PACKET_CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, OceanPressure::stacks,
            PacketCodecs.VAR_LONG, OceanPressure::lastGain,
            OceanPressure::new);

    /** The Tidal Breaker's Ocean Pressure. */
    public static final ComponentType<OceanPressure> OCEAN_PRESSURE = Registry.register(
            Registries.DATA_COMPONENT_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, OCEAN_PRESSURE_ID),
            ComponentType.<OceanPressure>builder()
                    .codec(PRESSURE_CODEC)
                    .packetCodec(PRESSURE_PACKET_CODEC)
                    .build());

    private TideComponents() {
    }

    /** Registers the components (via class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered item component {}", OCEAN_PRESSURE_ID);
    }
}
