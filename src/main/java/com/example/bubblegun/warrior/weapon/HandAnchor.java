package com.example.bubblegun.warrior.weapon;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Where a player's hands are in the world, roughly: a little in front of the body at chest height, to the side of
 * each arm. Thrown weapon parts fly back to it, and chains hang from it.
 */
public final class HandAnchor {

    private static final double FORWARD = 0.45;
    private static final double SIDE = 0.38;
    private static final double BELOW_EYES = 0.5;

    private HandAnchor() {
    }

    /**
     * The hand's position at a moment between ticks.
     *
     * @param offHand   the off hand rather than the main hand
     * @param tickDelta 0..1 between the last tick and this one (1 on the server)
     */
    public static Vec3d hand(PlayerEntity player, boolean offHand, float tickDelta) {
        Vec3d feet = player.getLerpedPos(tickDelta);
        float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, player.prevBodyYaw, player.bodyYaw);
        double yaw = Math.toRadians(bodyYaw);
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        // The player's right, as the model draws it: forward turned a quarter clockwise seen from above.
        double rightX = -forwardZ;
        double rightZ = forwardX;
        boolean rightHand = (player.getMainArm() == Arm.RIGHT) != offHand;
        double side = rightHand ? SIDE : -SIDE;
        double height = player.getEyeY() - player.getY() - BELOW_EYES;
        return new Vec3d(feet.x + forwardX * FORWARD + rightX * side, feet.y + height,
                feet.z + forwardZ * FORWARD + rightZ * side);
    }
}
