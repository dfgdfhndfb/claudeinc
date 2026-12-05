package com.example.bubblegun.visual;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.ParticleType;

/**
 * A particle type whose particles carry a colour and a size ({@link TintedParticleEffect}), so one sprite serves
 * every hue: sent to clients as two numbers, not as a separate type per colour.
 */
public final class TintedParticleType extends ParticleType<TintedParticleEffect> {

    private final MapCodec<TintedParticleEffect> codec;
    private final PacketCodec<RegistryByteBuf, TintedParticleEffect> packetCodec;

    /** @param alwaysShow whether the particle is shown even far away and when particles are set to minimal */
    public TintedParticleType(boolean alwaysShow) {
        super(alwaysShow);
        this.codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.INT.fieldOf("color").forGetter(TintedParticleEffect::color),
                Codec.FLOAT.optionalFieldOf("scale", 1.0f).forGetter(TintedParticleEffect::scale)
        ).apply(instance, (color, scale) -> new TintedParticleEffect(this, color, scale)));
        this.packetCodec = PacketCodec.tuple(
                PacketCodecs.INTEGER, TintedParticleEffect::color,
                PacketCodecs.FLOAT, TintedParticleEffect::scale,
                (color, scale) -> new TintedParticleEffect(this, color, scale));
    }

    /** A particle of this type in a colour (0xRRGGBB), at its usual size. */
    public TintedParticleEffect of(int color) {
        return new TintedParticleEffect(this, color, 1.0f);
    }

    /** A particle of this type in a colour (0xRRGGBB), {@code scale} times its usual size. */
    public TintedParticleEffect of(int color, float scale) {
        return new TintedParticleEffect(this, color, scale);
    }

    @Override
    public MapCodec<TintedParticleEffect> getCodec() {
        return codec;
    }

    @Override
    public PacketCodec<? super RegistryByteBuf, TintedParticleEffect> getPacketCodec() {
        return packetCodec;
    }
}
