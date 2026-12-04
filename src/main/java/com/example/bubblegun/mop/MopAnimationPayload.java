package com.example.bubblegun.mop;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the player with this network id plays a mop animation.
 *
 * @param entityId  network id of the player
 * @param animation index of the {@link MopAnimation}
 * @param power     strength of the animation (charge, combo finisher...), meaning depends on the animation
 */
public record MopAnimationPayload(int entityId, int animation, float power) implements CustomPayload {

    public static final CustomPayload.Id<MopAnimationPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "mop_animation"));

    public static final PacketCodec<RegistryByteBuf, MopAnimationPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, MopAnimationPayload::entityId,
            PacketCodecs.VAR_INT, MopAnimationPayload::animation,
            PacketCodecs.FLOAT, MopAnimationPayload::power,
            MopAnimationPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
