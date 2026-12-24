package com.example.bubblegun.ranger.net;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.core.RangerEvent;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: a ranger weapon did something ({@link RangerEvent}); clients play its animation, sound, muzzle
 * flash and (for the shooter's own corrective events) its HUD change.
 *
 * @param shooter entity id of the player
 * @param weapon  raw item id of the weapon (its {@code Registries.ITEM} raw id)
 * @param event   index of the {@link RangerEvent}
 * @param power   how strong: draw or charge 0..1 for shots, 1 otherwise
 * @param variant which barrel, chamber or head fired, or the new mode / ammo index; 0 if unused;
 *                {@link #UNPREDICTED} for a shot the shooter's client did not predict
 */
public record RangerEventPayload(int shooter, int weapon, int event, float power, int variant)
        implements CustomPayload {

    /**
     * The variant of an event its shooter's client did not predict (the effects showcase firing for the player):
     * the shooter plays it like everyone else's.
     */
    public static final int UNPREDICTED = -1;

    public static final CustomPayload.Id<RangerEventPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ranger_event"));

    public static final PacketCodec<RegistryByteBuf, RangerEventPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, RangerEventPayload::shooter,
            PacketCodecs.VAR_INT, RangerEventPayload::weapon,
            PacketCodecs.VAR_INT, RangerEventPayload::event,
            PacketCodecs.FLOAT, RangerEventPayload::power,
            PacketCodecs.VAR_INT, RangerEventPayload::variant,
            RangerEventPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
