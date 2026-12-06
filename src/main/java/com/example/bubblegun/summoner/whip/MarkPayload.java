package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to clients: the marks a creature wears now (an empty list when the last one ran out), for the clients
 * to draw over it. Sent whenever they change.
 *
 * @param entityId the marked creature
 * @param marks    its marks
 */
public record MarkPayload(int entityId, List<Entry> marks) implements CustomPayload {

    /** The most marks read from one message (more than any creature can wear). */
    private static final int MAX_ENTRIES = 8;

    public static final CustomPayload.Id<MarkPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "minion_marks"));

    public static final PacketCodec<RegistryByteBuf, MarkPayload> CODEC =
            CustomPayload.codecOf(MarkPayload::write, MarkPayload::read);

    /**
     * One mark.
     *
     * @param type      what mark
     * @param ticksLeft how long it still lasts
     * @param stacks    its stacks
     */
    public record Entry(MarkType type, int ticksLeft, int stacks) {
    }

    public MarkPayload {
        marks = List.copyOf(marks);
    }

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeVarInt(marks.size());
        for (Entry entry : marks) {
            buf.writeVarInt(entry.type().ordinal());
            buf.writeVarInt(entry.ticksLeft());
            buf.writeVarInt(entry.stacks());
        }
    }

    private static MarkPayload read(RegistryByteBuf buf) {
        int entityId = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new IllegalArgumentException("bad mark count " + count);
        }
        List<Entry> marks = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            MarkType type = MarkType.byOrdinal(buf.readVarInt());
            int ticksLeft = buf.readVarInt();
            int stacks = buf.readVarInt();
            if (type != null) {
                marks.add(new Entry(type, ticksLeft, stacks));
            }
        }
        return new MarkPayload(entityId, marks);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
