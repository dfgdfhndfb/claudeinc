package com.example.bubblegun.client.geo;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The animation state of every creature drawn with a Bedrock model: its {@link AnimationController}, its
 * {@link AnimationParameters}, its {@link SpringBone}s and how it moved, one per creature and model.
 *
 * <p>States are held weakly by the creature, dropped when it is removed or not drawn for a few seconds, and all
 * dropped when the world changes or the player leaves; a creature that respawns (a new entity) starts afresh. Time
 * moves on once per client tick and never while the game is paused, so nothing twitches in menus.
 */
@Environment(EnvType.CLIENT)
public final class GeoStates {

    /** One tick, seconds. */
    public static final float TICK_SECONDS = 0.05f;
    /** A state not drawn for this many ticks is dropped. */
    private static final int FORGET_TICKS = 100;
    private static final float DEGREES = MathHelper.RADIANS_PER_DEGREE;

    private static final Map<Entity, Map<GeoModel, State>> STATES = new WeakHashMap<>();
    @Nullable
    private static ClientWorld world;
    private static long clock;

    /** The animation state of one creature drawn with one model. */
    public static final class State {
        private final AnimationController controller;
        private final AnimationParameters parameters = new AnimationParameters();
        private final GeoPose pose;
        private final Map<String, SpringBone> springs = new HashMap<>();
        private final List<Spring> springList = new ArrayList<>();
        private final int generation;
        private long lastDrawn;
        private boolean moved;
        private double lastX;
        private double lastY;
        private double lastZ;
        private float lastYaw;

        /** A spring and the bone it hangs on. */
        private record Spring(int bone, SpringBone spring) {
        }

        private State(GeoModel model) {
            this.controller = new AnimationController(model);
            this.pose = new GeoPose(model.boneCount());
            this.generation = GeoResources.generation();
        }

        /** The animations playing. */
        public AnimationController controller() {
            return controller;
        }

        /** The values animations and code follow; speed, time and damage are kept up to date by the ticks. */
        public AnimationParameters parameters() {
            return parameters;
        }

        /**
         * Hangs a spring on a bone (once; asking again changes nothing). A bone the model lacks gets none.
         *
         * @return whether the bone now has a spring
         */
        public boolean spring(String bone, SpringPreset preset) {
            if (springs.containsKey(bone)) {
                return true;
            }
            int index = controller.model().boneIndex(bone);
            if (index < 0) {
                return false;
            }
            SpringBone spring = new SpringBone(preset);
            springs.put(bone, spring);
            springList.add(new Spring(index, spring));
            return true;
        }

        /**
         * The pose for the frame being drawn: the animations at the frame's moment, then the springs on top.
         *
         * @param tickDelta the frame's fraction of the tick (0..1)
         * @return a pose reused by the next call; use it before then
         */
        public GeoPose pose(float tickDelta) {
            lastDrawn = clock;
            float partial = GeoPose.clamp01(tickDelta);
            controller.pose(partial * TICK_SECONDS, parameters, pose);
            for (Spring spring : springList) {
                spring.spring().applyTo(pose, spring.bone(), partial);
            }
            return pose;
        }

        private void tick(Entity entity) {
            double x = entity.getX();
            double y = entity.getY();
            double z = entity.getZ();
            float yaw = entity instanceof LivingEntity living ? living.getHeadYaw() : entity.getYaw();
            if (!moved) {
                moved = true;
                lastX = x;
                lastY = y;
                lastZ = z;
                lastYaw = yaw;
            }
            double dx = (x - lastX) / TICK_SECONDS;
            double dy = (y - lastY) / TICK_SECONDS;
            double dz = (z - lastZ) / TICK_SECONDS;
            float yawRate = MathHelper.wrapDegrees(yaw - lastYaw) * DEGREES / TICK_SECONDS;
            lastX = x;
            lastY = y;
            lastZ = z;
            lastYaw = yaw;
            // Facing +z at yaw 0, turning clockwise: forward is (-sin, cos), right is (-cos, -sin).
            float facing = (entity instanceof LivingEntity living ? living.getBodyYaw() : entity.getYaw()) * DEGREES;
            float forward = (float) (-dx * MathHelper.sin(facing) + dz * MathHelper.cos(facing));
            float side = (float) (-dx * MathHelper.cos(facing) - dz * MathHelper.sin(facing));
            parameters.set(GeoParameter.MOVE_SPEED, (float) Math.sqrt(dx * dx + dz * dz));
            parameters.set(GeoParameter.TIME, entity.age * TICK_SECONDS);
            if (entity instanceof LivingEntity living) {
                parameters.set(GeoParameter.DAMAGE, living.maxHurtTime > 0
                        ? (float) living.hurtTime / living.maxHurtTime : 0.0f);
            }
            controller.tick(TICK_SECONDS, parameters);
            for (Spring spring : springList) {
                spring.spring().step(TICK_SECONDS, forward, side, (float) dy, yawRate);
            }
        }
    }

    private GeoStates() {
    }

    /** Starts the ticks and the cleaning up. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(GeoStates::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> STATES.clear());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> STATES.clear());
    }

    /**
     * The state of a creature drawn with a model, made on first use and made again after the models reload. Call
     * from the render thread.
     */
    public static State of(Entity entity, GeoModel model) {
        Map<GeoModel, State> byModel = STATES.computeIfAbsent(entity, ignored -> new HashMap<>(2));
        State state = byModel.get(model);
        if (state == null || state.generation != GeoResources.generation()) {
            // Models of an older load are dropped with their states.
            byModel.values().removeIf(old -> old.generation != GeoResources.generation());
            state = new State(model);
            state.lastDrawn = clock;
            byModel.put(model, state);
        }
        return state;
    }

    private static void tick(MinecraftClient client) {
        if (client.world != world) {
            world = client.world;
            STATES.clear();
        }
        if (world == null || client.isPaused()) {
            return;
        }
        clock++;
        Iterator<Map.Entry<Entity, Map<GeoModel, State>>> entities = STATES.entrySet().iterator();
        while (entities.hasNext()) {
            Map.Entry<Entity, Map<GeoModel, State>> entry = entities.next();
            Entity entity = entry.getKey();
            if (entity == null || entity.isRemoved()) {
                entities.remove();
                continue;
            }
            entry.getValue().values().removeIf(state -> clock - state.lastDrawn > FORGET_TICKS);
            if (entry.getValue().isEmpty()) {
                entities.remove();
                continue;
            }
            for (State state : entry.getValue().values()) {
                state.tick(entity);
            }
        }
    }
}
