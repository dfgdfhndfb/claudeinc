package com.example.bubblegun.network;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the entity with this network id is covered with soap solution for this many more ticks.
 *
 * <p>The game only tells a player about their own status effects, so without this message nobody could
 * see the soap film on other players and mobs.
 *
 * @param entityId      network id of the soaped entity
 * @param remainingTicks how long the soap stays on it; 0 means it has just been washed off
 */
public record SoakedPayload(int entityId, int remainingTicks) implements CustomPayload {

    public static final CustomPayload.Id<SoakedPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "soaked"));

    public static final PacketCodec<RegistryByteBuf, SoakedPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, SoakedPayload::entityId,
            PacketCodecs.VAR_INT, SoakedPayload::remainingTicks,
            SoakedPayload::new);

    public SoakedPayload {
        if (remainingTicks < 0) {
            throw new IllegalArgumentException("remainingTicks must not be negative, got " + remainingTicks);
        }
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
