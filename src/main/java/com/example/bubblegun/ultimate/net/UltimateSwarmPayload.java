package com.example.bubblegun.ultimate.net;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: a burst of the final swarm, the tiniest cascade bubbles. They are not game entities: the client
 * flies each from the burst to where it lands in {@code ticks} and pops it there ({@code bloom_hit}), and the server
 * leaves a droplet puddle on the same spots at the same moment.
 *
 * @param cast    the cast's id
 * @param kind    index of the ultimate
 * @param x       where the burst is
 * @param y       where the burst is
 * @param z       where the burst is
 * @param ticks   how long each flies, ticks
 * @param seed    varies their looks
 * @param landing where they land: x, y, z of each in turn
 */
public record UltimateSwarmPayload(int cast, int kind, double x, double y, double z, int ticks, int seed,
                                   float[] landing) implements CustomPayload {

    /** The most bubbles one burst sends. */
    public static final int MAX_BUBBLES = 16;

    public static final CustomPayload.Id<UltimateSwarmPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ultimate_swarm"));

    public static final PacketCodec<RegistryByteBuf, UltimateSwarmPayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeVarInt(payload.cast);
                buf.writeByte(payload.kind);
                buf.writeDouble(payload.x);
                buf.writeDouble(payload.y);
                buf.writeDouble(payload.z);
                buf.writeVarInt(payload.ticks);
                buf.writeInt(payload.seed);
                int count = Math.min(MAX_BUBBLES, payload.landing.length / 3);
                buf.writeByte(count);
                for (int index = 0; index < count * 3; index++) {
                    buf.writeFloat(payload.landing[index]);
                }
            },
            buf -> {
                int cast = buf.readVarInt();
                int kind = buf.readUnsignedByte();
                double x = buf.readDouble();
                double y = buf.readDouble();
                double z = buf.readDouble();
                int ticks = buf.readVarInt();
                int seed = buf.readInt();
                int count = Math.min(MAX_BUBBLES, buf.readUnsignedByte());
                float[] landing = new float[count * 3];
                for (int index = 0; index < landing.length; index++) {
                    landing[index] = buf.readFloat();
                }
                return new UltimateSwarmPayload(cast, kind, x, y, z, ticks, seed, landing);
            });

    /** How many bubbles. */
    public int count() {
        return landing.length / 3;
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
