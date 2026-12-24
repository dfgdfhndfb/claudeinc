package com.example.bubblegun.ranger.net;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.core.ImpactKind;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: what a ranger projectile did ({@link ImpactKind}) and where, so clients play that part of its
 * look. Only a description of what already happened on the server (damage, splits, critters): a handful of numbers,
 * never particles.
 *
 * @param projectile entity id of the projectile
 * @param kind       index of the {@link ImpactKind}
 * @param x          where it happened
 * @param y          where it happened
 * @param z          where it happened
 * @param dirX       the way it faced: its flight, or the surface's normal for a ricochet
 * @param dirY       the way it faced
 * @param dirZ       the way it faced
 * @param target     entity id of the creature struck, or -1
 * @param targetSize the struck creature's larger body side, blocks (0 when none)
 * @param flags      {@link #EXPLODED} and {@link #SPLIT} combined
 */
public record RangerImpactPayload(int projectile, int kind, double x, double y, double z, float dirX, float dirY,
                                  float dirZ, int target, float targetSize, int flags) implements CustomPayload {

    /** The projectile also exploded where it struck. */
    public static final int EXPLODED = 1;
    /** It also split into smaller projectiles where it struck. */
    public static final int SPLIT = 1 << 1;

    public static final CustomPayload.Id<RangerImpactPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "ranger_impact"));

    public static final PacketCodec<RegistryByteBuf, RangerImpactPayload> CODEC = PacketCodec.of(
            RangerImpactPayload::write, RangerImpactPayload::read);

    /** The impact's kind. */
    public ImpactKind impactKind() {
        return ImpactKind.byIndex(kind);
    }

    /** Whether a flag is set. */
    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    private void write(RegistryByteBuf buffer) {
        buffer.writeVarInt(projectile);
        buffer.writeByte(kind);
        buffer.writeDouble(x);
        buffer.writeDouble(y);
        buffer.writeDouble(z);
        buffer.writeFloat(dirX);
        buffer.writeFloat(dirY);
        buffer.writeFloat(dirZ);
        buffer.writeVarInt(target + 1);
        buffer.writeFloat(targetSize);
        buffer.writeByte(flags);
    }

    private static RangerImpactPayload read(RegistryByteBuf buffer) {
        int projectile = buffer.readVarInt();
        int kind = buffer.readUnsignedByte();
        double x = buffer.readDouble();
        double y = buffer.readDouble();
        double z = buffer.readDouble();
        float dirX = buffer.readFloat();
        float dirY = buffer.readFloat();
        float dirZ = buffer.readFloat();
        int target = buffer.readVarInt() - 1;
        float size = buffer.readFloat();
        int flags = buffer.readUnsignedByte();
        return new RangerImpactPayload(projectile, kind, x, y, z, dirX, dirY, dirZ, target, size, flags);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
