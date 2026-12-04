package com.example.bubblegun.client;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.client.anim.motion.GunMotion;
import com.example.bubblegun.item.BubbleGunItem;
import com.example.bubblegun.item.FireMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;

/**
 * First person recoil of the bubble gun.
 *
 * <p>The client does not get a packet for every shot, but it does get the item cooldown the server
 * starts after each one. A cooldown that starts while the player is not sneaking is a shot
 * (sneaking + use switches the mode, which also starts a short cooldown). From that moment the gun
 * is kicked back and up: once for a single shot, three times for a burst, and hard for the big bubble
 * (drawn by {@link GunHandAnimation}).
 */
@Environment(EnvType.CLIENT)
public final class GunRecoil {

    /** Kick strength per mode (the kick itself is shaped by {@link GunMotion}). */
    private static final float SINGLE_STRENGTH = 1.0f;
    private static final float BURST_STRENGTH = 0.75f;
    private static final float BIG_STRENGTH = 1.6f;

    private static long clientTicks;
    private static boolean wasCoolingDown;
    /** Tick of the last shot, or a negative value if there was none yet. */
    private static long shotTick = -1;
    private static FireMode shotMode = FireMode.SINGLE;
    @Nullable
    private static Hand shotHand;

    private GunRecoil() {
    }

    /** Starts watching the gun cooldown of the local player. Call once from the client entrypoint. */
    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(GunRecoil::onClientTick);
    }

    private static void onClientTick(MinecraftClient client) {
        clientTicks++;
        ClientPlayerEntity player = client.player;
        if (player == null) {
            wasCoolingDown = false;
            shotTick = -1;
            shotHand = null;
            return;
        }

        boolean coolingDown = player.getItemCooldownManager().isCoolingDown(ModItems.BUBBLE_GUN);
        if (coolingDown && !wasCoolingDown && !player.isSneaking()) {
            Hand hand = handHoldingGun(player);
            if (hand != null) {
                shotTick = clientTicks;
                shotHand = hand;
                shotMode = BubbleGunItem.getMode(player.getStackInHand(hand));
            }
        }
        wasCoolingDown = coolingDown;
    }

    /** The last shot as the animation needs it. */
    public record Shot(float age, int kicks, float kickGap, float strength, boolean heavy) {
    }

    /**
     * The recoil of the gun drawn in {@code hand} at this moment, or {@code null} for other items, the other hand,
     * or when the last kick has died out.
     *
     * @param tickDelta progress through the current tick, 0 to 1
     */
    @Nullable
    public static Shot current(Hand hand, ItemStack stack, float tickDelta) {
        if (hand != shotHand || !stack.isOf(ModItems.BUBBLE_GUN) || shotTick < 0) {
            return null;
        }
        float age = (clientTicks - shotTick) + tickDelta;
        Shot shot = switch (shotMode) {
            case SINGLE -> new Shot(age, 1, 0.0f, SINGLE_STRENGTH, false);
            case BIG_BUBBLE -> new Shot(age, 1, 0.0f, BIG_STRENGTH, true);
            case BURST -> new Shot(age, BubbleGunItem.BURST_SHOTS, BubbleGunItem.BURST_INTERVAL_TICKS,
                    BURST_STRENGTH, false);
        };
        return GunMotion.recoilActive(age, shot.kicks(), shot.kickGap(), shot.heavy()) ? shot : null;
    }

    @Nullable
    private static Hand handHoldingGun(ClientPlayerEntity player) {
        for (Hand hand : Hand.values()) {
            if (player.getStackInHand(hand).isOf(ModItems.BUBBLE_GUN)) {
                return hand;
            }
        }
        return null;
    }
}
