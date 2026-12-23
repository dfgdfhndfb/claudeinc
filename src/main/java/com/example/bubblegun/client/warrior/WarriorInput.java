package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.warrior.WarriorAction;
import com.example.bubblegun.warrior.WarriorActionPayload;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorStatePayload;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Turns the local player's input into warrior moves: left click runs the weapon's combo (in the air: its air
 * attack; right after a parry: a counter), holding right click charges a heavy attack (released: the charged
 * attack), sneak + right click raises the block, and the ability key (shared with the mop) uses the special.
 *
 * <p>Each move is sent to the server, which decides everything, and starts its animation here at once; the
 * server shows it to other players. The combo timing is predicted here with the same numbers the server uses;
 * cooldowns, momentum and the counter window come from the server ({@link #update}).
 */
@Environment(EnvType.CLIENT)
public final class WarriorInput {

    /** A charge below this is let go without an attack (as on the server). */
    private static final float MIN_CHARGE = 0.2f;

    /** What is held: {@link WarriorAction#CHARGE_START}, {@link WarriorAction#BLOCK_START} or {@code null}. */
    @Nullable
    private static WarriorAction holding;
    private static boolean abilityDown;
    private static int readyAge;
    private static int moveEndAge = -1000;
    private static int comboStep;
    @Nullable
    private static WarriorWeaponItem lastWeapon;
    private static WarriorStatePayload state = new WarriorStatePayload(0.0f, 0, 1, 0, 0);
    private static int stateAge;
    /**
     * The player entity the ages above count by. Respawning (or leaving the End) makes a new one whose age starts
     * over, so the cooldowns are cleared then, or they would wait for the new age to catch up with the old.
     */
    @Nullable
    private static ClientPlayerEntity clockOwner;

    private WarriorInput() {
    }

    /** Registers the input tick. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(WarriorInput::tick);
    }

    /** The latest state from the server. */
    public static WarriorStatePayload state() {
        return state;
    }

    /** Takes the player's state from the server. */
    public static void update(WarriorStatePayload payload) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        state = payload;
        stateAge = player == null ? 0 : player.age;
    }

    /** Ticks until the special is ready, counted down since the last state from the server. */
    public static int specialLeft(ClientPlayerEntity player) {
        return Math.max(0, state.specialLeft() - (player.age - stateAge));
    }

    /** Whether a counter may be struck now. */
    public static boolean counterOpen(ClientPlayerEntity player) {
        return state.counterLeft() - (player.age - stateAge) > 0;
    }

    /**
     * Holds the player's own inputs for {@code ticks} more (a move the server runs on its own, like the Tidal
     * Breaker's World Tidebreaker); a hold already longer is kept.
     */
    public static void holdFor(ClientPlayerEntity player, int ticks) {
        readyAge = Math.max(readyAge, player.age + Math.max(0, ticks));
    }

    /** Ends a hold early (the move it was for was cancelled): inputs are taken again from now. */
    public static void endHold(ClientPlayerEntity player) {
        readyAge = Math.min(readyAge, player.age);
    }

    private static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            holding = null;
            abilityDown = false;
            lastWeapon = null;
            clockOwner = null;
            return;
        }
        if (player != clockOwner) {
            reset();
            clockOwner = player;
        }
        WarriorWeaponItem weapon = WarriorAnimations.held(player);
        if (weapon != lastWeapon) {
            holding = null;
            comboStep = 0;
            lastWeapon = weapon;
            if (weapon != null) {
                WarriorAnimations.play(player, WarriorMove.EQUIP, 1.0f);
                WarriorWeaponSpec.MoveTiming equip = weapon.spec().timing(WarriorMove.EQUIP);
                readyAge = player.age + (equip == null ? 0 : equip.duration());
            }
        }
        if (weapon == null || client.currentScreen != null || player.isSpectator()) {
            if (holding != null) {
                cancel(player);
            }
            abilityDown = false;
            return;
        }
        WarriorWeaponSpec spec = weapon.spec();
        boolean use = client.options.useKey.isPressed();
        if (use && holding == null && player.age >= readyAge) {
            if (player.isSneaking() && spec.block().canBlock()) {
                holding = WarriorAction.BLOCK_START;
                send(WarriorAction.BLOCK_START, null);
                WarriorAnimations.play(player, WarriorMove.BLOCK, 0.0f);
            } else if (!player.isSneaking() && spec.chargeFullTicks() > 0) {
                holding = WarriorAction.CHARGE_START;
                send(WarriorAction.CHARGE_START, null);
                WarriorAnimations.play(player, WarriorMove.CHARGE, 0.0f);
            }
        } else if (!use && holding != null) {
            release(player, spec);
        }
        if (MopInput.abilityKey().isPressed()) {
            if (!abilityDown) {
                abilityDown = true;
                special(player, spec);
            }
        } else {
            abilityDown = false;
        }
    }

    private static void release(ClientPlayerEntity player, WarriorWeaponSpec spec) {
        if (holding == WarriorAction.CHARGE_START) {
            float charge = WarriorAnimations.charge(player, 0.0f);
            send(WarriorAction.CHARGE_RELEASE, null);
            if (charge >= MIN_CHARGE && spec.has(WarriorMove.CHARGED)) {
                start(player, spec, WarriorMove.CHARGED, charge);
            } else {
                WarriorAnimations.play(player, WarriorMove.CANCEL, 0.0f);
            }
        } else if (holding == WarriorAction.BLOCK_START) {
            send(WarriorAction.BLOCK_END, null);
            WarriorAnimations.play(player, WarriorMove.CANCEL, 0.0f);
        }
        holding = null;
    }

    private static void special(ClientPlayerEntity player, WarriorWeaponSpec spec) {
        if (holding != null || !spec.has(WarriorMove.SPECIAL) || player.age < readyAge
                || specialLeft(player) > 0) {
            return;
        }
        send(WarriorAction.SPECIAL, null);
        start(player, spec, WarriorMove.SPECIAL, 1.0f);
        comboStep = 0;
    }

    /**
     * Called when the local player attacks. Returns {@code true} if a warrior weapon took the attack (always
     * while one is held: its moves replace the vanilla attack).
     */
    public static boolean onAttack(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        WarriorWeaponItem weapon = player == null ? null : WarriorAnimations.held(player);
        if (weapon == null) {
            return false;
        }
        if (holding != null) {
            cancel(player);
            return true;
        }
        if (player.age < readyAge || player.isSpectator()) {
            return true;
        }
        WarriorWeaponSpec spec = weapon.spec();
        WarriorMove move;
        if (counterOpen(player) && spec.has(WarriorMove.COUNTER)) {
            move = WarriorMove.COUNTER;
            comboStep = 0;
        } else if (!player.isOnGround() && !player.isClimbing() && !player.isTouchingWater()
                && spec.has(WarriorMove.AIR)) {
            move = WarriorMove.AIR;
            comboStep = 0;
        } else {
            if (player.age - moveEndAge > spec.comboResetTicks()) {
                comboStep = 0;
            }
            move = WarriorMove.comboStep(comboStep);
            comboStep = (comboStep + 1) % spec.comboLength();
        }
        send(WarriorAction.ATTACK, move);
        start(player, spec, move, 1.0f);
        return true;
    }

    private static void start(ClientPlayerEntity player, WarriorWeaponSpec spec, WarriorMove move, float power) {
        WarriorAnimations.play(player, move, power);
        WarriorWeaponSpec.MoveTiming timing = spec.timing(move);
        int duration = timing == null ? 0 : timing.duration();
        readyAge = player.age + duration;
        moveEndAge = player.age + duration;
    }

    private static void cancel(ClientPlayerEntity player) {
        holding = null;
        send(WarriorAction.CANCEL, null);
        WarriorAnimations.play(player, WarriorMove.CANCEL, 0.0f);
    }

    private static void send(WarriorAction action, @Nullable WarriorMove move) {
        if (ClientPlayNetworking.canSend(WarriorActionPayload.ID)) {
            ClientPlayNetworking.send(new WarriorActionPayload(action.ordinal(), move == null ? -1 : move.ordinal()));
        }
    }

    /**
     * Holds the local player's weapon inputs for a number of ticks while the server carries a move on by itself
     * (the Tidal Breaker's World Tidebreaker): attacks are swallowed and no charge, block or special starts until
     * then. A charge or block already held is let go silently; the server has ended it.
     */
    public static void holdFor(ClientPlayerEntity player, int ticks) {
        holding = null;
        readyAge = Math.max(readyAge, player.age + Math.max(0, ticks));
        moveEndAge = readyAge;
        comboStep = 0;
    }

    /** Ends a {@link #holdFor} early (the move was called off): the weapon answers again at once. */
    public static void releaseHold(ClientPlayerEntity player) {
        readyAge = Math.min(readyAge, player.age);
        moveEndAge = Math.min(moveEndAge, player.age);
    }

    /** Clears everything, e.g. when joining a world (ages start over). */
    public static void reset() {
        holding = null;
        abilityDown = false;
        readyAge = 0;
        moveEndAge = -1000;
        comboStep = 0;
        lastWeapon = null;
        state = new WarriorStatePayload(0.0f, 0, 1, 0, 0);
        stateAge = 0;
    }
}
