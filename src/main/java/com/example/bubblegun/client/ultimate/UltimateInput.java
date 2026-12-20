package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.net.UltimateRequestPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * The ultimates' keys. Hold the cast key (X) to aim: a marker shows where it will land and how far its blast
 * reaches (red when out of range); let go to cast, or press Esc while aiming to put it away. Sneak + cast key calls
 * off your ultimate while it is still being prepared. The menu key (U) opens the choice screen. During a cutscene
 * the cast key, jump or Esc skip it.
 */
@Environment(EnvType.CLIENT)
public final class UltimateInput {

    private static KeyBinding castKey;
    private static KeyBinding menuKey;
    private static boolean aiming;
    @Nullable
    private static Vec3d aim;
    private static boolean reachable;
    private static boolean jumpWasDown;

    private UltimateInput() {
    }

    /** Registers the keys. Call once from the client entrypoint. */
    static void register() {
        castKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.bubblegun.ultimate_cast",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.bubblegun"));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.bubblegun.ultimate_menu",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_U, "key.categories.bubblegun"));
    }

    /** Reads the keys; call every client tick. */
    static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            aiming = false;
            aim = null;
            return;
        }
        UltimateCutscene cutscene = UltimateCutscene.get();
        if (cutscene.active()) {
            aiming = false;
            aim = null;
            boolean jump = client.options.jumpKey.isPressed();
            if (castKey.wasPressed() || (jump && !jumpWasDown)) {
                cutscene.skip();
            }
            jumpWasDown = jump;
            if (client.currentScreen instanceof GameMenuScreen) {
                client.setScreen(null);
                cutscene.skip();
            }
            drain();
            return;
        }
        while (menuKey.wasPressed()) {
            if (client.currentScreen == null) {
                UltimateClient.openMenu(client, false);
            }
        }
        if (client.currentScreen != null) {
            aiming = false;
            aim = null;
            drain();
            return;
        }
        UltimateKind kind = UltimateClientState.kind();
        boolean pressed = false;
        while (castKey.wasPressed()) {
            pressed = true;
        }
        if (pressed && kind == null) {
            UltimateClient.openMenu(client, false);
            return;
        }
        if (pressed && player.isSneaking() && UltimateClientState.active()) {
            ClientPlayNetworking.send(new UltimateRequestPayload(UltimateRequestPayload.CANCEL, 0, 0.0, 0.0, 0.0));
            return;
        }
        if (kind == null) {
            return;
        }
        if (castKey.isPressed() && !UltimateClientState.active()) {
            aiming = true;
            updateAim(client, player);
        } else if (aiming) {
            aiming = false;
            Vec3d point = aim;
            aim = null;
            if (point != null && reachable) {
                ClientPlayNetworking.send(new UltimateRequestPayload(UltimateRequestPayload.CAST, kind.ordinal(),
                        point.x, point.y, point.z));
            } else if (point != null) {
                player.sendMessage(Text.translatable("ultimate.bubblegun.out_of_range"), true);
            }
        }
    }

    private static void updateAim(MinecraftClient client, ClientPlayerEntity player) {
        float range = Math.max(4.0f, UltimateClientState.range());
        float delta = client.getRenderTickCounter().getTickDelta(true);
        HitResult hit = player.raycast(range * 1.5, delta, false);
        Vec3d eye = player.getCameraPosVec(delta);
        Vec3d point = hit.getType() == HitResult.Type.MISS
                ? eye.add(player.getRotationVec(delta).multiply(range)) : hit.getPos();
        aim = point;
        reachable = hit.getType() != HitResult.Type.MISS && point.distanceTo(eye) <= range;
    }

    private static void drain() {
        while (castKey.wasPressed()) {
            // Taken by the screen or the cutscene.
        }
    }

    /** Where the player is aiming, or null when they are not. */
    @Nullable
    public static Vec3d aimPoint() {
        return aiming ? aim : null;
    }

    /** Whether the aimed point is within range. */
    public static boolean aimReachable() {
        return reachable;
    }

    /** Whether the cast key is held to aim. */
    public static boolean aiming() {
        return aiming && aim != null;
    }

    /** The cast key's name as bound, for hints. */
    public static String castKeyName() {
        return castKey == null ? "X" : castKey.getBoundKeyLocalizedText().getString();
    }

    /** The menu key's name as bound, for hints. */
    public static String menuKeyName() {
        return menuKey == null ? "U" : menuKey.getBoundKeyLocalizedText().getString();
    }
}
