package com.example.bubblegun.client;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.item.BubbleGunItem;
import com.example.bubblegun.item.FireMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import org.jetbrains.annotations.Nullable;

/**
 * First person recoil of the bubble gun.
 *
 * <p>The client does not get a packet for every shot, but it does get the item cooldown the server
 * starts after each one. A cooldown that starts while the player is not sneaking is a shot
 * (sneaking + use switches the mode, which also starts a short cooldown). From that moment the gun
 * is kicked back and up: once for a single shot, three times for a burst, and hard for the big bubble.
 */
@Environment(EnvType.CLIENT)
public final class GunRecoil {

    /** Kick strength per mode: how far the gun is pushed back and turned up at the peak. */
    private static final float SINGLE_STRENGTH = 1.0f;
    private static final float BURST_STRENGTH = 0.75f;
    private static final float BIG_STRENGTH = 1.6f;
    /** Ticks for a kick to reach its peak, and the decay time after it. */
    private static final float RISE_TICKS = 1.0f;
    private static final float DECAY_TICKS = 3.0f;
    /** After this many ticks every kick has died out and nothing is computed any more. */
    private static final float ANIMATION_TICKS = 30.0f;
    /** Transform at a kick of 1: blocks back towards the camera, blocks up, degrees of muzzle lift. */
    private static final float BACK_PER_KICK = 0.22f;
    private static final float UP_PER_KICK = 0.04f;
    private static final float LIFT_DEGREES_PER_KICK = 15.0f;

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

    /**
     * Kicks the gun drawn in {@code hand} back and up according to the current recoil.
     * Does nothing for other items, the other hand, or when there is no recoil.
     *
     * @param tickDelta progress through the current tick, 0 to 1
     */
    public static void applyFirstPerson(MatrixStack matrices, Hand hand, ItemStack stack, float tickDelta) {
        if (hand != shotHand || !stack.isOf(ModItems.BUBBLE_GUN)) {
            return;
        }
        float kick = currentKick(tickDelta);
        if (kick <= 0.0f) {
            return;
        }
        matrices.translate(0.0f, UP_PER_KICK * kick, BACK_PER_KICK * kick);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(LIFT_DEGREES_PER_KICK * kick));
    }

    /** Sum of all kicks of the last shot at this moment; 0 when the animation is over. */
    private static float currentKick(float tickDelta) {
        if (shotTick < 0) {
            return 0.0f;
        }
        float age = (clientTicks - shotTick) + tickDelta;
        if (age > ANIMATION_TICKS) {
            return 0.0f;
        }
        return switch (shotMode) {
            case SINGLE -> SINGLE_STRENGTH * kickShape(age);
            case BIG_BUBBLE -> BIG_STRENGTH * kickShape(age);
            case BURST -> {
                float total = 0.0f;
                for (int shot = 0; shot < BubbleGunItem.BURST_SHOTS; shot++) {
                    total += BURST_STRENGTH * kickShape(age - shot * BubbleGunItem.BURST_INTERVAL_TICKS);
                }
                yield total;
            }
        };
    }

    /** One kick over time: a sharp rise to 1, then a smooth return to rest. */
    private static float kickShape(float ticksSinceKick) {
        if (ticksSinceKick < 0.0f) {
            return 0.0f;
        }
        float rise = Math.min(1.0f, ticksSinceKick / RISE_TICKS);
        return rise * (float) Math.exp(-ticksSinceKick / DECAY_TICKS);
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
