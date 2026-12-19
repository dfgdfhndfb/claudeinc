package com.example.bubblegun.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.mojang.serialization.Codec;
import net.minecraft.component.ComponentType;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Item data components of ranger weapons: what stays in the weapon when it is put away (rounds loaded, fire mode,
 * picked ammunition). Read by the server when the weapon is drawn and by the client's HUD.
 */
public final class RangerComponents {

    /** Rounds loaded in the magazine. */
    public static final ComponentType<Integer> MAGAZINE = register("ranger_magazine", Codec.INT);
    /** Index of the fire mode in the weapon's {@code RangerWeaponSpec#modes()}. */
    public static final ComponentType<Integer> FIRE_MODE = register("ranger_mode", Codec.INT);
    /** The mode of a weapon's special attack (Gate of Bubbles' volley), switched with sneak + special. */
    public static final ComponentType<Integer> SPECIAL_MODE = register("ranger_special_mode", Codec.INT);
    /** Item id (without the namespace) of the ammunition the player picked, e.g. {@code frost_bubble_ammo}. */
    public static final ComponentType<String> AMMO = Registry.register(Registries.DATA_COMPONENT_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, "ranger_ammo"),
            ComponentType.<String>builder().codec(Codec.STRING).packetCodec(PacketCodecs.STRING).build());

    private RangerComponents() {
    }

    private static ComponentType<Integer> register(String id, Codec<Integer> codec) {
        return Registry.register(Registries.DATA_COMPONENT_TYPE, Identifier.of(BubbleGunMod.MOD_ID, id),
                ComponentType.<Integer>builder().codec(codec).packetCodec(PacketCodecs.VAR_INT).build());
    }

    /** Registers the components (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered ranger item components");
    }
}
