package com.example.bubblegun.client.armor;

import com.example.bubblegun.armor.SummonerArmorItem;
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
 * Jelly physics of the bubble hats: every creature wearing one gets three soft springs, driven by how it
 * moves. Running forward makes the bubble lean back, strafing and turning tip it sideways, and jumping or landing
 * squashes and stretches it; after that it wobbles back to rest.
 *
 * <p>Motion is taken from position changes between ticks, which the client knows for every entity it sees.
 */
@Environment(EnvType.CLIENT)
public final class BubbleHatWobble {

    /** Lean, in radians, per block per tick of speed. */
    private static final float SPEED_LEAN = 2.0f;
    /** Extra push, per block per tick squared of acceleration. */
    private static final float ACCELERATION_PUSH = 1.5f;
    /** Sideways push per degree of turn per tick. */
    private static final float TURN_PUSH = 0.004f;
    /** Squash push per block per tick squared of vertical acceleration. */
    private static final float SQUASH_PUSH = 2.5f;
    private static final float MAX_LEAN = 0.6f;
    private static final float MAX_SQUASH = 0.3f;
    /** Soft, lightly damped springs: the bubble overshoots and jiggles a few times. */
    private static final float LEAN_STIFFNESS = 0.22f;
    private static final float LEAN_DAMPING = 0.82f;
    private static final float SQUASH_STIFFNESS = 0.3f;
    private static final float SQUASH_DAMPING = 0.78f;

    private static final Map<Integer, State> STATES = new HashMap<>();

    private BubbleHatWobble() {
    }

    /** A damped spring with its previous value for smooth rendering between ticks. */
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

        void step(float target, float push, float limit) {
            previous = value;
            velocity = (velocity + (target - value) * stiffness + push) * damping;
            value = MathHelper.clamp(value + velocity, -limit, limit);
        }

        float get(float tickDelta) {
            return MathHelper.lerp(tickDelta, previous, value);
        }
    }

    /** Springs and last motion of one creature. */
    private static final class State {
        private final Spring forward = new Spring(LEAN_STIFFNESS, LEAN_DAMPING);
        private final Spring side = new Spring(LEAN_STIFFNESS, LEAN_DAMPING);
        private final Spring squash = new Spring(SQUASH_STIFFNESS, SQUASH_DAMPING);
        private double lastForward;
        private double lastSide;
        private double lastVertical;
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
        return new Pose(state.forward.get(tickDelta), state.side.get(tickDelta), state.squash.get(tickDelta));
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
            state.lastForward = forward;
            state.lastSide = side;
            state.lastVertical = dy;
            state.lastYaw = yaw;
        }
        float turn = MathHelper.wrapDegrees(yaw - state.lastYaw);
        float forwardPush = (float) -(forward - state.lastForward) * ACCELERATION_PUSH;
        float sidePush = (float) -(side - state.lastSide) * ACCELERATION_PUSH - turn * TURN_PUSH;
        float squashPush = (float) -(dy - state.lastVertical) * SQUASH_PUSH;

        state.forward.step((float) -forward * SPEED_LEAN, forwardPush, MAX_LEAN);
        state.side.step((float) -side * SPEED_LEAN, sidePush, MAX_LEAN);
        state.squash.step(0.0f, squashPush, MAX_SQUASH);

        state.lastForward = forward;
        state.lastSide = side;
        state.lastVertical = dy;
        state.lastYaw = yaw;
    }
}
