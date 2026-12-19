package com.example.bubblegun.ranger.net;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: a moment of a cinematic special attack ({@link SpecialStage}), so clients stage it where and when
 * it happens. A handful of numbers per stage; everything drawn between stages is worked out by the client from
 * them (formations come from the attack's seed, flights from where and how they started).
 *
 * @param attack  the attack's id, unique while the server runs
 * @param kind    index of the {@link SpecialKind}
 * @param stage   index of the {@link SpecialStage}
 * @param shooter entity id of the player using it
 * @param x       the stage's position
 * @param y       the stage's position
 * @param z       the stage's position
 * @param dirX    the stage's direction
 * @param dirY    the stage's direction
 * @param dirZ    the stage's direction
 * @param index   which variant, mode, projectile, pillar or portal (see the stage)
 * @param value   the stage's number: a radius, a size, a seed (see the stage)
 */
public record RangerSpecialPayload(int attack, int kind, int stage, int shooter, double x, double y, double z,
                                   float dirX, float dirY, float dirZ, int index, float value)
        implements CustomPayload {

    public static final CustomPayload.Id<RangerSpecialPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ranger_special"));

    public static final PacketCodec<RegistryByteBuf, RangerSpecialPayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeVarInt(payload.attack);
                buf.writeByte(payload.kind);
                buf.writeByte(payload.stage);
                buf.writeVarInt(payload.shooter);
                buf.writeDouble(payload.x);
                buf.writeDouble(payload.y);
                buf.writeDouble(payload.z);
                buf.writeFloat(payload.dirX);
                buf.writeFloat(payload.dirY);
                buf.writeFloat(payload.dirZ);
                buf.writeVarInt(payload.index);
                buf.writeFloat(payload.value);
            },
            buf -> new RangerSpecialPayload(buf.readVarInt(), buf.readUnsignedByte(), buf.readUnsignedByte(),
                    buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readFloat()));

    /** The attack's kind, or null for an unknown index. */
    public SpecialKind specialKind() {
        return SpecialKind.byIndex(kind);
    }

    /** The stage, or null for an unknown index. */
    public SpecialStage specialStage() {
        return SpecialStage.byIndex(stage);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
