package com.example.bubblegun.ultimate.net;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.util.Arrays;

/**
 * Server to client: a batch of planned pieces of a running ultimate that clients cannot work out themselves (they
 * depend on the terrain or on foes): sent once per batch, never per tick. What the numbers mean depends on the
 * ability and the {@code channel}; each ability documents its channels where it sends them (Heaven's Drop's
 * meteors: one record of {@link #METEOR_FIELDS} floats each).
 *
 * @param castId  the cast it belongs to
 * @param kind    the ultimate's index
 * @param channel what the batch holds (the ability's own numbering)
 * @param age     the cast's age when it was planned, ticks (times in the records count from the cast's start)
 * @param values  the records, back to back; at most {@link #MAX_VALUES} numbers
 */
public record UltimatePlanPayload(int castId, int kind, int channel, int age, float[] values)
        implements CustomPayload {

    /** The most numbers one batch carries. */
    public static final int MAX_VALUES = 2048;
    /** Heaven's Drop meteors: x, y, z (where it lands), size class, spawn tick, impact tick, radius, variant. */
    public static final int METEOR_FIELDS = 8;
    /** Heaven's Drop's channel of meteors. */
    public static final int CHANNEL_METEORS = 0;

    public static final CustomPayload.Id<UltimatePlanPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ultimate_plan"));

    public static final PacketCodec<RegistryByteBuf, UltimatePlanPayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeVarInt(payload.castId);
                buf.writeByte(payload.kind);
                buf.writeByte(payload.channel);
                buf.writeVarInt(payload.age);
                int count = Math.min(MAX_VALUES, payload.values.length);
                buf.writeVarInt(count);
                for (int index = 0; index < count; index++) {
                    buf.writeFloat(payload.values[index]);
                }
            },
            buf -> {
                int castId = buf.readVarInt();
                int kind = buf.readUnsignedByte();
                int channel = buf.readUnsignedByte();
                int age = buf.readVarInt();
                int count = buf.readVarInt();
                if (count < 0 || count > MAX_VALUES) {
                    throw new IllegalArgumentException("an ultimate plan of " + count + " numbers");
                }
                float[] values = new float[count];
                for (int index = 0; index < count; index++) {
                    values[index] = buf.readFloat();
                }
                return new UltimatePlanPayload(castId, kind, channel, age, values);
            });

    /** Keeps at most {@link #MAX_VALUES} numbers. */
    public UltimatePlanPayload {
        values = values == null ? new float[0] : values.length > MAX_VALUES ? Arrays.copyOf(values, MAX_VALUES)
                : values;
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
