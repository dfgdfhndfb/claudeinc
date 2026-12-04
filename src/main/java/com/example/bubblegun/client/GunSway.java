package com.example.bubblegun.client;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.client.anim.motion.GunMotion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Makes the bubble gun in the local player's hand feel heavy, and the soap in its tank slosh.
 *
 * <p>Every client tick the turning speed and the sideways speed of the player drive the damped springs of
 * {@link GunMotion.Sway}:
 * the gun lags behind when the view turns, dips when looking up or down and leans away from a strafe,
 * then settles back. A second, softer spring with little damping is the soap: it is shoved by changes
 * of motion and keeps swinging for a moment after the player stops. The first person transform is applied
 * by {@link GunHandAnimation}; the soap value picks one of the slosh frames of the model through the
 * {@code bubblegun:slosh} item predicate.
 */
@Environment(EnvType.CLIENT)
public final class GunSway {

    /** Predicate value of level soap; the predicate runs from 0 (hard left) to 1 (hard right). */
    public static final float LEVEL_SLOSH = 0.5f;

    private static final GunMotion.Sway SWAY = new GunMotion.Sway();

    private static boolean tracking;
    private static float lastYaw;
    private static float lastPitch;
    private static double lastStrafe;

    private GunSway() {
    }

    /** Starts the simulation. Call once from the client entrypoint. */
    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(GunSway::onClientTick);
    }

    private static void onClientTick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !isHoldingGun(player)) {
            tracking = false;
            SWAY.reset();
            return;
        }

        float yaw = player.getYaw();
        float pitch = player.getPitch();
        double strafe = sidewaysSpeed(player);
        if (!tracking) {
            // First tick with the gun: nothing to compare with yet.
            tracking = true;
            lastYaw = yaw;
            lastPitch = pitch;
            lastStrafe = strafe;
        }
        float turn = MathHelper.wrapDegrees(yaw - lastYaw);
        float tilt = pitch - lastPitch;
        float strafeChange = (float) (strafe - lastStrafe);
        lastYaw = yaw;
        lastPitch = pitch;
        lastStrafe = strafe;

        SWAY.step(turn, tilt, (float) strafe, strafeChange);
    }

    /** Sway angles of the gun, degrees. */
    public record Sway(float yaw, float pitch, float roll) {
        public static final Sway NONE = new Sway(0.0f, 0.0f, 0.0f);
    }

    /**
     * The sway of the gun drawn in first person this frame, or {@link Sway#NONE} for other items.
     *
     * @param tickDelta progress through the current tick, 0 to 1
     */
    public static Sway firstPerson(ItemStack stack, float tickDelta) {
        if (!tracking || !stack.isOf(ModItems.BUBBLE_GUN)) {
            return Sway.NONE;
        }
        return new Sway(SWAY.yaw(tickDelta), SWAY.pitch(tickDelta), SWAY.roll(tickDelta));
    }

    /**
     * Value of the {@code bubblegun:slosh} predicate: 0 for soap thrown hard to the left, 1 for hard right,
     * {@link #LEVEL_SLOSH} for level soap. Only the local player's gun sloshes; everyone else's stays level.
     */
    public static float sloshPredicate(@Nullable LivingEntity holder) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (holder == null || holder != client.player || !tracking) {
            return LEVEL_SLOSH;
        }
        return LEVEL_SLOSH + SWAY.soap(client.getRenderTickCounter().getTickDelta(false)) * LEVEL_SLOSH;
    }

    private static boolean isHoldingGun(ClientPlayerEntity player) {
        return player.getMainHandStack().isOf(ModItems.BUBBLE_GUN) || player.getOffHandStack().isOf(ModItems.BUBBLE_GUN);
    }

    /** Speed to the player's right, in blocks per tick (negative when moving left). */
    private static double sidewaysSpeed(ClientPlayerEntity player) {
        float yawRadians = player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        // The game faces +z at yaw 0 and turns clockwise, so the right-hand side is (-cos, 0, -sin).
        Vec3d right = new Vec3d(-MathHelper.cos(yawRadians), 0.0, -MathHelper.sin(yawRadians));
        return player.getVelocity().dotProduct(right);
    }
}
