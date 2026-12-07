package com.example.bubblegun.client.fx.game;

import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.entity.BigBubbleEntity;
import com.example.bubblegun.entity.BubbleProjectileEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;

/**
 * Where the demo effects come from in play, all on the client from what it already sees (so it works on any
 * server): the gun's bubbles trail a glowing ribbon and a few tiny bubbles, and a big bubble that pops nearby
 * bursts with a flash, a shock ring, splashes and a light shake. Game logic is untouched.
 */
@Environment(EnvType.CLIENT)
public final class FxHooks {

    /** The trail behind the gun's bubbles. */
    public static final Identifier TRAIL = BubbleFX.id("bubble_trail");
    /** A big bubble popping. */
    public static final Identifier BIG_POP = BubbleFX.id("big_pop");
    /** How close a big bubble must vanish to count as popping rather than going out of sight, blocks. */
    private static final double POP_RANGE = 48.0;

    private FxHooks() {
    }

    /** Registers the hooks. Call once from the client entrypoint. */
    public static void register() {
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof BubbleProjectileEntity && !(entity instanceof BigBubbleEntity)) {
                BubbleFX.attachAura(entity, TRAIL);
            }
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof BigBubbleEntity && popped(entity)) {
                BubbleFX.spawn(BIG_POP, entity.getPos().add(0.0, entity.getHeight() * 0.5, 0.0));
            }
        });
    }

    /** Whether a big bubble left the world by bursting near the player, not by unloading or leaving view. */
    private static boolean popped(Entity entity) {
        Entity.RemovalReason reason = entity.getRemovalReason();
        if (reason != Entity.RemovalReason.DISCARDED && reason != Entity.RemovalReason.KILLED) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && client.player.squaredDistanceTo(entity) <= POP_RANGE * POP_RANGE;
    }
}
