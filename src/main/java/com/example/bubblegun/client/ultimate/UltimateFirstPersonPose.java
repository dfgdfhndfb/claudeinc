package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.client.vfx.game.VfxDirector;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.MathHelper;

/**
 * First-person counterpart of {@link UltimatePoses}. It moves only a bare arm: an item held in that hand is left
 * untouched, so a weapon never appears to drift away from the player's grip.
 */
@Environment(EnvType.CLIENT)
public final class UltimateFirstPersonPose {

    private UltimateFirstPersonPose() {
    }

    /** Applies a subtle gather-and-open motion to the first-person arm, if that hand is empty. */
    public static void apply(MatrixStack matrices, Arm arm, ClientPlayerEntity player) {
        Arm mainArm = player.getMainArm();
        boolean main = arm == mainArm;
        if (!(main ? player.getMainHandStack() : player.getOffHandStack()).isEmpty()) {
            return;
        }

        float amount = UltimateVfx.get().castingPose(player.getId(), VfxDirector.get().now());
        if (amount <= 0.001f) {
            return;
        }

        float time = VfxDirector.get().now();
        float pulse = MathHelper.sin(time * 8.0f);
        float side = arm == Arm.LEFT ? -1.0f : 1.0f;
        matrices.translate(side * 0.035f * amount, 0.025f * amount, -0.018f * amount);
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(-0.24f * amount + pulse * 0.022f * amount));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(side * 0.075f * amount));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(-side * (0.17f * amount + pulse * 0.018f * amount)));
    }
}
