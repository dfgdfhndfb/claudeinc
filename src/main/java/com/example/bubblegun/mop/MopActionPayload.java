package com.example.bubblegun.mop;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: the player wants the mop to do {@link MopAction} number {@code action}.
 *
 * @param action index of the {@link MopAction}; unknown values are ignored by the server
 */
public record MopActionPayload(int action) implements CustomPayload {

    public static final CustomPayload.Id<MopActionPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "mop_action"));

    public static final PacketCodec<RegistryByteBuf, MopActionPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, MopActionPayload::action,
            MopActionPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
