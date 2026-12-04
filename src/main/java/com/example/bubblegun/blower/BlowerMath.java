package com.example.bubblegun.blower;

import com.example.bubblegun.ModAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Shared geometry of the bubble blower, used by the server (where a released bubble starts) and the client
 * (where the bubble still on the blower is drawn), so both agree.
 *
 * <p>The radius grows smoothly and linearly with the time blown, from {@link BlowerConfig#minRadius()} to
 * {@link BlowerConfig#maxRadius()} over {@link BlowerConfig#growthSeconds()}: with the defaults about 0.14 blocks
 * after half a second (small), 0.23 after one (smallish), 0.4 after two (medium, well above head size), 0.9 after
 * five (large) and 1.75 after ten (giant, three and a half blocks across). The size amulet stretches both the
 * largest radius and the time to reach it, so the growth speed stays the same.
 */
public final class BlowerMath {

    private static final double MOUTH_FORWARD = 0.35;
    private static final double MOUTH_DOWN = 0.12;
    /** The bubble sits on the ring slightly squashed into it. */
    private static final double SEAT = 0.92;
    private static final double RING_GAP = 0.03;
    private static final double TICKS_PER_SECOND = 20.0;

    private BlowerMath() {
    }

    /** The player's bubble size multiplier from amulets. */
    public static double sizeMultiplier(PlayerEntity player) {
        return player.getAttributeValue(ModAttributes.BUBBLE_SIZE);
    }

    /** How far the bubble has grown, 0 (just started) to 1 (as big as it gets). */
    public static double growth(double heldTicks, double sizeMultiplier) {
        BlowerConfig config = BlowerConfig.get();
        double seconds = heldTicks / TICKS_PER_SECOND;
        return MathHelper.clamp(seconds / (config.growthSeconds() * Math.max(0.01, sizeMultiplier)), 0.0, 1.0);
    }

    /** Radius in blocks of a bubble blown for {@code heldTicks} (fractions allowed for smooth drawing). */
    public static double radius(double heldTicks, double sizeMultiplier) {
        BlowerConfig config = BlowerConfig.get();
        double max = config.maxRadius() * sizeMultiplier;
        double min = Math.min(config.minRadius(), max);
        return min + (max - min) * growth(heldTicks, sizeMultiplier);
    }

    /** Where the blower's ring is: just in front of the player's mouth. */
    public static Vec3d mouth(PlayerEntity player, float tickDelta) {
        Vec3d look = player.getRotationVec(tickDelta);
        return player.getCameraPosVec(tickDelta).add(look.multiply(MOUTH_FORWARD)).add(0.0, -MOUTH_DOWN, 0.0);
    }

    /** Centre of a bubble of the given radius sitting on the ring. */
    public static Vec3d bubbleCenter(PlayerEntity player, double radius, float tickDelta) {
        return mouth(player, tickDelta).add(player.getRotationVec(tickDelta).multiply(radius * SEAT + RING_GAP));
    }
}
