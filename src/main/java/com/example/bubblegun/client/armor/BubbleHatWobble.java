package com.example.bubblegun.client.armor;

import com.example.bubblegun.armor.SummonerArmorItem;
import com.example.bubblegun.client.anim.motion.HatMotion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Jelly physics of the bubble hats: every creature wearing one gets the three soft springs of
 * {@link HatMotion.Wobble}, driven by how it moves. Running forward makes the bubble lean back, strafing and
 * turning tip it sideways, and jumping or landing squashes and stretches it; after that it wobbles back to rest.
 *
 * <p>Motion is taken from position changes between ticks, which the client knows for every entity it sees.
 */
@Environment(EnvType.CLIENT)
public final class BubbleHatWobble {

    private static final Map<Integer, State> STATES = new HashMap<>();

    private BubbleHatWobble() {
    }

    /** Springs and last facing of one creature. */
    private static final class State {
        private final HatMotion.Wobble wobble = new HatMotion.Wobble();
        private float lastYaw;
        private boolean started;
    }

    /** Current wobble of a creature's bubble hat, all zero for creatures without one. */
    public record Pose(float forwardLean, float sideLean, float squash) {
        public static final Pose REST = new Pose(0.0f, 0.0f, 0.0f);
    }

    /** Starts the simulation. Call once from the client entrypoint. */
    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(BubbleHatWobble::onClientTick);
    }

    /** Whether the creature wears a summoner helmet, i.e. a bubble hat. */
    public static boolean wearsBubbleHat(LivingEntity entity) {
        return bubbleHat(entity) != null;
    }

    /** The bubble hat the creature wears, or {@code null}. */
    @Nullable
    public static SummonerArmorItem bubbleHat(LivingEntity entity) {
        ItemStack head = entity.getEquippedStack(EquipmentSlot.HEAD);
        return head.getItem() instanceof SummonerArmorItem armor && armor.getType() == ArmorItem.Type.HELMET
                ? armor
                : null;
    }

    /** The wobble to draw this frame. */
    public static Pose pose(Entity entity, float tickDelta) {
        State state = STATES.get(entity.getId());
        if (state == null) {
            return Pose.REST;
        }
        return new Pose(state.wobble.forwardLean(tickDelta), state.wobble.sideLean(tickDelta),
                state.wobble.squash(tickDelta));
    }

    private static void onClientTick(MinecraftClient client) {
        if (client.world == null) {
            STATES.clear();
            return;
        }
        Set<Integer> seen = new HashSet<>();
        for (Entity entity : client.world.getEntities()) {
            if (entity instanceof LivingEntity living && wearsBubbleHat(living)) {
                seen.add(entity.getId());
                step(living, STATES.computeIfAbsent(entity.getId(), id -> new State()));
            }
        }
        STATES.keySet().retainAll(seen);
    }

    private static void step(LivingEntity entity, State state) {
        double dx = entity.getX() - entity.prevX;
        double dy = entity.getY() - entity.prevY;
        double dz = entity.getZ() - entity.prevZ;
        float yaw = entity.getBodyYaw();
        float yawRadians = yaw * MathHelper.RADIANS_PER_DEGREE;
        // Facing +z at yaw 0, turning clockwise: forward is (-sin, cos), right is (-cos, -sin).
        double forward = -dx * MathHelper.sin(yawRadians) + dz * MathHelper.cos(yawRadians);
        double side = -dx * MathHelper.cos(yawRadians) - dz * MathHelper.sin(yawRadians);
        if (!state.started) {
            state.started = true;
            state.lastYaw = yaw;
        }
        state.wobble.step(forward, side, dy, MathHelper.wrapDegrees(yaw - state.lastYaw));
        state.lastYaw = yaw;
    }
}
