package com.example.bubblegun.client.mop;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.ModSounds;
import com.example.bubblegun.mop.MopAction;
import com.example.bubblegun.mop.MopActionPayload;
import com.example.bubblegun.mop.MopAnimation;
import com.example.bubblegun.mop.MopConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.hit.HitResult;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Turns the local player's input into mop moves: holding right click charges a thrust (released: thrust), the
 * ability key (R by default) tapped spins a Bubble Sweep and held charges a Soap Strike, and attacking in the
 * air slams (unless aiming at a creature, which stays a normal jump attack). Attacking while charging cancels.
 *
 * <p>Each move is sent to the server, which decides everything, and starts its animation here at once; the
 * server shows it to other players. Cooldowns come from the server ({@link #setCooldowns}).
 */
@Environment(EnvType.CLIENT)
public final class MopInput {

    /** Holding the ability key at least this long charges a Soap Strike instead of a Bubble Sweep. */
    private static final int HOLD_TICKS = 5;

    private static KeyBinding abilityKey;
    /** What is being charged: {@link MopAction#THRUST_START}, {@link MopAction#STRIKE_START} or null. */
    private static MopAction charging;
    private static boolean abilityDown;
    private static int abilityHeldTicks;
    private static int sweepReadyAge;
    private static int sweepTotal = 1;
    private static int strikeReadyAge;
    private static int strikeTotal = 1;
    private static int slamReadyAge;
    /**
     * The player entity the ages above count by. Respawning (or leaving the End) makes a new one whose age starts
     * over, so the cooldowns are cleared then, or they would wait for the new age to catch up with the old.
     */
    @Nullable
    private static ClientPlayerEntity clockOwner;

    private MopInput() {
    }

    /** Registers the key and the input tick. Call once from the client entrypoint. */
    public static void register() {
        abilityKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.bubblegun.mop_ability",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.bubblegun"));
        ClientTickEvents.END_CLIENT_TICK.register(MopInput::tick);
    }

    /** The ability key, for its name in the HUD. */
    public static KeyBinding abilityKey() {
        return abilityKey;
    }

    private static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            charging = null;
            abilityDown = false;
            clockOwner = null;
            return;
        }
        if (player != clockOwner) {
            reset();
            clockOwner = player;
        }
        boolean holding = player.getMainHandStack().isOf(ModItems.BUBBLE_MOP);
        if (!holding || client.currentScreen != null || player.isSpectator()) {
            if (charging != null) {
                cancel(player);
            }
            abilityDown = false;
            return;
        }
        // Right button: thrust.
        boolean use = client.options.useKey.isPressed();
        if (use && charging == null && !abilityDown) {
            charging = MopAction.THRUST_START;
            send(MopAction.THRUST_START);
            MopAnimations.play(player, MopAnimation.THRUST_CHARGE, 0.0f);
        } else if (!use && charging == MopAction.THRUST_START) {
            float charge = MopAnimations.thrustCharge(player, 0.0f);
            charging = null;
            send(MopAction.THRUST_RELEASE);
            MopAnimations.play(player, MopAnimation.THRUST, charge);
        }
        // Ability key: tap for Bubble Sweep, hold for Soap Strike.
        if (abilityKey.isPressed()) {
            if (!abilityDown) {
                abilityDown = true;
                abilityHeldTicks = 0;
            }
            abilityHeldTicks++;
            if (abilityHeldTicks == HOLD_TICKS && charging == null && strikeReady(player)) {
                charging = MopAction.STRIKE_START;
                send(MopAction.STRIKE_START);
                MopAnimations.play(player, MopAnimation.STRIKE_CHARGE, 0.0f);
            }
        } else if (abilityDown) {
            abilityDown = false;
            if (charging == MopAction.STRIKE_START) {
                float charge = Math.max(0.0f, MopAnimations.strikeCharge(player, 0.0f));
                charging = null;
                send(MopAction.STRIKE_RELEASE);
                MopAnimations.play(player, MopAnimation.STRIKE, charge);
                strikeReadyAge = player.age + MopConfig.get().strikeCooldownTicks();
            } else if (abilityHeldTicks < HOLD_TICKS && charging == null && sweepReady(player)
                    && MopAnimations.move(player, MopAnimation.SWEEP, 0.0f) == null) {
                send(MopAction.SWEEP);
                MopAnimations.play(player, MopAnimation.SWEEP, MopConfig.get().sweepTicks());
                sweepReadyAge = player.age + MopConfig.get().sweepCooldownTicks();
            }
        }
        if (MopAnimations.move(player, MopAnimation.SLAM_RAISE, 0.0f) != null && player.isOnGround()) {
            slamReadyAge = player.age + MopConfig.get().slamCooldownTicks();
        }
    }

    /**
     * Called when the local player attacks. Returns {@code true} if the mop used the attack itself (a slam, or
     * cancelling a charge), so the vanilla attack must not happen.
     */
    public static boolean onAttack(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !player.getMainHandStack().isOf(ModItems.BUBBLE_MOP)) {
            return false;
        }
        if (charging != null) {
            cancel(player);
            return true;
        }
        boolean aimingAtCreature = client.crosshairTarget != null
                && client.crosshairTarget.getType() == HitResult.Type.ENTITY;
        if (!player.isOnGround() && !player.isClimbing() && !player.isTouchingWater() && !aimingAtCreature
                && player.age >= slamReadyAge && MopAnimations.move(player, MopAnimation.SLAM_RAISE, 0.0f) == null) {
            send(MopAction.SLAM);
            MopAnimations.play(player, MopAnimation.SLAM_RAISE, 0.0f);
            player.playSound(ModSounds.MOP_SWING, 0.8f, 0.8f);
            return true;
        }
        return false;
    }

    private static void cancel(ClientPlayerEntity player) {
        charging = null;
        send(MopAction.CANCEL);
        MopAnimations.play(player, MopAnimation.CANCEL, 0.0f);
    }

    private static void send(MopAction action) {
        if (ClientPlayNetworking.canSend(MopActionPayload.ID)) {
            ClientPlayNetworking.send(new MopActionPayload(action.ordinal()));
        }
    }

    /** Cooldowns from the server, in ticks from now. */
    public static void setCooldowns(int sweepTicks, int sweepLength, int strikeTicks, int strikeLength) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }
        sweepReadyAge = player.age + sweepTicks;
        sweepTotal = Math.max(1, sweepLength);
        strikeReadyAge = player.age + strikeTicks;
        strikeTotal = Math.max(1, strikeLength);
    }

    private static boolean sweepReady(ClientPlayerEntity player) {
        return player.age >= sweepReadyAge;
    }

    private static boolean strikeReady(ClientPlayerEntity player) {
        return player.age >= strikeReadyAge;
    }

    /** Share of the Bubble Sweep cooldown still to go, 0 when ready. */
    public static float sweepCooldown(ClientPlayerEntity player) {
        return Math.max(0.0f, (sweepReadyAge - player.age) / (float) Math.max(sweepTotal,
                MopConfig.get().sweepCooldownTicks()));
    }

    /** Share of the Soap Strike cooldown still to go, 0 when ready. */
    public static float strikeCooldown(ClientPlayerEntity player) {
        return Math.max(0.0f, (strikeReadyAge - player.age) / (float) Math.max(strikeTotal,
                MopConfig.get().strikeCooldownTicks()));
    }

    /** Clears the cooldowns, e.g. when joining a world (ages start over). */
    public static void reset() {
        charging = null;
        abilityDown = false;
        sweepReadyAge = 0;
        strikeReadyAge = 0;
        slamReadyAge = 0;
    }
}
