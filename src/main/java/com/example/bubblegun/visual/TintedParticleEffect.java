package com.example.bubblegun.visual;

import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;

/**
 * A particle of the mod coloured on the spot: one of the white or grey sprites (magic sparks, runes, rings,
 * shards, smoke, glowing bubbles) tinted with {@code color} (0xRRGGBB) and drawn {@code scale} times its usual size.
 */
public record TintedParticleEffect(TintedParticleType type, int color, float scale) implements ParticleEffect {

    /** Largest size multiplier accepted (anything bigger is clamped). */
    public static final float MAX_SCALE = 8.0f;

    public TintedParticleEffect {
        color &= 0xFFFFFF;
        scale = Math.max(0.05f, Math.min(MAX_SCALE, scale));
    }

    @Override
    public ParticleType<?> getType() {
        return type;
    }

    /** Red component, 0..1. */
    public float red() {
        return ((color >> 16) & 0xFF) / 255.0f;
    }

    /** Green component, 0..1. */
    public float green() {
        return ((color >> 8) & 0xFF) / 255.0f;
    }

    /** Blue component, 0..1. */
    public float blue() {
        return (color & 0xFF) / 255.0f;
    }
}
