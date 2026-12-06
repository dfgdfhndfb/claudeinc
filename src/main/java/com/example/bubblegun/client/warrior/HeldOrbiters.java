package com.example.bubblegun.client.warrior;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionf;

/**
 * Little models floating round a held weapon (the Sovereign's crystals, the Conductor's rings): they circle the
 * weapon's length at one point along it, bob and tumble, and shine full bright. Drawn in the weapon's model space.
 */
@Environment(EnvType.CLIENT)
public final class HeldOrbiters {

    private static final float PIXEL = 1.0f / 16.0f;
    /** How fast they circle (radians per tick), how far they bob (pixels) and how fast they tumble. */
    private static final float ORBIT_RATE = 0.05f;
    private static final float BOB = 0.6f;
    private static final float TUMBLE_RATE = 0.07f;

    private HeldOrbiters() {
    }

    /**
     * Draws {@code count} copies of {@code model} circling the weapon.
     *
     * @param radius how far from the weapon's line they circle, pixels
     * @param along  where along the weapon (its model z), pixels
     * @param time   the holder's age, ticks
     */
    public static void draw(String model, int count, float radius, float along, float time, MatrixStack matrices,
                            VertexConsumerProvider consumers) {
        for (int index = 0; index < count; index++) {
            float angle = time * ORBIT_RATE + index * MathHelper.TAU / count;
            float bob = MathHelper.sin(time * 0.1f + index * 1.7f) * BOB;
            matrices.push();
            matrices.translate(MathHelper.cos(angle) * radius * PIXEL, (MathHelper.sin(angle) * radius + bob) * PIXEL,
                    along * PIXEL);
            matrices.multiply(new Quaternionf().rotationZ(angle).rotateX(time * TUMBLE_RATE));
            WarriorModels.draw(model, matrices, consumers, LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    OverlayTexture.DEFAULT_UV);
            matrices.pop();
        }
    }
}
