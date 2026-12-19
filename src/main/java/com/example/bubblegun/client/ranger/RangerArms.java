package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.ArmReach;
import com.example.bubblegun.client.ranger.logic.ArmRig;
import com.example.bubblegun.client.ranger.logic.Vec3;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerModelPart;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/**
 * The player's own arms in first person while a ranger weapon is held: the arm and sleeve of the player's model
 * (with their skin, slim or wide), each pointed from its shoulder, just out of view, at the grip it holds and
 * stretched to reach it ({@link ArmReach}). The main arm holds {@code grip_r}; the off arm holds {@code grip_l}
 * (a bow's string, a rifle's fore-end) or, for a one-handed weapon, joins it only as the weapon is raised to the
 * eye. The model parts are put back as they were after drawing, so the player model is not disturbed. With
 * {@code debugGeoBones} on ({@code config/bubblegun-visuals.json}) each grip gets a green marker and each hand's
 * end a red one: they must be one point.
 */
@Environment(EnvType.CLIENT)
public final class RangerArms {

    /** Half the size of the debug markers at grips and hands, blocks. */
    private static final double MARKER = 0.012;

    private RangerArms() {
    }

    /**
     * Draws the arms.
     *
     * @param matrices  in view space (as the held item is drawn)
     * @param mirrored  whether the main hand is the left
     * @param mainGrip  where the main hand holds, view space
     * @param offGrip   where the off hand holds, view space, or null if the weapon has no second grip
     * @param offAmount how far the off hand has come to its grip, 0 (out of view) .. 1
     */
    public static void draw(AbstractClientPlayerEntity player, MatrixStack matrices,
                            VertexConsumerProvider consumers, int light, boolean mirrored, Vec3 mainGrip,
                            @Nullable Vec3 offGrip, float offAmount) {
        if (player.isInvisible()) {
            return;
        }
        PlayerEntityModel<AbstractClientPlayerEntity> model = model(player);
        if (model == null) {
            return;
        }
        Identifier skin = player.getSkinTextures().texture();
        ArmRig.Arms arms = ArmRig.place(mirrored, mainGrip, offGrip, offAmount);
        arm(player, model, skin, arms.mainRight(), arms.main(), mainGrip, matrices, consumers, light);
        if (arms.off() != null && arms.offTarget() != null) {
            arm(player, model, skin, !arms.mainRight(), arms.off(), arms.offTarget(), matrices, consumers, light);
        }
    }

    /** Draws one placed arm and its sleeve; {@code grip} is only marked in the debug view. */
    private static void arm(AbstractClientPlayerEntity player, PlayerEntityModel<AbstractClientPlayerEntity> model,
                            Identifier skin, boolean right, ArmReach.Arm placed, Vec3 grip, MatrixStack matrices,
                            VertexConsumerProvider consumers, int light) {
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        ModelTransform armTransform = arm.getTransform();
        ModelTransform sleeveTransform = sleeve.getTransform();
        boolean sleeveVisible = sleeve.visible;
        arm.setTransform(ModelTransform.NONE);
        sleeve.setTransform(ModelTransform.NONE);
        sleeve.visible = player.isPartVisible(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
        matrices.push();
        matrices.translate(placed.origin().x(), placed.origin().y(), placed.origin().z());
        matrices.multiply(new Quaternionf(placed.rotation().x(), placed.rotation().y(), placed.rotation().z(),
                placed.rotation().w()));
        matrices.scale(placed.width(), placed.length(), placed.width());
        arm.render(matrices, consumers.getBuffer(RenderLayer.getEntitySolid(skin)), light,
                OverlayTexture.DEFAULT_UV);
        sleeve.render(matrices, consumers.getBuffer(RenderLayer.getEntityTranslucent(skin)), light,
                OverlayTexture.DEFAULT_UV);
        matrices.pop();
        if (VisualConfig.get().debugGeoBones()) {
            // The grip (green) and the hand's end (red) must be one point.
            VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());
            marker(matrices, lines, grip, 0.0f, 1.0f, 0.2f);
            marker(matrices, lines, placed.apply(ArmRig.hand(right)), 1.0f, 0.15f, 0.15f);
        }
        arm.setTransform(armTransform);
        sleeve.setTransform(sleeveTransform);
        sleeve.visible = sleeveVisible;
    }

    /** A small box round a point, for the debug view. */
    private static void marker(MatrixStack matrices, VertexConsumer lines, Vec3 at, float red, float green,
                               float blue) {
        WorldRenderer.drawBox(matrices, lines, at.x() - MARKER, at.y() - MARKER, at.z() - MARKER, at.x() + MARKER,
                at.y() + MARKER, at.z() + MARKER, red, green, blue, 1.0f);
    }

    /** The player's model, or null if the player is drawn by something other than the game's player renderer. */
    @Nullable
    private static PlayerEntityModel<AbstractClientPlayerEntity> model(AbstractClientPlayerEntity player) {
        EntityRenderer<? super AbstractClientPlayerEntity> renderer = MinecraftClient.getInstance()
                .getEntityRenderDispatcher().getRenderer(player);
        return renderer instanceof PlayerEntityRenderer playerRenderer ? playerRenderer.getModel() : null;
    }
}
