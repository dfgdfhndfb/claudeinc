package com.example.bubblegun.ranger.net;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the player's own ranger state for the HUD and for local prediction, sent whenever it changes.
 *
 * @param magazine      rounds loaded (bows: 1 when an arrow is available, else 0; crossbows: bolts loaded)
 * @param magazineSize  how many fit (at least 1)
 * @param reserve       compatible rounds of the selected ammunition left in the inventory
 * @param ammo          the selected ammunition's item id ({@code bubblegun:frost_bubble_ammo}), or empty for none
 * @param mode          index of the current fire mode in the held weapon's mode list
 * @param reloadLeft    ticks until the running reload finishes (0 when not reloading)
 * @param reloadTotal   the running reload's full length in ticks (at least 1)
 * @param specialLeft   ticks until the special attack is ready
 * @param specialTotal  its full cooldown in ticks (at least 1)
 * @param energy        the weapon's own gauge 0..1 (heat, stored energy, combo build-up), 0 if it has none
 * @param jammed        whether the weapon is jammed (a reload clears it)
 */
public record RangerStatePayload(int magazine, int magazineSize, int reserve, String ammo, int mode, int reloadLeft,
                                 int reloadTotal, int specialLeft, int specialTotal, float energy, boolean jammed)
        implements CustomPayload {

    public static final CustomPayload.Id<RangerStatePayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ranger_state"));

    /** Nothing held, nothing loaded. */
    public static final RangerStatePayload EMPTY = new RangerStatePayload(0, 1, 0, "", 0, 0, 1, 0, 1, 0.0f, false);

    public static final PacketCodec<RegistryByteBuf, RangerStatePayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeVarInt(payload.magazine);
                buf.writeVarInt(payload.magazineSize);
                buf.writeVarInt(payload.reserve);
                buf.writeString(payload.ammo, 128);
                buf.writeVarInt(payload.mode);
                buf.writeVarInt(payload.reloadLeft);
                buf.writeVarInt(payload.reloadTotal);
                buf.writeVarInt(payload.specialLeft);
                buf.writeVarInt(payload.specialTotal);
                buf.writeFloat(payload.energy);
                buf.writeBoolean(payload.jammed);
            },
            buf -> new RangerStatePayload(buf.readVarInt(), Math.max(1, buf.readVarInt()), buf.readVarInt(),
                    buf.readString(128), buf.readVarInt(), buf.readVarInt(), Math.max(1, buf.readVarInt()),
                    buf.readVarInt(), Math.max(1, buf.readVarInt()), buf.readFloat(), buf.readBoolean()));

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
