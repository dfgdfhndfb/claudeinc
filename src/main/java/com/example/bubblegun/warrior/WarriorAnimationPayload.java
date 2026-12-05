package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the player with this network id plays a warrior move.
 *
 * @param entityId network id of the player
 * @param move     index of the {@link WarriorMove}
 * @param power    the move's power (charge of a charged attack; for a hit flash 1 if perfect)
 */
public record WarriorAnimationPayload(int entityId, int move, float power) implements CustomPayload {

    public static final CustomPayload.Id<WarriorAnimationPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "warrior_animation"));

    public static final PacketCodec<RegistryByteBuf, WarriorAnimationPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, WarriorAnimationPayload::entityId,
            PacketCodecs.VAR_INT, WarriorAnimationPayload::move,
            PacketCodecs.FLOAT, WarriorAnimationPayload::power,
            WarriorAnimationPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
