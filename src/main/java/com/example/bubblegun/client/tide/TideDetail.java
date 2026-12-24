package com.example.bubblegun.client.tide;

import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * How much of a tide weapon's look is drawn at a point: the effects quality, the mod's visual intensity
 * ({@code VisualConfig}: low, standard, max) and the distance from the camera, folded into an
 * {@link ExpansionDetail} (shares of pieces, brightness, a budget per pass).
 */
@Environment(EnvType.CLIENT)
public final class TideDetail {

    /** The visual intensity's share of the designed detail: low, standard, max. */
    private static final float LOW = 0.45f;
    private static final float STANDARD = 0.8f;
    private static final float MAX = 1.0f;

    private TideDetail() {
    }

    /** The detail of something at {@code at} seen from the camera, or null beyond {@code reach} blocks. */
    @Nullable
    public static ExpansionDetail at(Vec3d at, double reach) {
        Vec3d camera = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
        double distance = camera.distanceTo(at);
        if (!ExpansionDetail.visible(distance, reach)) {
            return null;
        }
        return ExpansionDetail.of(FxEngine.get().settings().quality(), intensity(), distance, reach);
    }

    /** The visual intensity setting as a share of the designed detail. */
    public static float intensity() {
        return switch (VisualConfig.get().intensity()) {
            case LOW -> LOW;
            case STANDARD -> STANDARD;
            case MAX -> MAX;
        };
    }
}
