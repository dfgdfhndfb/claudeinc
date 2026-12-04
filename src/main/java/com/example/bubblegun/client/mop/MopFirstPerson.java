package com.example.bubblegun.client.mop;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.MopMotion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The mop in first person, replacing the vanilla hand animations: held low at the side with the pole reaching
 * forward and a little inwards, so the head is far ahead and small and never covers the view. The moves are
 * keyframed in {@link MopMotion} and every switch between them is smoothed, so the mop never jumps.
 */
@Environment(EnvType.CLIENT)
public final class MopFirstPerson {

    private static final float SIDE_X = 0.56f;
    private static final float LOW_Y = -0.52f;
    private static final float FORWARD_Z = -0.72f;
    private static final float PIXEL = 1.0f / 16.0f;

    private static final Map<AbstractClientPlayerEntity, MopPoses.View> VIEWS = new WeakHashMap<>();

    private MopFirstPerson() {
    }

    /** Draws the mop in first person for one hand. */
    public static void render(HeldItemRenderer renderer, AbstractClientPlayerEntity player, float tickDelta,
                              Hand hand, float swingProgress, ItemStack item, float equipProgress,
                              MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        boolean rightArm = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        matrices.push();
        matrices.translate(side * SIDE_X, LOW_Y - equipProgress * 0.6f, FORWARD_Z);
        // Pole forward, tip a little up and towards the middle of the view.
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(10.0f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 7.0f));
        if (hand == Hand.MAIN_HAND) {
            animate(matrices, player, tickDelta, swingProgress, side);
        }
        renderer.renderItem(player, item, rightArm ? ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
                : ModelTransformationMode.FIRST_PERSON_LEFT_HAND, !rightArm, matrices, consumers, light);
        matrices.pop();
    }

    private static void animate(MatrixStack matrices, AbstractClientPlayerEntity player, float tickDelta,
                                float swingProgress, float side) {
        MopPoses.View view = VIEWS.computeIfAbsent(player, ignored -> new MopPoses.View(MopMotion.FIRST_PERSON));
        MopMotion.Input input = MopPoses.input(player, tickDelta, 0.0f, 0.0f, swingProgress,
                view.countSwing(swingProgress));
        MopMotion.firstPerson(input, view.target);
        Pose pose = view.inertializer.update(MopMotion.stateKey(input), view.target, input.time(),
                MopMotion.blendTicks(input));
        int item = MopMotion.FIRST_PERSON.part("item");
        matrices.translate(side * pose.get(item, Channel.X) * PIXEL, pose.get(item, Channel.Y) * PIXEL,
                pose.get(item, Channel.Z) * PIXEL);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(side * pose.get(item, Channel.YAW)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(pose.get(item, Channel.PITCH)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(side * pose.get(item, Channel.ROLL)));
    }
}
