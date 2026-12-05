package com.example.bubblegun.client.visual;

import com.example.bubblegun.summon.SpawningCreature;
import com.example.bubblegun.summon.SquashingCreature;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;

/**
 * The size changes every creature renderer of the mod applies on top of its own scale: the springy swelling of a
 * creature appearing ({@link SpawningCreature}) and the squash and wobble of a soft body landing
 * ({@link SquashingCreature}, keeping its volume roughly the same).
 */
@Environment(EnvType.CLIENT)
public final class CreatureScale {

    /** How much a full squash spreads the body sideways... */
    private static final float SPREAD = 0.3f;
    /** ...and flattens it. */
    private static final float FLATTEN = 0.35f;

    private CreatureScale() {
    }

    /** Scales the model of {@code entity} about its feet; call from the renderer's {@code scale}. */
    public static void apply(Entity entity, MatrixStack matrices, float tickDelta) {
        float size = entity instanceof SpawningCreature spawning ? spawning.spawnScale(tickDelta) : 1.0f;
        float squash = entity instanceof SquashingCreature soft ? soft.squash(tickDelta) : 0.0f;
        float side = size * (1.0f + SPREAD * squash);
        matrices.scale(side, size * (1.0f - FLATTEN * squash), side);
    }
}
