package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: the player wants their warrior weapon to do {@link WarriorAction} number {@code action}.
 *
 * @param action index of the {@link WarriorAction}; unknown values are ignored
 * @param move   for {@link WarriorAction#ATTACK}: index of the {@link WarriorMove} the client plays; else unused
 */
public record WarriorActionPayload(int action, int move) implements CustomPayload {

    public static final CustomPayload.Id<WarriorActionPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "warrior_action"));

    public static final PacketCodec<RegistryByteBuf, WarriorActionPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, WarriorActionPayload::action,
            PacketCodecs.VAR_INT, WarriorActionPayload::move,
            WarriorActionPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
