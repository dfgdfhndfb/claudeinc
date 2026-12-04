package com.example.bubblegun.client.blower;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.blower.BlowerMath;
import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Inertializer;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.BlowerMotion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;

import java.util.EnumMap;
import java.util.Map;

/**
 * First person animation of the bubble blower ({@link BlowerMotion}): a slow idle bob and sway; while blowing the
 * blower moves to the middle of the view, under the bubble, with small puffs in rhythm, and trembles in the hand
 * once the bubble on it gets big. Raising and lowering are smoothed, also when blowing stops early.
 */
@Environment(EnvType.CLIENT)
public final class BlowerHandAnimation {

    private static final float PIXEL = 1.0f / 16.0f;
    private static final int ITEM = BlowerMotion.FIRST_PERSON.part("item");

    /** Smoothing state of each hand (only the local player is drawn in first person). */
    private static final Map<Hand, Inertializer> SMOOTHING = new EnumMap<>(Hand.class);
    private static final Pose TARGET = new Pose(BlowerMotion.FIRST_PERSON);

    private BlowerHandAnimation() {
    }

    /** Applies the animation right before the held blower is drawn; does nothing for other items. */
    public static void applyFirstPerson(MatrixStack matrices, AbstractClientPlayerEntity player, Hand hand,
                                        ItemStack item, float tickDelta) {
        if (!item.isOf(ModItems.BUBBLE_BLOWER)) {
            SMOOTHING.remove(hand);
            return;
        }
        boolean rightArm = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        boolean blowing = player.isUsingItem() && player.getActiveHand() == hand;
        float held = blowing ? player.getItemUseTime() + tickDelta : 0.0f;
        float growth = blowing ? (float) BlowerMath.growth(held, BlowerMath.sizeMultiplier(player)) : 0.0f;
        BlowerMotion.Input input = new BlowerMotion.Input(blowing, held, growth, player.age + tickDelta,
                0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        BlowerMotion.firstPerson(input, TARGET);
        Inertializer smoothing =
                SMOOTHING.computeIfAbsent(hand, ignored -> new Inertializer(BlowerMotion.FIRST_PERSON));
        Pose pose = smoothing.update(blowing, TARGET, input.time(), BlowerMotion.BLEND_TICKS);
        matrices.translate(side * pose.get(ITEM, Channel.X) * PIXEL, pose.get(ITEM, Channel.Y) * PIXEL,
                pose.get(ITEM, Channel.Z) * PIXEL);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(side * pose.get(ITEM, Channel.YAW)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(pose.get(ITEM, Channel.PITCH)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(side * pose.get(ITEM, Channel.ROLL)));
    }
}
