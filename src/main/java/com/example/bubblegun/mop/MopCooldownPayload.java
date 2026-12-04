package com.example.bubblegun.mop;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the player's mop ability cooldowns, for the HUD indicator.
 *
 * @param sweepTicks  ticks until Bubble Sweep is ready, 0 if ready
 * @param sweepTotal  length of that cooldown, for the indicator's fill
 * @param strikeTicks ticks until Soap Strike is ready, 0 if ready
 * @param strikeTotal length of that cooldown
 */
public record MopCooldownPayload(int sweepTicks, int sweepTotal, int strikeTicks, int strikeTotal)
        implements CustomPayload {

    public static final CustomPayload.Id<MopCooldownPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "mop_cooldown"));

    public static final PacketCodec<RegistryByteBuf, MopCooldownPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, MopCooldownPayload::sweepTicks,
            PacketCodecs.VAR_INT, MopCooldownPayload::sweepTotal,
            PacketCodecs.VAR_INT, MopCooldownPayload::strikeTicks,
            PacketCodecs.VAR_INT, MopCooldownPayload::strikeTotal,
            MopCooldownPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
