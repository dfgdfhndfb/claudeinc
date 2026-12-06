package com.example.bubblegun.client.summoner.whip;

import com.example.bubblegun.client.slash.EffectMesh;
import com.example.bubblegun.client.slash.SlashLayers;
import com.example.bubblegun.client.slash.SlashTextures;
import com.example.bubblegun.client.warrior.WarriorModels;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summoner.whip.SummonerWhips;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What the summoner's artefacts show round their holders, for everyone near to see:
 *
 * <ul>
 *   <li>Marionette Strings: a thread of light from the hand to every one of the holder's minions, sagging and
 *       shimmering.</li>
 *   <li>Eternal Bubble Crown: bubble crystals circling the holder at the waist, one for every minion (three
 *       idle ones without any), each tied to its minion by a fine gold thread.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class ArtifactVisuals {

    private static final double VIEW_DISTANCE = 48.0;
    private static final double MINION_RANGE = 32.0;
    private static final int STRING_POINTS = 10;
    private static final float STRING_WIDTH = 0.035f;
    private static final int STRING_COLOR = 0xFF9AC8;
    private static final int THREAD_COLOR = 0xFFD45A;
    private static final String CRYSTAL_MODEL = "eternal_bubble_crown_crystal";
    private static final int MAX_CRYSTALS = 12;
    private static final int IDLE_CRYSTALS = 3;
    private static final float CRYSTAL_RING = 1.3f;
    private static final float CRYSTAL_HEIGHT = 1.0f;
    private static final float CRYSTAL_RATE = 0.04f;

    /** A holder of an artefact this frame, with their minions. */
    private record Holder(PlayerEntity player, Item artifact, List<MinionEntity> minions) {
    }

    private ArtifactVisuals() {
    }

    /** Starts drawing. Call once from the client entrypoint. */
    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(ArtifactVisuals::render);
    }

    private static void render(WorldRenderContext context) {
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (matrices == null || consumers == null || world == null || !VisualConfig.get().combatEffects()) {
            return;
        }
        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        List<Holder> holders = new ArrayList<>();
        for (PlayerEntity player : world.getPlayers()) {
            Item held = player.getMainHandStack().getItem();
            if ((held == SummonerWhips.MARIONETTE_STRINGS || held == SummonerWhips.ETERNAL_BUBBLE_CROWN)
                    && player.squaredDistanceTo(cameraPos) <= VIEW_DISTANCE * VIEW_DISTANCE && !player.isInvisible()) {
                holders.add(new Holder(player, held, world.getEntitiesByClass(MinionEntity.class,
                        player.getBoundingBox().expand(MINION_RANGE), minion -> minion.isOwnedBy(player))));
            }
        }
        if (holders.isEmpty()) {
            return;
        }
        float tickDelta = context.tickCounter().getTickDelta(true);
        double time = world.getTime() + tickDelta;
        MatrixStack.Entry entry = matrices.peek();
        Vector3f eye = new Vector3f();
        // Each layer's shapes together: a buffer fetched again for another layer may already be drawn.
        VertexConsumer threads = SlashLayers.glow(consumers, SlashTextures.CORE);
        for (Holder holder : holders) {
            boolean strings = holder.artifact() == SummonerWhips.MARIONETTE_STRINGS;
            Vector3f from = strings ? hand(holder.player(), camera, client, tickDelta).sub(cameraPos.toVector3f())
                    : null;
            List<Vector3f> crystals = strings ? List.of() : crystals(holder, cameraPos, tickDelta, time);
            for (int index = 0; index < holder.minions().size(); index++) {
                MinionEntity minion = holder.minions().get(index);
                Vector3f to = minion.getLerpedPos(tickDelta).add(0.0, minion.getHeight() * 0.6, 0.0)
                        .subtract(cameraPos).toVector3f();
                if (strings) {
                    thread(threads, entry, from, to, eye, STRING_WIDTH, STRING_COLOR,
                            0.45f + 0.15f * (float) Math.sin(time * 0.2 + index), 0.08f, time + index);
                } else if (index < crystals.size()) {
                    thread(threads, entry, crystals.get(index), to, eye, STRING_WIDTH * 0.6f, THREAD_COLOR, 0.3f,
                            0.04f, time + index);
                }
            }
        }
        for (Holder holder : holders) {
            if (holder.artifact() != SummonerWhips.ETERNAL_BUBBLE_CROWN) {
                continue;
            }
            List<Vector3f> crystals = crystals(holder, cameraPos, tickDelta, time);
            for (int index = 0; index < crystals.size(); index++) {
                Vector3f at = crystals.get(index);
                matrices.push();
                matrices.translate(at.x, at.y, at.z);
                matrices.multiply(new Quaternionf().rotationY((float) (time * 0.05 + index))
                        .rotateX(MathHelper.HALF_PI));
                WarriorModels.draw(CRYSTAL_MODEL, matrices, consumers, LightmapTextureManager.MAX_LIGHT_COORDINATE,
                        OverlayTexture.DEFAULT_UV);
                matrices.pop();
            }
        }
        VertexConsumer glints = SlashLayers.glow(consumers, SlashTextures.STAR);
        Vector3f right = camera.getRotation().transform(new Vector3f(1.0f, 0.0f, 0.0f));
        Vector3f up = camera.getRotation().transform(new Vector3f(0.0f, 1.0f, 0.0f));
        for (Holder holder : holders) {
            if (holder.artifact() != SummonerWhips.ETERNAL_BUBBLE_CROWN) {
                continue;
            }
            for (Vector3f at : crystals(holder, cameraPos, tickDelta, time)) {
                EffectMesh.square(glints, entry, at, right, up, 0.18f, THREAD_COLOR,
                        0.5f + 0.2f * (float) Math.sin(time * 0.3 + at.x), true);
            }
        }
    }

    /**
     * Where the crown's crystals are this frame (relative to the camera): circling the holder at the waist, one
     * per minion (up to {@value #MAX_CRYSTALS}), or {@value #IDLE_CRYSTALS} without minions.
     */
    private static List<Vector3f> crystals(Holder holder, Vec3d cameraPos, float tickDelta, double time) {
        int count = holder.minions().isEmpty() ? IDLE_CRYSTALS : Math.min(MAX_CRYSTALS, holder.minions().size());
        Vec3d center = holder.player().getLerpedPos(tickDelta).add(0.0, CRYSTAL_HEIGHT, 0.0).subtract(cameraPos);
        List<Vector3f> crystals = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            double angle = time * CRYSTAL_RATE + index * Math.PI * 2.0 / count;
            double bob = Math.sin(time * 0.1 + index * 1.3) * 0.1;
            crystals.add(new Vector3f((float) (center.x + Math.cos(angle) * CRYSTAL_RING), (float) (center.y + bob),
                    (float) (center.z + Math.sin(angle) * CRYSTAL_RING)));
        }
        return crystals;
    }

    /** A sagging, shimmering thread of light between two points. */
    private static void thread(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f from, Vector3f to,
                               Vector3f eye, float width, int color, float strength, float sagShare, double time) {
        float distance = from.distance(to);
        Vector3f[] points = new Vector3f[STRING_POINTS];
        float[] strengths = new float[STRING_POINTS];
        for (int index = 0; index < STRING_POINTS; index++) {
            float t = index / (float) (STRING_POINTS - 1);
            float sag = sagShare * distance * 4.0f * t * (1.0f - t);
            points[index] = new Vector3f(from).lerp(to, t).add(0.0f, -sag, 0.0f);
            strengths[index] = strength * (0.7f + 0.3f * (float) Math.sin(time * 0.25 - t * 8.0));
        }
        EffectMesh.strip(buffer, entry, points, strengths, eye, width, color, true);
    }

    /**
     * Where the holder's hand is, absolute: before the camera, low and to the side in first person; beside the
     * chest on the main side otherwise.
     */
    private static Vector3f hand(PlayerEntity player, Camera camera, MinecraftClient client, float tickDelta) {
        float side = player.getMainArm() == Arm.RIGHT ? 1.0f : -1.0f;
        if (player == client.getCameraEntity() && client.options.getPerspective().isFirstPerson()) {
            Vector3f offset = camera.getRotation().transform(new Vector3f(0.35f * side, -0.35f, -0.8f));
            return camera.getPos().toVector3f().add(offset);
        }
        Vec3d pos = player.getLerpedPos(tickDelta);
        float yaw = MathHelper.lerp(tickDelta, player.prevBodyYaw, player.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        return new Vector3f((float) pos.x - MathHelper.cos(yaw) * 0.35f * side,
                (float) (pos.y + player.getHeight() * 0.55), (float) pos.z - MathHelper.sin(yaw) * 0.35f * side);
    }
}
