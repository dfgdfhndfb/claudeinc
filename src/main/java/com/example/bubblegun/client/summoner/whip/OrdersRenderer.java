package com.example.bubblegun.client.summoner.whip;

import com.example.bubblegun.client.slash.EffectMesh;
import com.example.bubblegun.client.slash.SlashLayers;
import com.example.bubblegun.client.slash.SlashTextures;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summoner.whip.MinionOrders;
import com.example.bubblegun.summoner.whip.OrdersPayload;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Shows the orders summoners give their minions ({@link OrdersPayload}), for everyone near them to see:
 *
 * <ul>
 *   <li>strings of light from the summoner's hand to each of their minions while an order stands, bright when
 *       it is given (in the order's colour);</li>
 *   <li>the focus: a turning reticle over the chosen creature and two rings round its feet;</li>
 *   <li>the mode: a ring round the summoner as wide as the guard's reach, the formation's ring, or a ring
 *       drawing in while the minions are called back;</li>
 *   <li>buffs: a ring of the buff's colour under every minion and sparks rising off it.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class OrdersRenderer {

    private static final int FOCUS_COLOR = 0xFFD45A;
    private static final int GUARD_COLOR = 0x6ED8FF;
    private static final int RETURN_COLOR = 0xD8F4FF;
    private static final int FORMATION_COLOR = 0xFF9AC8;
    /** The buffs' colours, in {@link MinionOrders.Buff} order. */
    private static final int[] BUFF_COLORS = {0xFF5A4A, 0xFFD24A, 0x6AF0FF, 0xFF7AE0};
    /** How far from a summoner their minions are looked for. */
    private static final double MINION_RANGE = 32.0;
    /** How long an order shows brightly after it is given, and how long the strings linger after it ends. */
    private static final float FLARE_TICKS = 20.0f;
    private static final float STRING_WIDTH = 0.045f;
    private static final int STRING_POINTS = 10;
    private static final int RING_SEGMENTS = 40;
    private static final float RETICLE_HALF = 0.3f;
    private static final float SPARK_CHANCE = 0.3f;

    /** One summoner's orders as last heard, in world ticks. */
    private record Orders(MinionOrders.Mode mode, long modeUntil, int focusId, long focusUntil, int buffs,
                          long buffUntil, long changedAt) {

        boolean modeActive(double time) {
            return mode != MinionOrders.Mode.FREE && modeUntil > time;
        }

        boolean focusActive(double time) {
            return focusId >= 0 && focusUntil > time;
        }

        boolean buffsActive(double time) {
            return buffs != 0 && buffUntil > time;
        }

        boolean anyActive(double time) {
            return modeActive(time) || focusActive(time) || buffsActive(time);
        }

        /** The colour of the order that stands: the mode's, else the focus's gold, else the first buff's. */
        int color(double time) {
            if (modeActive(time)) {
                return switch (mode) {
                    case GUARD -> GUARD_COLOR;
                    case RETURN -> RETURN_COLOR;
                    case FORMATION -> FORMATION_COLOR;
                    case FREE -> FOCUS_COLOR;
                };
            }
            if (focusActive(time) || !buffsActive(time)) {
                return FOCUS_COLOR;
            }
            return buffColor(buffs);
        }
    }

    /** A summoner to draw this frame, with their minions near them. */
    private record Commander(PlayerEntity player, Orders orders, List<MinionEntity> minions) {
    }

    private static final Map<Integer, Orders> ORDERS = new HashMap<>();

    private OrdersRenderer() {
    }

    /** Listens for orders and shows them. Call once from the client entrypoint. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(OrdersPayload.ID, (payload, context) -> update(payload));
        WorldRenderEvents.AFTER_ENTITIES.register(OrdersRenderer::render);
        ClientTickEvents.END_CLIENT_TICK.register(OrdersRenderer::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ORDERS.clear());
    }

    private static void update(OrdersPayload payload) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null) {
            return;
        }
        long now = world.getTime();
        ORDERS.put(payload.playerId(), new Orders(payload.mode(), now + payload.modeTicks(), payload.focusId(),
                now + payload.focusTicks(), payload.buffs(), now + payload.buffTicks(), now));
    }

    /** The colour of the first active buff in a buff bit set. */
    private static int buffColor(int buffs) {
        for (int index = 0; index < BUFF_COLORS.length; index++) {
            if ((buffs & (1 << index)) != 0) {
                return BUFF_COLORS[index];
            }
        }
        return FOCUS_COLOR;
    }

    /** The summoners whose orders show now, forgetting those whose orders ended a while ago. */
    private static List<Commander> commanders(ClientWorld world, double time) {
        List<Commander> commanders = new ArrayList<>();
        Iterator<Map.Entry<Integer, Orders>> iterator = ORDERS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Orders> next = iterator.next();
            Orders orders = next.getValue();
            if (!orders.anyActive(time) && time - Math.max(orders.changedAt(), lastEnd(orders)) > FLARE_TICKS) {
                iterator.remove();
                continue;
            }
            Entity entity = world.getEntityById(next.getKey());
            if (entity instanceof PlayerEntity player && player.isAlive()) {
                List<MinionEntity> minions = world.getEntitiesByClass(MinionEntity.class,
                        player.getBoundingBox().expand(MINION_RANGE), minion -> minion.isOwnedBy(player));
                commanders.add(new Commander(player, orders, minions));
            }
        }
        return commanders;
    }

    /** When the last of an order's parts ended (or ends). */
    private static long lastEnd(Orders orders) {
        return Math.max(orders.modeUntil(), Math.max(orders.focusUntil(), orders.buffUntil()));
    }

    private static void render(WorldRenderContext context) {
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        ClientWorld world = MinecraftClient.getInstance().world;
        if (ORDERS.isEmpty() || matrices == null || consumers == null || world == null
                || !VisualConfig.get().combatEffects()) {
            return;
        }
        float tickDelta = context.tickCounter().getTickDelta(true);
        double time = world.getTime() + tickDelta;
        List<Commander> commanders = commanders(world, time);
        if (commanders.isEmpty()) {
            return;
        }
        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        MatrixStack.Entry entry = matrices.peek();
        // Each layer's shapes together: a buffer fetched again for another layer may already be drawn.
        VertexConsumer strings = SlashLayers.glow(consumers, SlashTextures.CORE);
        for (Commander commander : commanders) {
            strings(strings, entry, commander, cameraPos, tickDelta, time);
        }
        VertexConsumer rings = SlashLayers.glow(consumers, SlashTextures.RING);
        for (Commander commander : commanders) {
            modeRing(rings, entry, commander, cameraPos, tickDelta, time);
            buffRings(rings, entry, commander, cameraPos, tickDelta, time);
            LivingEntity focus = focus(world, commander.orders(), time);
            if (focus != null) {
                focusRings(rings, entry, focus, cameraPos, tickDelta, time);
            }
        }
        VertexConsumer icons = SlashLayers.soft(consumers, MarkRenderer.TEXTURE);
        Vector3f right = camera.getRotation().transform(new Vector3f(1.0f, 0.0f, 0.0f));
        Vector3f up = camera.getRotation().transform(new Vector3f(0.0f, 1.0f, 0.0f));
        for (Commander commander : commanders) {
            LivingEntity focus = focus(world, commander.orders(), time);
            if (focus != null) {
                reticle(icons, entry, focus, commander.orders(), cameraPos, right, up, tickDelta, time);
            }
        }
    }

    @Nullable
    private static LivingEntity focus(ClientWorld world, Orders orders, double time) {
        if (!orders.focusActive(time)) {
            return null;
        }
        Entity entity = world.getEntityById(orders.focusId());
        return entity instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    /** How brightly an order shows: a flare as it is given, steady while it stands, fading once it ended. */
    private static float presence(Orders orders, double time) {
        float flare = 1.0f - MathHelper.clamp((float) ((time - orders.changedAt()) / FLARE_TICKS), 0.0f, 1.0f);
        float standing = orders.anyActive(time) ? 0.35f : 0.35f * (1.0f
                - MathHelper.clamp((float) ((time - lastEnd(orders)) / FLARE_TICKS), 0.0f, 1.0f));
        return Math.max(standing, flare);
    }

    /** Sagging strings of light from the summoner's hand to each minion. */
    private static void strings(VertexConsumer buffer, MatrixStack.Entry entry, Commander commander,
                                Vec3d cameraPos, float tickDelta, double time) {
        float strength = presence(commander.orders(), time);
        if (strength <= 0.01f || commander.minions().isEmpty()) {
            return;
        }
        Vector3f hand = hand(commander.player(), tickDelta).sub((float) cameraPos.x, (float) cameraPos.y,
                (float) cameraPos.z);
        int color = commander.orders().color(time);
        boolean pulling = commander.orders().modeActive(time) && commander.orders().mode() == MinionOrders.Mode.RETURN;
        for (MinionEntity minion : commander.minions()) {
            Vec3d at = minion.getLerpedPos(tickDelta).add(0.0, minion.getHeight() * 0.5, 0.0).subtract(cameraPos);
            Vector3f end = new Vector3f((float) at.x, (float) at.y, (float) at.z);
            float distance = hand.distance(end);
            Vector3f[] points = new Vector3f[STRING_POINTS];
            float[] strengths = new float[STRING_POINTS];
            for (int index = 0; index < STRING_POINTS; index++) {
                float t = index / (float) (STRING_POINTS - 1);
                float sag = 0.08f * distance * 4.0f * t * (1.0f - t);
                // Called back, a ripple runs along the strings towards the hand.
                float ripple = pulling ? 0.12f * (float) Math.sin(t * 9.0f + time * 0.8f) * t * (1.0f - t) : 0.0f;
                points[index] = new Vector3f(hand).lerp(end, t).add(0.0f, ripple - sag, 0.0f);
                strengths[index] = strength * (0.6f + 0.4f * (float) Math.sin(time * 0.3 - t * 6.0f));
            }
            EffectMesh.strip(buffer, entry, points, strengths, new Vector3f(), STRING_WIDTH, color, true);
        }
    }

    /** Where a summoner's hand is (absolute world position), roughly: beside the chest on their main side. */
    private static Vector3f hand(PlayerEntity player, float tickDelta) {
        Vec3d pos = player.getLerpedPos(tickDelta);
        float yaw = MathHelper.lerp(tickDelta, player.prevBodyYaw, player.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        float side = player.getMainArm() == Arm.RIGHT ? 1.0f : -1.0f;
        float x = -MathHelper.cos(yaw) * 0.35f * side;
        float z = -MathHelper.sin(yaw) * 0.35f * side;
        return new Vector3f((float) pos.x + x, (float) (pos.y + player.getHeight() * 0.55), (float) pos.z + z);
    }

    /** The ring of the summoner's mode round their feet. */
    private static void modeRing(VertexConsumer buffer, MatrixStack.Entry entry, Commander commander,
                                 Vec3d cameraPos, float tickDelta, double time) {
        Orders orders = commander.orders();
        if (!orders.modeActive(time)) {
            return;
        }
        float radius = switch (orders.mode()) {
            case GUARD -> (float) MinionEntity.GUARD_RANGE;
            case FORMATION -> (float) CombatMinionEntity.FORMATION_RADIUS;
            case RETURN -> (float) CombatMinionEntity.GATHER_RADIUS
                    * (1.0f + 1.5f * (float) (1.0 - ((time * 0.05) % 1.0)));
            case FREE -> 0.0f;
        };
        if (radius <= 0.0f) {
            return;
        }
        float ending = MathHelper.clamp((float) ((orders.modeUntil() - time) / FLARE_TICKS), 0.0f, 1.0f);
        Vec3d feet = commander.player().getLerpedPos(tickDelta).subtract(cameraPos);
        Vector3f center = new Vector3f((float) feet.x, (float) feet.y + 0.03f, (float) feet.z);
        float strength = Math.max(0.4f, presence(orders, time)) * ending;
        flatRing(buffer, entry, center, radius - 0.18f, radius, (float) (time * 0.01), orders.color(time), strength);
    }

    /** A ring of the buff's colour under every minion of a buffed summoner. */
    private static void buffRings(VertexConsumer buffer, MatrixStack.Entry entry, Commander commander,
                                  Vec3d cameraPos, float tickDelta, double time) {
        Orders orders = commander.orders();
        if (!orders.buffsActive(time)) {
            return;
        }
        int color = buffColor(orders.buffs());
        float ending = MathHelper.clamp((float) ((orders.buffUntil() - time) / FLARE_TICKS), 0.0f, 1.0f);
        float pulse = 0.75f + 0.25f * (float) Math.sin(time * 0.3);
        for (MinionEntity minion : commander.minions()) {
            Vec3d feet = minion.getLerpedPos(tickDelta).subtract(cameraPos);
            Vector3f center = new Vector3f((float) feet.x, (float) feet.y + 0.03f, (float) feet.z);
            float radius = Math.max(0.35f, minion.getWidth() * 0.75f);
            flatRing(buffer, entry, center, radius * 0.75f, radius, (float) (-time * 0.03), color,
                    0.6f * pulse * ending);
        }
    }

    /** Two rings turning against each other round the focused creature's feet. */
    private static void focusRings(VertexConsumer buffer, MatrixStack.Entry entry, LivingEntity focus,
                                   Vec3d cameraPos, float tickDelta, double time) {
        Vec3d feet = focus.getLerpedPos(tickDelta).subtract(cameraPos);
        Vector3f center = new Vector3f((float) feet.x, (float) feet.y + 0.04f, (float) feet.z);
        float radius = Math.max(0.6f, focus.getWidth() * 1.05f);
        flatRing(buffer, entry, center, radius - 0.12f, radius, (float) (time * 0.02), FOCUS_COLOR, 0.8f);
        flatRing(buffer, entry, new Vector3f(center).add(0.0f, 0.01f, 0.0f), radius * 0.6f, radius * 0.6f + 0.08f,
                (float) (-time * 0.03), 0xFFFFFF, 0.45f);
    }

    /** The focus reticle over the creature's head, above its marks, turning slowly and pulsing. */
    private static void reticle(VertexConsumer buffer, MatrixStack.Entry entry, LivingEntity focus, Orders orders,
                                Vec3d cameraPos, Vector3f right, Vector3f up, float tickDelta, double time) {
        Vec3d head = focus.getLerpedPos(tickDelta).add(0.0, focus.getHeight() + MarkRenderer.LIFT + 0.6, 0.0)
                .subtract(cameraPos);
        float angle = (float) (time * 0.05);
        Vector3f turnedRight = new Vector3f(right).mul(MathHelper.cos(angle))
                .add(new Vector3f(up).mul(MathHelper.sin(angle)));
        Vector3f turnedUp = new Vector3f(up).mul(MathHelper.cos(angle))
                .sub(new Vector3f(right).mul(MathHelper.sin(angle)));
        float settle = MathHelper.clamp((float) ((time - orders.changedAt()) / 6.0), 0.0f, 1.0f);
        float half = RETICLE_HALF * (1.0f + 1.2f * (1.0f - settle)) * (0.92f + 0.08f * (float) Math.sin(time * 0.4));
        float ending = MathHelper.clamp((float) ((orders.focusUntil() - time) / FLARE_TICKS), 0.0f, 1.0f);
        MarkRenderer.quad(buffer, entry, new Vector3f((float) head.x, (float) head.y, (float) head.z), turnedRight,
                turnedUp, half, half, MarkRenderer.FOCUS, FOCUS_COLOR, (0.4f + 0.6f * settle) * ending);
    }

    private static void flatRing(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f center, float inner,
                                 float outer, float turn, int color, float strength) {
        EffectMesh.ring(buffer, entry, center, new Vector3f(1.0f, 0.0f, 0.0f), new Vector3f(0.0f, 0.0f, 1.0f),
                Math.max(0.0f, inner), outer, RING_SEGMENTS, turn, color, strength, true);
    }

    /** Sparks rising off buffed minions. */
    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        VisualConfig config = VisualConfig.get();
        if (world == null || ORDERS.isEmpty() || client.isPaused() || !config.particles()) {
            return;
        }
        double time = world.getTime();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float chance = SPARK_CHANCE * config.intensity().countScale();
        for (Commander commander : commanders(world, time)) {
            Orders orders = commander.orders();
            if (!orders.buffsActive(time)) {
                continue;
            }
            int color = buffColor(orders.buffs());
            for (MinionEntity minion : commander.minions()) {
                if (random.nextFloat() >= chance) {
                    continue;
                }
                double angle = random.nextDouble() * Math.PI * 2.0;
                double radius = minion.getWidth() * 0.6;
                world.addParticle(BubbleParticles.MAGIC_SPARK.of(color), minion.getX() + Math.cos(angle) * radius,
                        minion.getY() + 0.1, minion.getZ() + Math.sin(angle) * radius, 0.0, 0.06, 0.0);
            }
        }
    }
}
