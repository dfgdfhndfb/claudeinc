package com.example.bubblegun.client;

import com.example.bubblegun.ModItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Makes the bubble gun in the local player's hand feel heavy, and the soap in its tank slosh.
 *
 * <p>Every client tick the turning speed and the sideways speed of the player drive damped springs:
 * the gun lags behind when the view turns, dips when looking up or down and leans away from a strafe,
 * then settles back. A second, softer spring with little damping is the soap: it is shoved by changes
 * of motion and keeps swinging for a moment after the player stops. The first person transform is applied
 * by {@code HeldItemRendererMixin}; the soap value picks one of the slosh frames of the model through the
 * {@code bubblegun:slosh} item predicate.
 */
@Environment(EnvType.CLIENT)
public final class GunSway {

    /** How strongly the gun lags behind turning: degrees of sway per degree of turn per tick. */
    private static final float TURN_LAG = 0.45f;
    private static final float PITCH_LAG = 0.35f;
    /** Degrees of lean per block per tick of sideways speed, and per degree per tick of turning. */
    private static final float STRAFE_LEAN = 60.0f;
    private static final float TURN_LEAN = 0.25f;
    /** No sway angle ever goes past this many degrees. */
    private static final float MAX_SWAY_DEGREES = 14.0f;

    /** Gun springs: stiff and well damped, so the gun settles without wobbling. */
    private static final float GUN_STIFFNESS = 0.3f;
    private static final float GUN_DAMPING = 0.55f;
    /** Soap spring: soft and lightly damped, so it keeps swinging for a while. */
    private static final float SOAP_STIFFNESS = 0.18f;
    private static final float SOAP_DAMPING = 0.88f;
    /** How hard changes of motion shove the soap: per block/tick of sideways speed change, per degree of turn. */
    private static final float SOAP_STRAFE_PUSH = 4.0f;
    private static final float SOAP_TURN_PUSH = 0.02f;

    /** Predicate value of level soap; the predicate runs from 0 (hard left) to 1 (hard right). */
    public static final float LEVEL_SLOSH = 0.5f;

    private static final Spring YAW = new Spring(GUN_STIFFNESS, GUN_DAMPING);
    private static final Spring PITCH = new Spring(GUN_STIFFNESS, GUN_DAMPING);
    private static final Spring ROLL = new Spring(GUN_STIFFNESS, GUN_DAMPING);
    private static final Spring SOAP = new Spring(SOAP_STIFFNESS, SOAP_DAMPING);

    private static boolean tracking;
    private static float lastYaw;
    private static float lastPitch;
    private static double lastStrafe;

    private GunSway() {
    }

    /** A damped spring pulled towards a target; keeps its previous value for smooth rendering between ticks. */
    private static final class Spring {
        private final float stiffness;
        private final float damping;
        private float value;
        private float previous;
        private float velocity;

        Spring(float stiffness, float damping) {
            this.stiffness = stiffness;
            this.damping = damping;
        }

        /** Moves one tick towards {@code target}, after an extra {@code push} to the velocity. */
        void step(float target, float push) {
            previous = value;
            velocity = (velocity + (target - value) * stiffness + push) * damping;
            value += velocity;
        }

        void clamp(float limit) {
            value = MathHelper.clamp(value, -limit, limit);
        }

        float get(float tickDelta) {
            return MathHelper.lerp(tickDelta, previous, value);
        }

        void reset() {
            value = 0.0f;
            previous = 0.0f;
            velocity = 0.0f;
        }
    }

    /** Starts the simulation. Call once from the client entrypoint. */
    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(GunSway::onClientTick);
    }

    private static void onClientTick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !isHoldingGun(player)) {
            tracking = false;
            YAW.reset();
            PITCH.reset();
            ROLL.reset();
            SOAP.reset();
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

        // Turning right swings the muzzle left, looking up drops it, strafing right leans it left.
        YAW.step(MathHelper.clamp(turn * TURN_LAG, -MAX_SWAY_DEGREES, MAX_SWAY_DEGREES), 0.0f);
        PITCH.step(MathHelper.clamp(tilt * PITCH_LAG, -MAX_SWAY_DEGREES, MAX_SWAY_DEGREES), 0.0f);
        float lean = (float) strafe * STRAFE_LEAN + turn * TURN_LEAN;
        ROLL.step(MathHelper.clamp(lean, -MAX_SWAY_DEGREES, MAX_SWAY_DEGREES), 0.0f);
        YAW.clamp(MAX_SWAY_DEGREES);
        PITCH.clamp(MAX_SWAY_DEGREES);
        ROLL.clamp(MAX_SWAY_DEGREES);

        // The soap lags the other way: a push to the right throws it to the left wall of the tank.
        SOAP.step(0.0f, -(strafeChange * SOAP_STRAFE_PUSH + turn * SOAP_TURN_PUSH));
        SOAP.clamp(1.0f);
    }

    /**
     * Applies the sway to the gun drawn in first person. Does nothing for other items.
     *
     * @param tickDelta progress through the current tick, 0 to 1
     */
    public static void applyFirstPerson(MatrixStack matrices, ItemStack stack, float tickDelta) {
        if (!tracking || !stack.isOf(ModItems.BUBBLE_GUN)) {
            return;
        }
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(YAW.get(tickDelta)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(PITCH.get(tickDelta)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(ROLL.get(tickDelta)));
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
        return LEVEL_SLOSH + SOAP.get(client.getRenderTickCounter().getTickDelta(false)) * LEVEL_SLOSH;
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
