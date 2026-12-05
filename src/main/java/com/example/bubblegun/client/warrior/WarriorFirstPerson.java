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
 * every switch between moves is smoothed, so the weapon never jumps. A paired weapon's second half is drawn in the
 * other hand from the same pose (the game draws the main hand first).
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

    /**
     * Draws a warrior weapon in first person for one hand; for the off hand of a paired weapon held in the main
     * hand, pass the main hand's weapon.
     */
    public static void render(HeldItemRenderer renderer, AbstractClientPlayerEntity player, float tickDelta,
                              Hand hand, ItemStack item, float equipProgress, MatrixStack matrices,
                              VertexConsumerProvider consumers, int light) {
        boolean rightArm = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        matrices.push();
        matrices.translate(side * SIDE_X, LOW_Y - equipProgress * 0.6f, FORWARD_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(10.0f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 7.0f));
        if (item.getItem() instanceof WarriorWeaponItem weapon) {
            if (hand == Hand.MAIN_HAND) {
                place(matrices, animate(player, weapon, tickDelta), WeaponMotion.FIRST_PERSON.part("item"), side);
            } else if (weapon.spec().paired()) {
                WarriorPoses.View view = VIEWS.get(player);
                if (view != null && view.weapon == weapon) {
                    place(matrices, view.last, WeaponMotion.FIRST_PERSON.part("off_item"), side);
                }
            }
            // Big weapons are drawn smaller in first person, about the grip, so they frame the view.
            float scale = WeaponMotions.of(weapon).firstPersonScale();
            matrices.scale(scale, scale, scale);
        }
        renderer.renderItem(player, item, rightArm ? ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
                : ModelTransformationMode.FIRST_PERSON_LEFT_HAND, !rightArm, matrices, consumers, light);
        matrices.pop();
    }

    /** This frame's first person pose of the player's weapon. */
    private static Pose animate(AbstractClientPlayerEntity player, WarriorWeaponItem weapon, float tickDelta) {
        WarriorPoses.View view = VIEWS.get(player);
        if (view == null || view.weapon != weapon) {
            view = new WarriorPoses.View(WeaponMotion.FIRST_PERSON, weapon);
            VIEWS.put(player, view);
        }
        WeaponMotion motion = WeaponMotions.of(weapon);
        WeaponMotion.Input input = WarriorPoses.input(player, weapon, tickDelta, player.limbAnimator.getPos(tickDelta),
                player.limbAnimator.getSpeed(tickDelta));
        motion.firstPerson(input, view.target);
        view.last = view.inertializer.update(motion.stateKey(input), view.target, input.time(),
                motion.blendTicks(input));
        return view.last;
    }

    /** Moves the weapon of one hand to its part of the pose (mirrored for the left hand). */
    private static void place(MatrixStack matrices, Pose pose, int part, float side) {
        matrices.translate(side * pose.get(part, Channel.X) * PIXEL, pose.get(part, Channel.Y) * PIXEL,
                pose.get(part, Channel.Z) * PIXEL);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(side * pose.get(part, Channel.YAW)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(pose.get(part, Channel.PITCH)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(side * pose.get(part, Channel.ROLL)));
    }
}
