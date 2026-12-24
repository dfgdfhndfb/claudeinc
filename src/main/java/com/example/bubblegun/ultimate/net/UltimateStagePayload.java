package com.example.bubblegun.ultimate.net;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Server to client: a moment of an ultimate ({@link UltimateStage}), for everyone near it. A handful of numbers;
 * the client works the rest out from the timings in the {@link UltimateStage#CAST} stage.
 *
 * <p>For {@link UltimateStage#CAST}, {@code a}..{@code e} carry the timings and sizes the client stages it with: for
 * Bubble Apocalypse the prepare, form and fall ticks, the meteor's height and radius; for Abyssal Singularity the
 * seed, grow, pull and collapse ticks and its radius. Its position is the target point and its direction the
 * horizontal way from the caster to it.
 *
 * @param cast   the cast's id, unique while the server runs
 * @param kind   index of the {@link UltimateKind}
 * @param stage  index of the {@link UltimateStage}
 * @param caster entity id of the caster
 * @param x      the stage's position
 * @param y      the stage's position
 * @param z      the stage's position
 * @param dirX   the stage's direction
 * @param dirY   the stage's direction
 * @param dirZ   the stage's direction
 * @param index  a count, a variant or a seed (see the stage)
 * @param value  a radius, a size or a duration (see the stage)
 */
public record UltimateStagePayload(int cast, int kind, int stage, int caster, double x, double y, double z,
                                   float dirX, float dirY, float dirZ, int index, float value, float a, float b,
                                   float c, float d, float e) implements CustomPayload {

    public static final CustomPayload.Id<UltimateStagePayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ultimate_stage"));

    public static final PacketCodec<RegistryByteBuf, UltimateStagePayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeVarInt(payload.cast);
                buf.writeByte(payload.kind);
                buf.writeByte(payload.stage);
                buf.writeVarInt(payload.caster);
                buf.writeDouble(payload.x);
                buf.writeDouble(payload.y);
                buf.writeDouble(payload.z);
                buf.writeFloat(payload.dirX);
                buf.writeFloat(payload.dirY);
                buf.writeFloat(payload.dirZ);
                buf.writeVarInt(payload.index);
                buf.writeFloat(payload.value);
                boolean timings = payload.stage == UltimateStage.CAST.ordinal();
                buf.writeBoolean(timings);
                if (timings) {
                    buf.writeFloat(payload.a);
                    buf.writeFloat(payload.b);
                    buf.writeFloat(payload.c);
                    buf.writeFloat(payload.d);
                    buf.writeFloat(payload.e);
                }
            },
            buf -> {
                int cast = buf.readVarInt();
                int kind = buf.readUnsignedByte();
                int stage = buf.readUnsignedByte();
                int caster = buf.readVarInt();
                double x = buf.readDouble();
                double y = buf.readDouble();
                double z = buf.readDouble();
                float dirX = buf.readFloat();
                float dirY = buf.readFloat();
                float dirZ = buf.readFloat();
                int index = buf.readVarInt();
                float value = buf.readFloat();
                if (buf.readBoolean()) {
                    return new UltimateStagePayload(cast, kind, stage, caster, x, y, z, dirX, dirY, dirZ, index,
                            value, buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                            buf.readFloat());
                }
                return new UltimateStagePayload(cast, kind, stage, caster, x, y, z, dirX, dirY, dirZ, index, value,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
            });

    /** The ultimate, or null for an unknown index. */
    @Nullable
    public UltimateKind ultimateKind() {
        return UltimateKind.byIndex(kind);
    }

    /** The stage, or null for an unknown index. */
    @Nullable
    public UltimateStage ultimateStage() {
        return UltimateStage.byIndex(stage);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
