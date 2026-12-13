package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.ArmReach;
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

    /** Shoulders in view space for a right-handed holder, blocks (mirrored for the left hand). */
    private static final Vec3 MAIN_SHOULDER = new Vec3(0.44f, -0.72f, 0.14f);
    private static final Vec3 OFF_SHOULDER = new Vec3(-0.46f, -0.74f, 0.12f);
    /** Where the off hand rests, out of view, before it joins a one-handed weapon. */
    private static final Vec3 OFF_REST = new Vec3(-0.5f, -1.1f, -0.25f);
    /** Where the hands hold, in each arm part's own space (pixels from its pivot), as the game's held items. */
    private static final Vec3 RIGHT_HAND = new Vec3(-1.0f, 10.0f, -2.0f);
    private static final Vec3 LEFT_HAND = new Vec3(1.0f, 10.0f, -2.0f);
    /** Arms are drawn at this share of the game's size so they frame the weapon rather than hide it. */
    private static final float ARM_SIZE = 0.8f;
    /** Half the size of the debug markers at grips and hands, blocks. */
    private static final double MARKER = 0.012;
    /** The off arm is not drawn while it is less than this far in. */
    private static final float OFF_HAND_SHOWN = 0.05f;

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
        float side = mirrored ? -1.0f : 1.0f;
        boolean mainIsRight = !mirrored;
        arm(player, model, skin, mainIsRight, mirror(MAIN_SHOULDER, side), mainGrip, matrices, consumers, light);
        if (offGrip != null && offAmount > OFF_HAND_SHOWN) {
            Vec3 grip = mirror(OFF_REST, side).lerp(offGrip, Math.min(1.0f, offAmount));
            arm(player, model, skin, !mainIsRight, mirror(OFF_SHOULDER, side), grip, matrices, consumers, light);
        }
    }

    /** Draws one arm and its sleeve reaching from the shoulder to the grip. */
    private static void arm(AbstractClientPlayerEntity player, PlayerEntityModel<AbstractClientPlayerEntity> model,
                            Identifier skin, boolean right, Vec3 shoulder, Vec3 grip, MatrixStack matrices,
                            VertexConsumerProvider consumers, int light) {
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        ArmReach.Arm placed = ArmReach.reach(shoulder, grip, right ? RIGHT_HAND : LEFT_HAND, ARM_SIZE, Vec3.UP);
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
            marker(matrices, lines, placed.apply(right ? RIGHT_HAND : LEFT_HAND), 1.0f, 0.15f, 0.15f);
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

    private static Vec3 mirror(Vec3 point, float side) {
        return new Vec3(point.x() * side, point.y(), point.z());
    }
}
