package com.example.bubblegun.client.fx.game;

import com.example.bubblegun.client.fx.FxCameraShake;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/** Applies the effects' camera shake and field-of-view kicks to the view (from the game renderer mixin). */
@Environment(EnvType.CLIENT)
public final class FxCamera {

    private FxCamera() {
    }

    /** Turns the view by this frame's shake. Called while the world's view is set up. */
    public static void applyShake(MatrixStack matrices) {
        FxEngine engine = FxEngine.get();
        if (!engine.settings().shake()) {
            return;
        }
        FxCameraShake shake = engine.cameraShake();
        if (shake.trauma() <= 0.0f) {
            return;
        }
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(shake.roll()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(shake.pitch()));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(shake.yaw()));
    }

    /**
     * The field of view with this frame's kicks added.
     *
     * @param fov the field of view the game worked out, degrees
     * @return the field of view to use, kept within 1..170 degrees
     */
    public static double adjustFov(double fov) {
        float offset = FxEngine.get().fovOffset();
        if (offset == 0.0f || !Double.isFinite(fov)) {
            return fov;
        }
        return Math.max(1.0, Math.min(170.0, fov + offset));
    }
}
