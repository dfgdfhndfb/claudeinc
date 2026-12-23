package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Server to client: a moment of the Tidal Breaker ({@link TideStage}) of the player with this network id. Sent once
 * per moment to the player and everyone tracking them; what {@code level}, {@code value} and {@code seed} mean
 * depends on the stage.
 *
 * @param entityId network id of the player wielding the hammer
 * @param stage    index of the {@link TideStage}
 * @param x        where, x
 * @param y        where, y
 * @param z        where, z
 * @param dx       a direction (the stage says which), x
 * @param dy       a direction, y
 * @param dz       a direction, z
 * @param level    a whole number of the stage (a variant, a band, ticks)
 * @param value    a number of the stage (a radius, ticks)
 * @param seed     a seed of the stage (jet or column layout)
 */
public record TidalBreakerPayload(int entityId, int stage, double x, double y, double z, float dx, float dy,
                                  float dz, int level, float value, int seed) implements CustomPayload {

    public static final CustomPayload.Id<TidalBreakerPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "tidal_breaker"));

    public static final PacketCodec<RegistryByteBuf, TidalBreakerPayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeVarInt(payload.entityId);
                buf.writeVarInt(payload.stage);
                buf.writeDouble(payload.x);
                buf.writeDouble(payload.y);
                buf.writeDouble(payload.z);
                buf.writeFloat(payload.dx);
                buf.writeFloat(payload.dy);
                buf.writeFloat(payload.dz);
                buf.writeVarInt(payload.level);
                buf.writeFloat(payload.value);
                buf.writeInt(payload.seed);
            },
            buf -> new TidalBreakerPayload(buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt(),
                    buf.readFloat(), buf.readInt()));

    /** The stage, or null for an unknown index (a newer server). */
    @Nullable
    public TideStage tideStage() {
        return TideStage.byIndex(stage);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
