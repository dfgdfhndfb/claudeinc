package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.warrior.WeaponMotion;
import com.example.bubblegun.warrior.WarriorWeaponItem;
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
 * A warrior weapon in first person, replacing the vanilla hand animations: held low at the side, reaching forward,
 * so big blades never cover the view at rest; every move is keyframed in the weapon's {@link WeaponMotion} and
 * every switch between moves is smoothed, so the weapon never jumps.
 */
@Environment(EnvType.CLIENT)
public final class WarriorFirstPerson {

    private static final float SIDE_X = 0.56f;
    private static final float LOW_Y = -0.52f;
    private static final float FORWARD_Z = -0.72f;
    private static final float PIXEL = 1.0f / 16.0f;

    private static final Map<AbstractClientPlayerEntity, WarriorPoses.View> VIEWS = new WeakHashMap<>();

    private WarriorFirstPerson() {
    }

    /** Draws a warrior weapon in first person for one hand. */
    public static void render(HeldItemRenderer renderer, AbstractClientPlayerEntity player, float tickDelta,
                              Hand hand, ItemStack item, float equipProgress, MatrixStack matrices,
                              VertexConsumerProvider consumers, int light) {
        boolean rightArm = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        matrices.push();
        matrices.translate(side * SIDE_X, LOW_Y - equipProgress * 0.6f, FORWARD_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(10.0f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 7.0f));
        if (hand == Hand.MAIN_HAND && item.getItem() instanceof WarriorWeaponItem weapon) {
            animate(matrices, player, weapon, tickDelta, side);
        }
        renderer.renderItem(player, item, rightArm ? ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
                : ModelTransformationMode.FIRST_PERSON_LEFT_HAND, !rightArm, matrices, consumers, light);
        matrices.pop();
    }

    private static void animate(MatrixStack matrices, AbstractClientPlayerEntity player, WarriorWeaponItem weapon,
                                float tickDelta, float side) {
        WarriorPoses.View view = VIEWS.get(player);
        if (view == null || view.weapon != weapon) {
            view = new WarriorPoses.View(WeaponMotion.FIRST_PERSON, weapon);
            VIEWS.put(player, view);
        }
        WeaponMotion motion = WeaponMotions.of(weapon);
        WeaponMotion.Input input = WarriorPoses.input(player, weapon, tickDelta, player.limbAnimator.getPos(tickDelta),
                player.limbAnimator.getSpeed(tickDelta));
        motion.firstPerson(input, view.target);
        Pose pose = view.inertializer.update(motion.stateKey(input), view.target, input.time(),
                motion.blendTicks(input));
        int part = WeaponMotion.FIRST_PERSON.part("item");
        matrices.translate(side * pose.get(part, Channel.X) * PIXEL, pose.get(part, Channel.Y) * PIXEL,
                pose.get(part, Channel.Z) * PIXEL);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(side * pose.get(part, Channel.YAW)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(pose.get(part, Channel.PITCH)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(side * pose.get(part, Channel.ROLL)));
    }
}
