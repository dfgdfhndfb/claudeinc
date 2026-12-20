package com.example.bubblegun.ultimate.net;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: a player wants something of their ultimate. The server checks everything itself (whether they
 * may, whether it is ready, whether the point is in range and in sight); the client only says what it would like.
 *
 * @param action {@link #CHOOSE}, {@link #CAST} or {@link #CANCEL}
 * @param kind   for {@link #CHOOSE}: index of the chosen {@link com.example.bubblegun.ultimate.core.UltimateKind}
 * @param x      for {@link #CAST}: the point aimed at
 * @param y      for {@link #CAST}: the point aimed at
 * @param z      for {@link #CAST}: the point aimed at
 */
public record UltimateRequestPayload(int action, int kind, double x, double y, double z) implements CustomPayload {

    /** Choose an ultimate (on first join, or later if the server allows it). */
    public static final int CHOOSE = 0;
    /** Use it on a point. */
    public static final int CAST = 1;
    /** Call it off while it is still being prepared. */
    public static final int CANCEL = 2;

    public static final CustomPayload.Id<UltimateRequestPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ultimate_request"));

    public static final PacketCodec<RegistryByteBuf, UltimateRequestPayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeByte(payload.action);
                buf.writeByte(payload.kind);
                buf.writeDouble(payload.x);
                buf.writeDouble(payload.y);
                buf.writeDouble(payload.z);
            },
            buf -> new UltimateRequestPayload(buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble()));

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
