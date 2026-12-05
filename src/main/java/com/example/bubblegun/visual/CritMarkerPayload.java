package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the player just landed a critical hit, so the crosshair flashes a crit marker.
 *
 * @param color the marker's colour (0xRRGGBB), the weapon's accent
 */
public record CritMarkerPayload(int color) implements CustomPayload {

    public static final CustomPayload.Id<CritMarkerPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "crit_marker"));

    public static final PacketCodec<RegistryByteBuf, CritMarkerPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER, CritMarkerPayload::color,
            CritMarkerPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
