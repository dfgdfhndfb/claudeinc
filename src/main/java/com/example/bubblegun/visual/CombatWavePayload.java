package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Server to clients: a wave of force from a warrior move (a slam on the ground, a burst, a spin, a cut of light),
 * for the clients to draw as smooth rings and cuts (see {@link CombatWaves}). One small message per wave.
 *
 * @param kind      what the wave is
 * @param at        its centre (a cut: its start)
 * @param axis      a ring's normal (the way it faces), or a cut's end relative to its start
 * @param radius    how far a ring spreads, or how wide a cut glows, in blocks
 * @param color     its main colour (0xRRGGBB)
 * @param secondary its second colour (0xRRGGBB)
 * @param strength  how strong it is, 0.3 (light) to 2 (a special's finale)
 */
public record CombatWavePayload(CombatWaves.Kind kind, Vec3d at, Vec3d axis, float radius, int color, int secondary,
                                float strength) implements CustomPayload {

    public static final CustomPayload.Id<CombatWavePayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "combat_wave"));

    public static final PacketCodec<RegistryByteBuf, CombatWavePayload> CODEC =
            CustomPayload.codecOf(CombatWavePayload::write, CombatWavePayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeByte(kind.ordinal());
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
        buf.writeFloat((float) axis.x);
        buf.writeFloat((float) axis.y);
        buf.writeFloat((float) axis.z);
        buf.writeFloat(radius);
        buf.writeInt(color);
        buf.writeInt(secondary);
        buf.writeFloat(strength);
    }

    private static CombatWavePayload read(RegistryByteBuf buf) {
        CombatWaves.Kind[] kinds = CombatWaves.Kind.values();
        CombatWaves.Kind kind = kinds[MathHelper.clamp(buf.readByte(), 0, kinds.length - 1)];
        Vec3d at = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
        Vec3d axis = new Vec3d(buf.readFloat(), buf.readFloat(), buf.readFloat());
        float radius = buf.readFloat();
        int color = buf.readInt();
        int secondary = buf.readInt();
        float strength = buf.readFloat();
        return new CombatWavePayload(kind, at, axis, radius, color, secondary, strength);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
