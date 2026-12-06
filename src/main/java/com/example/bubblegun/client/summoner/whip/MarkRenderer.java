package com.example.bubblegun.client.summoner.whip;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.slash.EffectMesh;
import com.example.bubblegun.client.slash.SlashLayers;
import com.example.bubblegun.client.slash.SlashTextures;
import com.example.bubblegun.summoner.whip.MarkPayload;
import com.example.bubblegun.summoner.whip.MarkType;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Draws the marks summoners' whips leave on creatures ({@link MarkPayload}): over the creature's head a row of
 * its marks' icons ({@code textures/effect/marks.png}, white pixel art tinted with each mark's colour) with a halo,
 * a bar of the time each has left and a pip per stack; and a ring of the first mark's colour turning at its feet.
 * A new mark pops in, one about to run out blinks, and when the last one ends they fade away.
 */
@Environment(EnvType.CLIENT)
public final class MarkRenderer {

    /** The atlas: the marks in {@link MarkType} order, then a pip, a solid cell and a reticle. */
    static final Identifier TEXTURE = Identifier.of(BubbleGunMod.MOD_ID, "textures/effect/marks.png");
    static final int CELLS = 16;
    static final int PIP = 13;
    static final int SOLID = 14;
    static final int FOCUS = 15;

    private static final float ICON_HALF = 0.21f;
    private static final float SPACING = 0.5f;
    /** How high over a creature's head the icons float, blocks. */
    static final float LIFT = 0.6f;
    private static final float POP_TICKS = 5.0f;
    private static final float BLINK_TICKS = 30.0f;
    private static final float FADE_TICKS = 6.0f;
    private static final float BAR_HALF_HEIGHT = 0.018f;
    private static final float PIP_HALF = 0.04f;
    private static final float PIP_SPACING = 0.09f;
    private static final int RING_SEGMENTS = 24;

    /** One mark as shown: since when (to pop it in) and until when it lasts, world ticks. */
    private record Shown(MarkType type, int stacks, long since, long until) {
    }

    /** The marks of one creature, and when the last one ended (to fade them away), or {@code -1}. */
    private static final class Marked {
        List<Shown> marks = List.of();
        double endedAt = -1.0;
    }

    private static final Map<Integer, Marked> MARKED = new HashMap<>();

    private MarkRenderer() {
    }

    /** Listens for marks and draws them. Call once from the client entrypoint. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MarkPayload.ID, (payload, context) -> update(payload));
        WorldRenderEvents.AFTER_ENTITIES.register(MarkRenderer::render);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> MARKED.clear());
    }

    private static void update(MarkPayload payload) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null) {
            return;
        }
        long now = world.getTime();
        Marked marked = MARKED.get(payload.entityId());
        if (payload.marks().isEmpty()) {
            if (marked != null && marked.endedAt < 0.0) {
                marked.endedAt = now;
            }
            return;
        }
        if (marked == null) {
            marked = new Marked();
            MARKED.put(payload.entityId(), marked);
        }
        List<Shown> shown = new ArrayList<>(payload.marks().size());
        for (MarkPayload.Entry entry : payload.marks()) {
            long since = now;
            for (Shown old : marked.marks) {
                if (old.type() == entry.type() && marked.endedAt < 0.0) {
                    since = old.since();
                }
            }
            shown.add(new Shown(entry.type(), entry.stacks(), since, now + Math.max(0, entry.ticksLeft())));
        }
        marked.marks = shown;
        marked.endedAt = -1.0;
    }

    /** A marked creature to draw this frame: its marks, how faded they are, its feet and the top of its head. */
    private record Visible(List<Shown> marks, float fade, Vector3f feet, Vector3f head, float width) {
    }

    private static void render(WorldRenderContext context) {
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (MARKED.isEmpty() || matrices == null || consumers == null || world == null
                || !VisualConfig.get().combatEffects()) {
            return;
        }
        float tickDelta = context.tickCounter().getTickDelta(true);
        double time = world.getTime() + tickDelta;
        Camera camera = context.camera();
        List<Visible> visible = new ArrayList<>();
        Iterator<Map.Entry<Integer, Marked>> iterator = MARKED.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Marked> next = iterator.next();
            Entity entity = world.getEntityById(next.getKey());
            Marked marked = next.getValue();
            if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
                iterator.remove();
                continue;
            }
            List<Shown> live = new ArrayList<>(marked.marks.size());
            for (Shown mark : marked.marks) {
                if (mark.until() > time) {
                    live.add(mark);
                }
            }
            if (live.isEmpty() && marked.endedAt < 0.0) {
                marked.endedAt = time;
            }
            float fade = marked.endedAt < 0.0 ? 1.0f
                    : 1.0f - (float) ((time - marked.endedAt) / FADE_TICKS);
            if (fade <= 0.0f) {
                iterator.remove();
                continue;
            }
            List<Shown> drawn = live.isEmpty() ? marked.marks : live;
            if (drawn.isEmpty() || client.player == null || living.isInvisibleTo(client.player)) {
                continue;
            }
            Vec3d at = living.getLerpedPos(tickDelta).subtract(camera.getPos());
            visible.add(new Visible(drawn, fade, new Vector3f((float) at.x, (float) at.y + 0.02f, (float) at.z),
                    new Vector3f((float) at.x, (float) at.y + living.getHeight() + LIFT, (float) at.z),
                    living.getWidth()));
        }
        if (visible.isEmpty()) {
            return;
        }
        Vector3f right = camera.getRotation().transform(new Vector3f(1.0f, 0.0f, 0.0f));
        Vector3f up = camera.getRotation().transform(new Vector3f(0.0f, 1.0f, 0.0f));
        MatrixStack.Entry entry = matrices.peek();
        // Each layer's shapes together: a buffer fetched again for another layer may already be drawn.
        VertexConsumer glow = SlashLayers.glow(consumers, SlashTextures.RING);
        for (Visible marked : visible) {
            feetRing(glow, entry, marked.feet(), marked.width(), marked.marks().get(0).type().color(),
                    marked.fade(), time);
            for (int index = 0; index < marked.marks().size(); index++) {
                halo(glow, entry, marked.marks().get(index), iconCenter(marked, index, right, time), right, up,
                        marked.fade(), time);
            }
        }
        VertexConsumer icons = SlashLayers.soft(consumers, TEXTURE);
        for (Visible marked : visible) {
            for (int index = 0; index < marked.marks().size(); index++) {
                icon(icons, entry, marked.marks().get(index), iconCenter(marked, index, right, time), right, up,
                        marked.fade(), time);
            }
        }
    }

    /** Where the {@code index}th icon of a creature's row floats, bobbing a little. */
    private static Vector3f iconCenter(Visible marked, int index, Vector3f right, double time) {
        float offset = (index - (marked.marks().size() - 1) * 0.5f) * SPACING;
        return new Vector3f(right).mul(offset).add(marked.head())
                .add(0.0f, (float) Math.sin(time * 0.15 + index) * 0.03f, 0.0f);
    }

    /** How big a mark's icon is drawn: popping in from larger when new. */
    private static float popScale(Shown mark, double time) {
        float pop = MathHelper.clamp((float) ((time - mark.since()) / POP_TICKS), 0.0f, 1.0f);
        return 1.0f + 0.4f * (1.0f - pop) * (1.0f - pop);
    }

    /** How opaque a mark is: fading in when new, blinking near its end, fading with the creature's marks. */
    private static float opacity(Shown mark, float fade, double time) {
        float pop = MathHelper.clamp((float) ((time - mark.since()) / POP_TICKS), 0.0f, 1.0f);
        double left = mark.until() - time;
        float blink = left < BLINK_TICKS ? 0.55f + 0.45f * (float) Math.cos(time * 0.9) : 1.0f;
        return fade * blink * (0.4f + 0.6f * pop);
    }

    /** The pulsing halo of light round a mark's icon. */
    private static void halo(VertexConsumer glow, MatrixStack.Entry entry, Shown mark, Vector3f center,
                             Vector3f right, Vector3f up, float fade, double time) {
        float scale = popScale(mark, time);
        float pulse = 0.85f + 0.15f * (float) Math.sin(time * 0.25);
        EffectMesh.ring(glow, entry, center, right, up, ICON_HALF * 0.9f * scale, ICON_HALF * 1.35f * scale * pulse,
                RING_SEGMENTS, (float) (time * 0.01), mark.type().color(), 0.55f * opacity(mark, fade, time), true);
    }

    /** A mark's icon, the bar of its time left under it and a pip per stack under that. */
    private static void icon(VertexConsumer icons, MatrixStack.Entry entry, Shown mark, Vector3f center,
                             Vector3f right, Vector3f up, float fade, double time) {
        MarkType type = mark.type();
        float scale = popScale(mark, time);
        float alpha = opacity(mark, fade, time);
        int color = type.color();
        quad(icons, entry, center, right, up, ICON_HALF * scale, ICON_HALF * scale, type.ordinal(), color, alpha);
        double left = mark.until() - time;
        float share = MathHelper.clamp((float) (left / Math.max(1, type.durationTicks())), 0.0f, 1.0f);
        Vector3f barCenter = new Vector3f(up).mul(-ICON_HALF * 1.35f).add(center)
                .add(new Vector3f(right).mul(-ICON_HALF * (1.0f - share)));
        quad(icons, entry, barCenter, right, up, ICON_HALF * share, BAR_HALF_HEIGHT, SOLID, color, alpha * 0.9f);
        if (type.maxStacks() > 1) {
            float row = (type.maxStacks() - 1) * PIP_SPACING * 0.5f;
            for (int stack = 0; stack < type.maxStacks(); stack++) {
                Vector3f pip = new Vector3f(up).mul(-ICON_HALF * 1.35f - PIP_HALF * 2.2f).add(center)
                        .add(new Vector3f(right).mul(stack * PIP_SPACING - row));
                float lit = stack < mark.stacks() ? 1.0f : 0.25f;
                quad(icons, entry, pip, right, up, PIP_HALF, PIP_HALF, PIP, color, alpha * lit);
            }
        }
    }

    /** A ring of the mark's colour turning on the ground round a marked creature. */
    private static void feetRing(VertexConsumer glow, MatrixStack.Entry entry, Vector3f feet, float width,
                                 int color, float fade, double time) {
        float radius = Math.max(0.5f, width * 0.8f);
        Vector3f axisA = new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f axisB = new Vector3f(0.0f, 0.0f, 1.0f);
        EffectMesh.ring(glow, entry, feet, axisA, axisB, radius, radius + 0.14f, RING_SEGMENTS,
                (float) (time * 0.02), color, 0.5f * fade, true);
    }

    /**
     * A flat quad facing the camera showing one cell of the atlas, upright: {@code halfWidth} and
     * {@code halfHeight} from its centre to its sides, tinted with {@code color} at {@code alpha}.
     */
    static void quad(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f center, Vector3f right, Vector3f up,
                     float halfWidth, float halfHeight, int cell, int color, float alpha) {
        if (alpha <= 0.0f || halfWidth <= 0.0f) {
            return;
        }
        float u0 = cell / (float) CELLS;
        float u1 = (cell + 1) / (float) CELLS;
        Vector3f across = new Vector3f(right).mul(halfWidth);
        Vector3f upward = new Vector3f(up).mul(halfHeight);
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        int opacity = Math.round(255 * MathHelper.clamp(alpha, 0.0f, 1.0f));
        corner(buffer, entry, new Vector3f(center).sub(across).add(upward), u0, 0.0f, red, green, blue, opacity);
        corner(buffer, entry, new Vector3f(center).sub(across).sub(upward), u0, 1.0f, red, green, blue, opacity);
        corner(buffer, entry, new Vector3f(center).add(across).sub(upward), u1, 1.0f, red, green, blue, opacity);
        corner(buffer, entry, new Vector3f(center).add(across).add(upward), u1, 0.0f, red, green, blue, opacity);
    }

    private static void corner(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f at, float u, float v,
                               int red, int green, int blue, int alpha) {
        buffer.vertex(entry, at.x, at.y, at.z)
                .color(red, green, blue, alpha)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(0xF000F0)
                .normal(entry, 0.0f, 1.0f, 0.0f);
    }
}
