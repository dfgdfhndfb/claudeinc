package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the player's own warrior state, for the HUD and the input's cooldowns.
 *
 * @param momentum     Berserker Momentum 0..{@link WarriorCombat#MOMENTUM_MAX}
 * @param specialLeft  ticks until the held weapon's special ability is ready
 * @param specialTotal its full cooldown in ticks (at least 1)
 * @param experience   mastery experience with the held weapon
 * @param counterLeft  ticks left to strike a counter after a parry
 */
public record WarriorStatePayload(float momentum, int specialLeft, int specialTotal, int experience,
                                  int counterLeft) implements CustomPayload {

    public static final CustomPayload.Id<WarriorStatePayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "warrior_state"));

    public static final PacketCodec<RegistryByteBuf, WarriorStatePayload> CODEC = PacketCodec.tuple(
            PacketCodecs.FLOAT, WarriorStatePayload::momentum,
            PacketCodecs.VAR_INT, WarriorStatePayload::specialLeft,
            PacketCodecs.VAR_INT, WarriorStatePayload::specialTotal,
            PacketCodecs.VAR_INT, WarriorStatePayload::experience,
            PacketCodecs.VAR_INT, WarriorStatePayload::counterLeft,
            WarriorStatePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
