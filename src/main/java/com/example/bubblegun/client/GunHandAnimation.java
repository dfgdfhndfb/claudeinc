package com.example.bubblegun.client;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.GunMotion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;

/**
 * Puts the first person motion of the bubble gun ({@link GunMotion}) on the held gun: the sway of
 * {@link GunSway} and the recoil of {@link GunRecoil}.
 */
@Environment(EnvType.CLIENT)
public final class GunHandAnimation {

    private static final float PIXEL = 1.0f / 16.0f;
    private static final int ITEM = GunMotion.FIRST_PERSON.part("item");
    /** Reused every frame; only the render thread draws hands. */
    private static final Pose POSE = new Pose(GunMotion.FIRST_PERSON);

    private GunHandAnimation() {
    }

    /** Applies the motion right before the gun in {@code hand} is drawn; does nothing for other items. */
    public static void applyFirstPerson(MatrixStack matrices, Hand hand, ItemStack stack, float tickDelta) {
        if (!stack.isOf(ModItems.BUBBLE_GUN)) {
            return;
        }
        GunSway.Sway sway = GunSway.firstPerson(stack, tickDelta);
        GunRecoil.Shot shot = GunRecoil.current(hand, stack, tickDelta);
        GunMotion.Input input = shot == null
                ? new GunMotion.Input(sway.yaw(), sway.pitch(), sway.roll(), -1.0f, 0, 0.0f, 0.0f, false)
                : new GunMotion.Input(sway.yaw(), sway.pitch(), sway.roll(), shot.age(), shot.kicks(),
                        shot.kickGap(), shot.strength(), shot.heavy());
        GunMotion.firstPerson(input, POSE);
        matrices.translate(POSE.get(ITEM, Channel.X) * PIXEL, POSE.get(ITEM, Channel.Y) * PIXEL,
                POSE.get(ITEM, Channel.Z) * PIXEL);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(POSE.get(ITEM, Channel.YAW)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(POSE.get(ITEM, Channel.PITCH)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(POSE.get(ITEM, Channel.ROLL)));
    }
}
