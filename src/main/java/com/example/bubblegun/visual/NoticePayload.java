package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;
import net.minecraft.util.Identifier;

/**
 * Server to client: something worth a notice card in the corner of the screen (a toast).
 *
 * @param kind   what happened (decides the card's colours)
 * @param icon   the item shown on the card
 * @param title  the card's first line
 * @param detail the card's second line
 */
public record NoticePayload(Kind kind, ItemStack icon, Text title, Text detail) implements CustomPayload {

    /** What a notice is about. */
    public enum Kind {
        /** A weapon's mastery went up. */
        MASTERY,
        /** A legendary or mythic item was picked up. */
        TREASURE
    }

    public static final CustomPayload.Id<NoticePayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "notice"));

    private static final PacketCodec<ByteBuf, Kind> KIND_CODEC =
            PacketCodecs.indexed(index -> Kind.values()[Math.floorMod(index, Kind.values().length)], Kind::ordinal);

    public static final PacketCodec<RegistryByteBuf, NoticePayload> CODEC = PacketCodec.tuple(
            KIND_CODEC, NoticePayload::kind,
            ItemStack.OPTIONAL_PACKET_CODEC, NoticePayload::icon,
            TextCodecs.REGISTRY_PACKET_CODEC, NoticePayload::title,
            TextCodecs.REGISTRY_PACKET_CODEC, NoticePayload::detail,
            NoticePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
