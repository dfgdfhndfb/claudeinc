package com.example.bubblegun.client.warrior;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.client.model.JsonBoxModels;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws a warrior weapon wherever it appears, from its box model ({@code item_models/<id>.json}, generated with its
 * texture by {@code tools/generate_warrior_assets.py}): the solid {@code body}, the see-through {@code glass} and
 * the full-bright {@code glow}. The weapon lies along -z from the grip at the origin (units: pixels).
 *
 * <p>In hands it also shows the weapon's state: while it charges, a bubble of energy swells around its core; a
 * critical hit flares there; and fast blows leave a trail behind the tip in the weapon's colours (golden at
 * Master mastery). Who holds it is passed in {@link #HOLDER} by the held item mixin.
 */
@Environment(EnvType.CLIENT)
public final class WarriorWeaponRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    /** The creature whose weapon is being drawn, if any; set around held-item rendering. */
    public static final ThreadLocal<LivingEntity> HOLDER = new ThreadLocal<>();

    private static final List<String> GROUPS = List.of("body", "glass", "glow");
    private static final float PIXEL = 1.0f / 16.0f;
    private static final long STALE_NANOS = 5_000_000_000L;
    private static final int TRAIL_SAMPLES = 12;
    private static final long TRAIL_NANOS = 260_000_000L;
    private static final float TRAIL_MIN_SPEED = 7.0f;
    private static final int[] MASTER_TRAIL = {255, 214, 110};

    /**
     * How one weapon looks in motion.
     *
     * @param id         item id: names the geometry and the textures
     * @param tipZ       distance of the blade's tip from the grip along -z, in pixels (trail)
     * @param coreZ      distance of the magic core from the grip along -z, in pixels (charge bubble, flare)
     * @param trailWidth half width of the trail ribbon, in blocks
     * @param trailFrom  trail colour at the newest end (RGB)
     * @param trailTo    trail colour at the oldest end (RGB)
     * @param guiScale   size in the inventory
     */
    public record Look(String id, float tipZ, float coreZ, float trailWidth, int[] trailFrom, int[] trailTo,
                       float guiScale) {
    }

    private record TrailPoint(Vector3f position, long nanos) {
    }

    private final Look look;
    private final Identifier texture;
    private final String geometry;
    private final Map<Long, Deque<TrailPoint>> trails = new HashMap<>();
    @Nullable
    private ModelPart model;
    private long lastCleanup;

    public WarriorWeaponRenderer(Look look) {
        this.look = look;
        this.texture = Identifier.of(BubbleGunMod.MOD_ID, "textures/item/" + look.id() + "_model.png");
        this.geometry = "/assets/" + BubbleGunMod.MOD_ID + "/item_models/" + look.id() + ".json";
    }

    private ModelPart model() {
        if (model == null) {
            model = JsonBoxModels.build(geometry, GROUPS, 0).createModel();
        }
        return model;
    }

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light, int overlay) {
        LivingEntity holder = HOLDER.get();
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickDelta(true);
        matrices.push();
        matrices.translate(0.5f, 0.5f, 0.5f);
        place(matrices, mode, holder);

        VertexConsumer solid = consumers.getBuffer(RenderLayer.getEntityTranslucent(texture));
        ModelPart parts = model();
        parts.getChild("body").render(matrices, solid, light, overlay);
        parts.getChild("glass").render(matrices, solid, light, overlay);
        parts.getChild("glow").render(matrices, solid, LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay);

        boolean inHands = holder != null && mode != ModelTransformationMode.GUI
                && mode != ModelTransformationMode.GROUND && mode != ModelTransformationMode.FIXED;
        if (inHands) {
            float time = (holder.age + tickDelta) / 20.0f;
            VertexConsumer film = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
            float charge = WarriorAnimations.charge(holder, tickDelta);
            if (WarriorAnimations.charging(holder, tickDelta) && charge > 0.05f) {
                coreBubble(matrices, film, 0.12f + 0.3f * charge, 0.5f + 1.5f * charge, charge >= 1.0f ? 1.0f : 0.6f,
                        time);
            }
            WarriorAnimations.Playing flash = WarriorAnimations.flash(holder, tickDelta);
            if (flash != null && flash.move() == WarriorMove.CRIT) {
                float progress = flash.elapsed(holder, tickDelta) / 10.0f;
                coreBubble(matrices, film, 0.2f + 0.4f * progress, 3.0f, 1.5f * (1.0f - progress), time);
            }
            WarriorAnimations.Playing move = WarriorAnimations.move(holder, tickDelta);
            if (move != null && move.move() == WarriorMove.EQUIP) {
                float progress = move.elapsed(holder, tickDelta) / 16.0f;
                coreBubble(matrices, film, 0.1f + 0.35f * progress, 2.0f, 1.2f * (1.0f - progress), time);
            }
            if (!mode.isFirstPerson()) {
                trail(consumers, holder, matrices, time);
            }
        }
        matrices.pop();
        cleanup(System.nanoTime());
    }

    /** Places the weapon for the way it is shown; in hands the grip ends up in the fist. */
    private void place(MatrixStack matrices, ModelTransformationMode mode, @Nullable LivingEntity holder) {
        switch (mode) {
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> {
                matrices.translate(0.0f, -0.1125f, 0.084f);
                if (holder != null) {
                    float[] grip = WarriorPoses.grip(holder);
                    matrices.multiply(RotationAxis.POSITIVE_X.rotation(grip[0]));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotation(grip[1]));
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotation(grip[2]));
                }
            }
            case GUI -> showDiagonally(matrices, look.guiScale());
            case FIXED -> showDiagonally(matrices, look.guiScale() * 1.15f);
            case GROUND, HEAD -> showDiagonally(matrices, look.guiScale() * 1.3f);
            default -> {
                // First person: placed by the caller.
            }
        }
    }

    /** Along the diagonal of the slot, tip to the upper right, centred on the weapon's middle. */
    private void showDiagonally(MatrixStack matrices, float scale) {
        matrices.scale(scale, scale, scale);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-45.0f));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));
        matrices.translate(0.0f, 0.0f, look.tipZ() * PIXEL * 0.5f);
    }

    /** A glowing bubble of energy around the weapon's core. */
    private void coreBubble(MatrixStack matrices, VertexConsumer buffer, float radius, float shimmer, float alpha,
                            float time) {
        if (alpha <= 0.0f) {
            return;
        }
        matrices.push();
        matrices.translate(0.0f, 0.0f, -look.coreZ() * PIXEL);
        Vector3f camera = new Matrix4f(matrices.peek().getPositionMatrix()).invert().transformPosition(new Vector3f());
        BubbleShell.Look bubble = new BubbleShell.Look(time, 0.03f, 0.02f, shimmer, alpha,
                new Vector3f(0.6f, 0.85f, 1.0f), 0.0f, true);
        BubbleShell.sphere(matrices.peek(), buffer, LightmapTextureManager.MAX_LIGHT_COORDINATE, camera,
                BubbleShell.Shape.round(radius), bubble, 10, 0.0f, 5);
        matrices.pop();
    }

    /** A ribbon behind the blade's tip when it moves fast. */
    private void trail(VertexConsumerProvider consumers, LivingEntity holder, MatrixStack matrices, float time) {
        MinecraftClient client = MinecraftClient.getInstance();
        Camera camera = client.gameRenderer.getCamera();
        Vec3d cameraPos = camera.getPos();
        Matrix4f toRender = new Matrix4f(matrices.peek().getPositionMatrix());
        Matrix4f renderToWorld = new Matrix4f().translation((float) cameraPos.x, (float) cameraPos.y,
                (float) cameraPos.z);
        // Third person draws in camera-relative world space: render space is world space shifted by the camera.
        Matrix4f toWorld = new Matrix4f(renderToWorld).mul(toRender);
        Matrix4f worldToRender = new Matrix4f(renderToWorld).invert();
        long now = System.nanoTime();
        Deque<TrailPoint> trail = trails.computeIfAbsent((long) holder.getId(), key -> new ArrayDeque<>());
        trail.addFirst(new TrailPoint(toWorld.transformPosition(new Vector3f(0.0f, 0.0f, -look.tipZ() * PIXEL),
                new Vector3f()), now));
        while (trail.size() > TRAIL_SAMPLES || (!trail.isEmpty() && now - trail.peekLast().nanos() > TRAIL_NANOS)) {
            trail.removeLast();
        }
        if (trail.size() < 3) {
            return;
        }
        float seconds = Math.max(1.0E-3f, (trail.peekFirst().nanos() - trail.peekLast().nanos()) / 1.0E9f);
        if (trail.peekFirst().position().distance(trail.peekLast().position()) / seconds < TRAIL_MIN_SPEED) {
            return;
        }
        boolean master = holder == client.player && WarriorMastery.level(WarriorInput.state().experience())
                >= WarriorMastery.MAX_LEVEL;
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        int light = LightmapTextureManager.MAX_LIGHT_COORDINATE;
        Vector3f normal = new Vector3f(0.0f, 1.0f, 0.0f);
        TrailPoint previous = null;
        int index = 0;
        int size = trail.size();
        for (TrailPoint point : trail) {
            if (previous != null) {
                Vector3f a = worldToRender.transformPosition(previous.position(), new Vector3f());
                Vector3f b = worldToRender.transformPosition(point.position(), new Vector3f());
                Vector3f side = new Vector3f(b).sub(a).cross(a);
                if (side.lengthSquared() > 1.0E-10f) {
                    side.normalize().mul(look.trailWidth() * (1.0f - index / (float) size * 0.6f));
                    float fade = 1.0f - index / (float) size;
                    int[] color = master ? MASTER_TRAIL : mix(look.trailFrom(), look.trailTo(), 1.0f - fade, time);
                    int alpha = Math.round(170 * fade);
                    int alphaNext = Math.round(170 * (1.0f - (index + 1) / (float) size));
                    vertex(buffer, new Vector3f(a).sub(side), normal, color, alpha, light);
                    vertex(buffer, new Vector3f(a).add(side), normal, color, alpha, light);
                    vertex(buffer, new Vector3f(b).add(side), normal, color, alphaNext, light);
                    vertex(buffer, new Vector3f(b).sub(side), normal, color, alphaNext, light);
                }
            }
            previous = point;
            index++;
        }
    }

    /** A colour between two, with a faint rainbow shimmer running along. */
    private static int[] mix(int[] from, int[] to, float amount, float time) {
        int[] color = new int[3];
        for (int c = 0; c < 3; c++) {
            float shimmer = 18.0f * MathHelper.sin((time * 4.0f + amount * 3.0f + c * 2.1f));
            color[c] = Math.round(MathHelper.clamp(MathHelper.lerp(amount, from[c], to[c]) + shimmer, 0.0f, 255.0f));
        }
        return color;
    }

    private static void vertex(VertexConsumer buffer, Vector3f position, Vector3f normal, int[] color, int alpha,
                               int light) {
        buffer.vertex(position.x, position.y, position.z)
                .color(color[0], color[1], color[2], Math.max(0, Math.min(255, alpha)))
                .texture(0.5f, 0.5f)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(normal.x, normal.y, normal.z);
    }

    private void cleanup(long now) {
        if (now - lastCleanup < STALE_NANOS) {
            return;
        }
        lastCleanup = now;
        trails.values().removeIf(trail -> trail.isEmpty() || now - trail.peekFirst().nanos() > STALE_NANOS);
    }
}
