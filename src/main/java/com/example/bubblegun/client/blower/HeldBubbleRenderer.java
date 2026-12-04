package com.example.bubblegun.client.blower;

import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.blower.BlowerMath;
import com.example.bubblegun.blower.BubbleEffects;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/**
 * Draws the bubble still on a blower, for every player who is blowing one (the local player included, in first
 * person it hangs in front of the camera), and spawns the little bubbles that escape while blowing.
 *
 * <p>Everything follows from the vanilla "using an item" state: how long the player has been blowing gives the
 * radius ({@link BlowerMath}). The stages blend smoothly: at first a small trembling film, then a growing,
 * gently wobbling sphere, and towards the giant size stronger waves and a taut, faintly shivering surface. A
 * film neck keeps the bubble joined to the ring the whole time.
 */
@Environment(EnvType.CLIENT)
public final class HeldBubbleRenderer {

    /** The new film trembles during its first half second. */
    private static final float TREMBLE_TICKS = 10.0f;
    private static final float START_TREMBLE = 0.06f;

    private HeldBubbleRenderer() {
    }

    /** Registers the drawing and the blowing particles. Call once from the client entrypoint. */
    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(HeldBubbleRenderer::render);
        ClientTickEvents.END_WORLD_TICK.register(HeldBubbleRenderer::tick);
    }

    /** Ticks the player has been blowing, or -1 if not blowing. */
    private static int heldTicks(PlayerEntity player) {
        if (!player.isUsingItem() || !player.getActiveItem().isOf(ModItems.BUBBLE_BLOWER)) {
            return -1;
        }
        return player.getItemUseTime();
    }

    private static void tick(ClientWorld world) {
        for (PlayerEntity player : world.getPlayers()) {
            int held = heldTicks(player);
            if (held >= 0) {
                BubbleEffects.tickBlowing(player, held);
            }
        }
    }

    private static void render(WorldRenderContext context) {
        ClientWorld world = context.world();
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (world == null || matrices == null || consumers == null) {
            return;
        }
        float tickDelta = context.tickCounter().getTickDelta(false);
        Vec3d cameraPos = context.camera().getPos();
        Vector3f sky = world.getSkyColor(cameraPos, tickDelta).toVector3f();
        for (PlayerEntity player : world.getPlayers()) {
            int held = heldTicks(player);
            if (held < 0) {
                continue;
            }
            double ticks = held + tickDelta;
            double sizeMultiplier = BlowerMath.sizeMultiplier(player);
            float radius = (float) BlowerMath.radius(ticks, sizeMultiplier);
            float growth = (float) BlowerMath.growth(ticks, sizeMultiplier);
            Vec3d center = BlowerMath.bubbleCenter(player, radius, tickDelta);
            Vec3d mouth = BlowerMath.mouth(player, tickDelta);
            int light = BlownBubbleEntityRenderer.brighten(
                    WorldRenderer.getLightmapCoordinates(world, BlockPos.ofFloored(center)));
            float time = (player.age + tickDelta) / 20.0f;
            float tremble = START_TREMBLE * Math.max(0.0f, 1.0f - (float) ticks / TREMBLE_TICKS) + 0.012f * growth;
            float wobble = 0.015f + 0.02f * growth + 0.03f * growth * growth;
            float shimmer = (float) player.getAttributeValue(ModAttributes.BUBBLE_SHIMMER);
            BubbleShell.Look look = new BubbleShell.Look(time, wobble, tremble, shimmer + 0.4f * growth, 1.0f, sky,
                    0.0f, false);
            Vector3f cameraLocal = cameraPos.subtract(center).toVector3f();
            Vector3f ring = mouth.subtract(center).toVector3f();
            Vector3f towardRing = ring.lengthSquared() > 1.0E-6f ? new Vector3f(ring).normalize()
                    : new Vector3f(0.0f, -1.0f, 0.0f);

            matrices.push();
            matrices.translate(center.x - cameraPos.x, center.y - cameraPos.y, center.z - cameraPos.z);
            MatrixStack.Entry entry = matrices.peek();
            VertexConsumer buffer = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
            BubbleShell.Shape shape = new BubbleShell.Shape(radius, 0.0f, towardRing, 0.0f, towardRing, 0.08f);
            BubbleShell.sphere(entry, buffer, light, cameraLocal, shape, look, BubbleShell.detailFor(radius), 0.0f,
                    player.getId());
            BubbleShell.neck(entry, buffer, light, cameraLocal, ring, new Vector3f(towardRing).mul(radius * 1.05f),
                    Math.min(0.07f, radius * 0.5f), 0.0f, look);
            matrices.pop();
        }
    }
}
