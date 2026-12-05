package com.example.bubblegun.client.warrior;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Heavy Weapon Impact: a short camera shake when a heavy blow lands. The strength comes from the server (already
 * scaled by the camera shake setting); the shake decays over a few ticks and is a small roll and pitch wobble,
 * so it adds weight without making anyone seasick.
 */
@Environment(EnvType.CLIENT)
public final class WarriorCameraShake {

    private static final float DECAY_TICKS = 8.0f;
    private static final float MAX_DEGREES = 2.2f;

    private static float strength;
    private static float startAge;

    private WarriorCameraShake() {
    }

    /** Starts a shake (a stronger one replaces a weaker one still running). */
    public static void start(float newStrength) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return;
        }
        float age = client.player.age;
        if (newStrength >= current(age)) {
            strength = newStrength;
            startAge = age;
        }
    }

    private static float current(float age) {
        float progress = (age - startAge) / DECAY_TICKS;
        return progress >= 1.0f || progress < 0.0f ? 0.0f : strength * (1.0f - progress) * (1.0f - progress);
    }

    /** Applies the shake to the view; called while the world's view is set up. */
    public static void apply(MatrixStack matrices, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return;
        }
        float age = client.player.age + tickDelta;
        float amount = current(age);
        if (amount <= 0.0f) {
            return;
        }
        float degrees = Math.min(MAX_DEGREES, amount * MAX_DEGREES);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) Math.sin(age * 3.1f) * degrees));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) Math.sin(age * 2.3f + 1.0f) * degrees * 0.6f));
    }

    /** Stops any shake, e.g. when joining a world. */
    public static void reset() {
        strength = 0.0f;
    }
}
