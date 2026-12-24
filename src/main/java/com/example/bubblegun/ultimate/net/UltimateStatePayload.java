package com.example.bubblegun.ultimate.net;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the player's own ultimate, sent when they join, choose, cast, and whenever it changes.
 *
 * @param kind      index of the chosen ultimate, -1 if none
 * @param left      ticks until it is ready
 * @param cooldown  the whole cooldown, ticks (for the indicator)
 * @param active    whether one of theirs is running now
 * @param openMenu  whether the client should open the choice screen (first join, or asked for)
 * @param rechoose  whether the server lets them switch to the other one
 * @param range     how far they may cast the chosen one, blocks
 * @param radius    how far its blast reaches, blocks (for the aiming marker)
 * @param available the ultimates they may choose, a mask of {@code UltimateKind.bit()} (sealed ones are not in it)
 */
public record UltimateStatePayload(int kind, int left, int cooldown, boolean active, boolean openMenu,
                                   boolean rechoose, float range, float radius, int available)
        implements CustomPayload {

    public static final CustomPayload.Id<UltimateStatePayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ultimate_state"));

    public static final PacketCodec<RegistryByteBuf, UltimateStatePayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeByte(payload.kind + 1);
                buf.writeVarInt(payload.left);
                buf.writeVarInt(payload.cooldown);
                buf.writeBoolean(payload.active);
                buf.writeBoolean(payload.openMenu);
                buf.writeBoolean(payload.rechoose);
                buf.writeFloat(payload.range);
                buf.writeFloat(payload.radius);
                buf.writeVarInt(payload.available);
            },
            buf -> new UltimateStatePayload(buf.readUnsignedByte() - 1, buf.readVarInt(), buf.readVarInt(),
                    buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readFloat(), buf.readFloat(),
                    buf.readVarInt()));

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
