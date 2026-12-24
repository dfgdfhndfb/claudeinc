package com.example.bubblegun.ranger.net;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.core.RangerAction;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: the player asks their ranger weapon to do {@link RangerAction} number {@code action}.
 *
 * @param action index of the {@link RangerAction}; unknown values are ignored
 * @param value  extra data: for {@link RangerAction#TRIGGER_RELEASE} the draw or charge the client saw, in ticks
 *               (the server trusts its own clock and uses this only to cap it); otherwise 0
 */
public record RangerInputPayload(int action, int value) implements CustomPayload {

    public static final CustomPayload.Id<RangerInputPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ranger_input"));

    public static final PacketCodec<RegistryByteBuf, RangerInputPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, RangerInputPayload::action,
            PacketCodecs.VAR_INT, RangerInputPayload::value,
            RangerInputPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
