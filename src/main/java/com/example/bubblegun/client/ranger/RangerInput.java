package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.ranger.RangerAttributes;
import com.example.bubblegun.ranger.core.FireController;
import com.example.bubblegun.ranger.core.RangerAction;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.RangerStats;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import com.example.bubblegun.ranger.net.RangerInputPayload;
import com.example.bubblegun.ranger.net.RangerStatePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Turns the local player's input into ranger actions while a ranger weapon is in the main hand: left button fires
 * (held: automatic fire, a draw or a charge; no vanilla attack or mining), right button aims, the ability key
 * (R, shared with the mop) reloads, and the ranger keys switch the fire mode (V), the ammunition (B), inspect the
 * weapon (N) and use its special attack (G).
 *
 * <p>Every action goes to the server ({@link RangerInputPayload}), which decides everything. Meanwhile the client
 * runs its own {@link FireController} for the held weapon with the same inputs and the player's own ranger
 * attributes ({@link RangerAttributes}), so the player sees and hears their
 * shots, draws, reloads and mode switches at once. The prediction never jams (jams are the server's dice) and leaves
 * out the events the server sends the shooter itself ({@link RangerEvent#corrective()}), so nothing plays twice.
 * The server's state ({@link RangerStatePayload}) is the truth: whenever the prediction, at rest, disagrees with it
 * about the magazine or the mode, the prediction starts over from the server's numbers.
 */
@Environment(EnvType.CLIENT)
public final class RangerInput {

    /** The prediction rolls dice that never come up as a jam: jams come from the server. */
    private static final RandomGenerator NEVER_JAMS = () -> -1L;
    /** A disagreement with the server must last this long, at rest, before the prediction starts over. */
    private static final int RESYNC_TICKS = 6;

    private static KeyBinding modeKey;
    private static KeyBinding ammoKey;
    private static KeyBinding inspectKey;
    private static KeyBinding specialKey;

    private static final List<FireController.Output> OUTPUTS = new ArrayList<>();
    @Nullable
    private static RangerHeld.Weapon weapon;
    @Nullable
    private static FireController controller;
    private static RangerStatePayload state = RangerStatePayload.EMPTY;
    private static boolean triggerHeld;
    private static boolean pendingPress;
    private static int heldTicks;
    private static boolean aiming;
    private static boolean reloadDown;
    private static float charge;
    private static float previousCharge;
    private static int disagreement;
    private static boolean stateFresh;
    /** The player entity the prediction belongs to; a new one (respawn, another dimension) starts afresh. */
    @Nullable
    private static ClientPlayerEntity owner;

    private RangerInput() {
    }

    /** Registers the ranger keys. Call once from the client entrypoint. */
    public static void register() {
        modeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.bubblegun.ranger_mode",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.bubblegun"));
        ammoKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.bubblegun.ranger_ammo",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.bubblegun"));
        inspectKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.bubblegun.ranger_inspect",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.bubblegun"));
        specialKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.bubblegun.ranger_special",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.bubblegun"));
    }

    /** The fire mode key, for its name in the HUD. */
    public static KeyBinding modeKey() {
        return modeKey;
    }

    /** The ammunition key, for its name in the HUD. */
    public static KeyBinding ammoKey() {
        return ammoKey;
    }

    /** The special attack key, for its name in the HUD. */
    public static KeyBinding specialKey() {
        return specialKey;
    }

    /** Runs the input and the prediction; called every client tick. */
    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        boolean modePressed = drain(modeKey);
        boolean ammoPressed = drain(ammoKey);
        boolean inspectPressed = drain(inspectKey);
        boolean specialPressed = drain(specialKey);
        if (player == null) {
            reset();
            return;
        }
        if (player != owner) {
            reset();
            owner = player;
        }
        RangerHeld.Weapon held = RangerHeld.held(player);
        if (held != weapon) {
            switchTo(player, held);
        }
        if (held == null || controller == null) {
            return;
        }
        if (client.isPaused()) {
            return;
        }
        boolean free = client.currentScreen == null && !player.isSpectator();
        boolean attack = free && client.options.attackKey.isPressed();
        if ((pendingPress || attack) && !triggerHeld && free) {
            triggerHeld = true;
            heldTicks = 0;
            send(RangerAction.TRIGGER_PRESS, 0);
            if (!state.jammed()) {
                controller.press(NEVER_JAMS, OUTPUTS);
            }
        }
        pendingPress = false;
        if (triggerHeld) {
            heldTicks++;
            if (!attack) {
                triggerHeld = false;
                send(RangerAction.TRIGGER_RELEASE, heldTicks);
                controller.release(heldTicks, NEVER_JAMS, OUTPUTS);
            }
        }
        boolean aim = free && client.options.useKey.isPressed();
        if (aim != aiming) {
            aiming = aim;
            send(aim ? RangerAction.AIM_START : RangerAction.AIM_END, 0);
        }
        boolean reload = free && MopInput.abilityKey().isPressed();
        if (reload && !reloadDown) {
            send(RangerAction.RELOAD, 0);
            if (state.jammed() && !held.spec().directFeed()) {
                // The prediction never jams, so it would not reload; the server clears the jam with a reload.
                dispatch(player, held, RangerEvent.RELOAD_START, 1.0f, 0);
            } else {
                controller.reload(state.reserve(), RangerAttributes.of(player), OUTPUTS);
            }
        }
        reloadDown = reload;
        if (free && modePressed) {
            send(RangerAction.CYCLE_MODE, 0);
            controller.cycleMode(OUTPUTS);
        }
        if (free && ammoPressed) {
            send(RangerAction.CYCLE_AMMO, 0);
            dispatch(player, held, RangerEvent.AMMO_SWITCH, 1.0f, 0);
        }
        if (free && inspectPressed && canInspect(player)) {
            send(RangerAction.INSPECT, 0);
            dispatch(player, held, RangerEvent.INSPECT, 1.0f, 0);
        }
        if (free && specialPressed) {
            send(RangerAction.SPECIAL, 0);
            controller.trySpecial(1.0f, OUTPUTS);
        }
        previousCharge = charge;
        controller.tick(state.reserve(), RangerAttributes.of(player), NEVER_JAMS, OUTPUTS);
        charge = controller.charge();
        flush(player, held);
        RangerFx.updateCharge(player, held, charge);
        resync(player);
    }

    /**
     * Called when the local player attacks. Returns {@code true} while a ranger weapon is held: the press is the
     * trigger (picked up by the next tick even if the button is already up again) and the vanilla attack must not
     * happen.
     */
    public static boolean onAttack(MinecraftClient client) {
        if (client.player == null || RangerHeld.held(client.player) == null) {
            return false;
        }
        pendingPress = true;
        return true;
    }

    /** Whether the local player holds a ranger weapon (vanilla mining and item use are blocked then). */
    public static boolean holding(MinecraftClient client) {
        return client.player != null && RangerHeld.held(client.player) != null;
    }

    /** Takes the player's state from the server. */
    public static void update(RangerStatePayload payload) {
        state = payload;
        stateFresh = true;
    }

    /** The latest state from the server. */
    public static RangerStatePayload state() {
        return state;
    }

    /** Whether the player is holding the aim button with a ranger weapon. */
    public static boolean aiming() {
        return aiming && weapon != null;
    }

    /** The predicted draw or charge between the last two ticks, 0..1. */
    public static float charge(float tickDelta) {
        float delta = Float.isFinite(tickDelta) ? Math.max(0.0f, Math.min(1.0f, tickDelta)) : 1.0f;
        return previousCharge + (charge - previousCharge) * delta;
    }

    /** The prediction of the held weapon, or null (for the HUD). */
    @Nullable
    public static FireController controller() {
        return controller;
    }

    /** Plays an event of the local player's weapon heard from the server (only corrective ones are sent back). */
    public static void corrective(ClientPlayerEntity player, RangerHeld.Weapon held, RangerEvent event, float power,
                                  int variant) {
        if (event == RangerEvent.JAM || event == RangerEvent.RELOAD_END) {
            // The server's truth arrives with its state; let it be applied at once.
            disagreement = RESYNC_TICKS;
        }
        dispatch(player, held, event, power, variant);
    }

    /** Forgets everything (joining a world, a new player entity). */
    public static void reset() {
        weapon = null;
        controller = null;
        state = RangerStatePayload.EMPTY;
        triggerHeld = false;
        pendingPress = false;
        heldTicks = 0;
        aiming = false;
        reloadDown = false;
        charge = 0.0f;
        previousCharge = 0.0f;
        disagreement = 0;
        stateFresh = false;
        owner = null;
    }

    private static void switchTo(ClientPlayerEntity player, @Nullable RangerHeld.Weapon held) {
        if (weapon != null) {
            RangerFx.stopCharge(player);
            if (triggerHeld) {
                send(RangerAction.TRIGGER_RELEASE, heldTicks);
            }
            if (aiming) {
                send(RangerAction.AIM_END, 0);
            }
            RangerAnimations.record(player, weapon, RangerEvent.UNEQUIP, 1.0f, 0, 0);
        }
        weapon = held;
        triggerHeld = false;
        pendingPress = false;
        aiming = false;
        charge = 0.0f;
        previousCharge = 0.0f;
        disagreement = 0;
        stateFresh = false;
        OUTPUTS.clear();
        if (held == null) {
            controller = null;
            return;
        }
        // Until the server tells, the weapon is taken as full and in its first mode.
        controller = new FireController(held.spec(), held.spec().magazine(), 0);
        dispatch(player, held, RangerEvent.EQUIP, 1.0f, 0);
    }

    /** Plays what the prediction did, leaving out what the server will tell the shooter itself. */
    private static void flush(ClientPlayerEntity player, RangerHeld.Weapon held) {
        for (FireController.Output output : OUTPUTS) {
            if (!output.event().corrective()) {
                dispatch(player, held, output.event(), output.power(), output.variant());
            }
        }
        OUTPUTS.clear();
    }

    /** Plays one event of the local player's weapon: its animation, sound, effects and recoil. */
    private static void dispatch(ClientPlayerEntity player, RangerHeld.Weapon held, RangerEvent event, float power,
                                 int variant) {
        int length = event == RangerEvent.RELOAD_START && controller != null ? controller.reloadTotal()
                : held.spec().reloadTicks();
        RangerAnimations.record(player, held, event, power, variant, length);
        RangerAudio.play(player, held, event, power);
        RangerFx.play(player, held, event, power);
        if (event == RangerEvent.FIRE || event == RangerEvent.FIRE_CHARGED || event == RangerEvent.SPECIAL) {
            RangerView.kick(held, event, power);
        }
    }

    /**
     * Starts the prediction over from the server's numbers when, at rest, it disagrees about the magazine or the
     * mode for a while (or at once for the first state after drawing the weapon).
     */
    private static void resync(ClientPlayerEntity player) {
        FireController current = controller;
        RangerHeld.Weapon held = weapon;
        if (current == null || held == null || !stateFresh) {
            return;
        }
        boolean resting = !current.reloading() && !current.charging() && !current.bursting()
                && !current.triggerHeld() && current.cooldownLeft() == 0;
        boolean agrees = current.magazine() == state.magazine() && current.modeIndex() == state.mode();
        if (agrees || !resting) {
            disagreement = 0;
            return;
        }
        disagreement++;
        if (disagreement < RESYNC_TICKS) {
            return;
        }
        disagreement = 0;
        stateFresh = false;
        RangerWeaponSpec spec = held.spec();
        FireController fresh = new FireController(spec, state.magazine(), state.mode());
        // A new controller waits out the drawing delay; the weapon in hand was drawn long ago.
        List<FireController.Output> discarded = new ArrayList<>();
        RangerStats stats = RangerAttributes.of(player);
        for (int tick = 0; tick < spec.equipTicks() && fresh.cooldownLeft() > 0; tick++) {
            fresh.tick(state.reserve(), stats, NEVER_JAMS, discarded);
        }
        controller = fresh;
    }

    private static boolean canInspect(ClientPlayerEntity player) {
        FireController current = controller;
        return current != null && !current.reloading() && !current.charging() && !current.bursting()
                && RangerAnimations.shot(player, 0.0f) == null;
    }

    /** Whether a key was pressed since the last tick (its count is emptied either way, so presses never pile up). */
    private static boolean drain(@Nullable KeyBinding key) {
        boolean pressed = false;
        if (key != null) {
            while (key.wasPressed()) {
                pressed = true;
            }
        }
        return pressed;
    }

    private static void send(RangerAction action, int value) {
        if (ClientPlayNetworking.canSend(RangerInputPayload.ID)) {
            ClientPlayNetworking.send(new RangerInputPayload(action.ordinal(), value));
        }
    }
}
