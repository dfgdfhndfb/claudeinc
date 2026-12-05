package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: a heavy blow shakes the camera.
 *
 * @param strength 0..2 (already scaled by the camera shake setting)
 */
public record WarriorShakePayload(float strength) implements CustomPayload {

    public static final CustomPayload.Id<WarriorShakePayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "warrior_shake"));

    public static final PacketCodec<RegistryByteBuf, WarriorShakePayload> CODEC = PacketCodec.tuple(
            PacketCodecs.FLOAT, WarriorShakePayload::strength,
            WarriorShakePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
