package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to clients: a summoner's orders to their minions changed (see {@link MinionOrders}), for the clients to
 * show them: the strings to the minions, the focused creature, the buff auras.
 *
 * @param playerId   the commanding player
 * @param mode       the minions' mode
 * @param modeTicks  how long the mode lasts
 * @param focusId    the focused creature, or -1
 * @param focusTicks how long the focus lasts
 * @param buffs      the active buffs, one bit per {@link MinionOrders.Buff} ordinal
 * @param buffTicks  how long the longest buff lasts
 */
public record OrdersPayload(int playerId, MinionOrders.Mode mode, int modeTicks, int focusId, int focusTicks,
                            int buffs, int buffTicks) implements CustomPayload {

    public static final CustomPayload.Id<OrdersPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "minion_orders"));

    public static final PacketCodec<RegistryByteBuf, OrdersPayload> CODEC =
            CustomPayload.codecOf(OrdersPayload::write, OrdersPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(playerId);
        buf.writeByte(mode.ordinal());
        buf.writeVarInt(modeTicks);
        buf.writeVarInt(focusId);
        buf.writeVarInt(focusTicks);
        buf.writeByte(buffs);
        buf.writeVarInt(buffTicks);
    }

    private static OrdersPayload read(RegistryByteBuf buf) {
        int playerId = buf.readVarInt();
        MinionOrders.Mode[] modes = MinionOrders.Mode.values();
        int modeIndex = buf.readByte();
        MinionOrders.Mode mode = modeIndex >= 0 && modeIndex < modes.length ? modes[modeIndex] : MinionOrders.Mode.FREE;
        int modeTicks = buf.readVarInt();
        int focusId = buf.readVarInt();
        int focusTicks = buf.readVarInt();
        int buffs = buf.readByte();
        int buffTicks = buf.readVarInt();
        return new OrdersPayload(playerId, mode, modeTicks, focusId, focusTicks, buffs, buffTicks);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    /** Whether a buff is active. */
    public boolean has(MinionOrders.Buff buff) {
        return (buffs & (1 << buff.ordinal())) != 0;
    }
}
