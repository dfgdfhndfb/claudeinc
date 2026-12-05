package com.example.bubblegun.client.mop;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.client.anim.motion.MopMotion;
import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.client.model.JsonBoxModels;
import com.example.bubblegun.client.visual.TrailFx;
import com.example.bubblegun.mop.BubbleMopItem;
import com.example.bubblegun.mop.MopAnimation;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.WeaponVisuals;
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
 * Draws the Bubble Mop Spear wherever it appears: the handle model (wood, blue metal, turquoise inlays, glass
 * soap reservoirs, a crystal, glowing lines; scratched and cracked when worn) and a head of simulated fibers
 * ({@link MopFibers}) that lag, swing, fan out in a spin, squash on a hit and flare on a critical hit. While a
 * Soap Strike charges, the head glows, a film forms and finally a big trembling bubble wraps it. Fast swings
 * leave a short turquoise-to-rainbow trail (not in first person, to keep the view clear).
 *
 * <p>Who holds the mop is passed in {@link #HOLDER} by the held item mixin and the back renderer; without a
 * holder (inventory, item frames, the ground) the fibers rest in their calm shape.
 */
@Environment(EnvType.CLIENT)
public final class MopItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    /** The creature whose mop is being drawn, if any; set around held-item rendering. */
    public static final ThreadLocal<LivingEntity> HOLDER = new ThreadLocal<>();

    private static final Identifier TEXTURE = Identifier.of(BubbleGunMod.MOD_ID, "textures/item/bubble_mop_model.png");
    private static final Identifier WORN_TEXTURE =
            Identifier.of(BubbleGunMod.MOD_ID, "textures/item/bubble_mop_model_worn.png");
    private static final String GEOMETRY = "/assets/" + BubbleGunMod.MOD_ID + "/item_models/bubble_mop.json";
    private static final List<String> GROUPS = List.of("handle", "glass", "glow");

    private static final float BASE_SPLAY = 0.18f;
    private static final float SWEEP_SPLAY = 0.8f;
    private static final float TIGHT_SPLAY = 0.07f;
    private static final float FIBER_WIDTH = 0.045f;
    private static final float TIP_WIDTH = 0.02f;
    private static final long STALE_NANOS = 5_000_000_000L;
    private static final int TRAIL_SAMPLES = 10;
    private static final long TRAIL_NANOS = 250_000_000L;
    private static final float TRAIL_MIN_SPEED = 6.0f;
    private static final float HEAD_OFFSET = 0.25f;

    private static final int[] ROOT_COLOR = {230, 242, 255};
    private static final int[] TIP_COLOR = {113, 229, 232};
    private static final int[] WORN_COLOR = {176, 172, 160};

    private final Map<Long, MopFibers> fibers = new HashMap<>();
    private final Map<Long, Deque<TrailPoint>> trails = new HashMap<>();
    @Nullable
    private ModelPart model;
    private long lastCleanup;

    private record TrailPoint(Vector3f position, long nanos) {
    }

    private ModelPart model() {
        if (model == null) {
            model = JsonBoxModels.build(GEOMETRY, GROUPS, 0).createModel();
        }
        return model;
    }

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        LivingEntity holder = HOLDER.get();
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickDelta(true);
        matrices.push();
        matrices.translate(0.5f, 0.5f, 0.5f);
        place(matrices, mode, holder);

        boolean worn = BubbleMopItem.isWorn(stack);
        VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(worn ? WORN_TEXTURE : TEXTURE));
        ModelPart parts = model();
        parts.getChild("handle").render(matrices, buffer, light, overlay);
        parts.getChild("glass").render(matrices, buffer, light, overlay);
        parts.getChild("glow").render(matrices, buffer, LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay);

        boolean simulated = holder != null && mode != ModelTransformationMode.GUI
                && mode != ModelTransformationMode.GROUND && mode != ModelTransformationMode.FIXED;
        float strikeCharge = holder == null ? -1.0f : MopAnimations.strikeCharge(holder, tickDelta);
        float squash = 0.0f;
        boolean flare = false;
        float splay = BASE_SPLAY;
        float shimmer = 0.0f;
        if (holder != null) {
            shimmer = (float) holder.getAttributeValue(ModAttributes.BUBBLE_SHIMMER);
            MopAnimations.Playing flash = MopAnimations.flash(holder, tickDelta);
            if (flash != null) {
                float progress = flash.elapsed(holder, tickDelta) / flash.kind().ticks();
                squash = MopMotion.hitSquash(progress) * (flash.power() > 0.5f ? 1.0f : 0.7f);
                flare = flash.kind() == MopAnimation.CRIT;
            }
            MopAnimations.Playing move = MopAnimations.move(holder, tickDelta);
            if (move != null) {
                splay = switch (move.kind()) {
                    case SWEEP -> SWEEP_SPLAY;
                    case THRUST_CHARGE, STRIKE_CHARGE -> TIGHT_SPLAY;
                    default -> BASE_SPLAY;
                };
            }
        }
        boolean glowing = strikeCharge >= 0.0f || flare;
        float time = (holder == null ? 0.0f : holder.age + tickDelta) / 20.0f;

        Matrix4f toRender = new Matrix4f(matrices.peek().getPositionMatrix());
        Vector3f[][] points;
        long now = System.nanoTime();
        if (simulated) {
            boolean firstPerson = mode.isFirstPerson();
            Matrix4f renderToWorld = renderToWorld(client.gameRenderer.getCamera(), firstPerson);
            Matrix4f toWorld = new Matrix4f(renderToWorld).mul(toRender);
            long key = holder.getId() * 4L + (firstPerson ? 1 : mode == ModelTransformationMode.NONE ? 2 : 0);
            MopFibers state = fibers.computeIfAbsent(key, k -> new MopFibers());
            state.update(toWorld, splay, squash, now);
            Matrix4f worldToRender = new Matrix4f(renderToWorld).invert();
            points = new Vector3f[MopFibers.FIBERS][MopFibers.SEGMENTS + 1];
            for (int i = 0; i < MopFibers.FIBERS; i++) {
                for (int k = 0; k <= MopFibers.SEGMENTS; k++) {
                    points[i][k] = worldToRender.transformPosition(state.points[i][k], new Vector3f());
                }
            }
            if (!firstPerson && VisualConfig.get().trails()) {
                drawTrail(vertexConsumers, key, toWorld, worldToRender, now, shimmer, time);
            }
        } else {
            MopFibers calm = fibers.computeIfAbsent(-1L, k -> new MopFibers());
            calm.lastUsed = now;
            points = new Vector3f[MopFibers.FIBERS][MopFibers.SEGMENTS + 1];
            for (int i = 0; i < MopFibers.FIBERS; i++) {
                for (int k = 0; k <= MopFibers.SEGMENTS; k++) {
                    points[i][k] = toRender.transformPosition(calm.rest(i, k, BASE_SPLAY, 0.0f), new Vector3f());
                }
            }
        }
        VertexConsumer film = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        drawFibers(film, points, worn, glowing ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light, glowing,
                shimmer, time);
        if (strikeCharge >= 0.0f && simulated) {
            drawChargeBubble(matrices, film, strikeCharge, shimmer, time);
        }
        if (flare && simulated) {
            drawFlare(matrices, film, squash, time);
        }
        matrices.pop();
        cleanup(now);
    }

    /** Places the mop for the way it is shown; in hands the grip ends up in the fist. */
    private static void place(MatrixStack matrices, ModelTransformationMode mode, @Nullable LivingEntity holder) {
        switch (mode) {
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> {
                matrices.translate(0.0f, -0.1125f, 0.084f);
                // Turned in the fist so the pole points where the pose wants (along the arm in a thrust).
                if (holder != null) {
                    matrices.multiply(RotationAxis.POSITIVE_X.rotation(MopPoses.gripAngle(holder)));
                }
            }
            case GUI -> showDiagonally(matrices, 0.36f);
            case FIXED -> showDiagonally(matrices, 0.42f);
            case GROUND, HEAD -> showDiagonally(matrices, 0.5f);
            default -> {
                // First person and the back: placed by the caller.
            }
        }
    }

    /** Along the diagonal of the slot, head to the upper right, centred. */
    private static void showDiagonally(MatrixStack matrices, float scale) {
        matrices.scale(scale, scale, scale);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-45.0f));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));
        matrices.translate(0.0f, 0.0f, 1.1f);
    }

    /** From render space to world space: the camera rotation (first person draws in view space) and position. */
    private static Matrix4f renderToWorld(Camera camera, boolean firstPerson) {
        Vec3d position = camera.getPos();
        Matrix4f matrix = new Matrix4f().translation((float) position.x, (float) position.y, (float) position.z);
        if (firstPerson) {
            matrix.rotate(camera.getRotation());
        }
        return matrix;
    }

    private static void drawFibers(VertexConsumer buffer, Vector3f[][] points, boolean worn, int light,
                                   boolean glowing, float shimmer, float time) {
        for (int i = 0; i < MopFibers.FIBERS; i++) {
            float hash = MopFibers.hash(i + 31);
            if (worn && hash < 0.25f) {
                continue;
            }
            int segments = worn && hash < 0.45f ? MopFibers.SEGMENTS - 1 : MopFibers.SEGMENTS;
            boolean seeThrough = i % 4 == 0;
            for (int k = 0; k < segments; k++) {
                Vector3f a = points[i][k];
                Vector3f b = points[i][k + 1];
                Vector3f direction = new Vector3f(b).sub(a);
                Vector3f side = new Vector3f(direction).cross(a);
                if (side.lengthSquared() < 1.0E-10f || direction.lengthSquared() < 1.0E-10f) {
                    continue;
                }
                float along = k / (float) MopFibers.SEGMENTS;
                float alongNext = (k + 1) / (float) MopFibers.SEGMENTS;
                side.normalize();
                Vector3f normal = new Vector3f(side).cross(direction).normalize();
                int[] from = fiberColor(along, worn, glowing, shimmer, time, i);
                int[] to = fiberColor(alongNext, worn, glowing, shimmer, time, i);
                int alpha = seeThrough ? 140 : 225;
                float widthA = MathHelper.lerp(along, FIBER_WIDTH, TIP_WIDTH);
                float widthB = MathHelper.lerp(alongNext, FIBER_WIDTH, TIP_WIDTH);
                vertex(buffer, new Vector3f(side).mul(-widthA).add(a), normal, from, alpha, light);
                vertex(buffer, new Vector3f(side).mul(widthA).add(a), normal, from, alpha, light);
                vertex(buffer, new Vector3f(side).mul(widthB).add(b), normal, to, alpha - 25, light);
                vertex(buffer, new Vector3f(side).mul(-widthB).add(b), normal, to, alpha - 25, light);
            }
        }
    }

    /** White-blue fibers with turquoise tips, a hint of rainbow glints; greyed when worn, brighter when glowing. */
    private static int[] fiberColor(float along, boolean worn, boolean glowing, float shimmer, float time, int fiber) {
        float[] color = new float[3];
        for (int c = 0; c < 3; c++) {
            color[c] = MathHelper.lerp(along * along, ROOT_COLOR[c], TIP_COLOR[c]);
            if (worn) {
                color[c] = MathHelper.lerp(0.45f, color[c], WORN_COLOR[c]);
            }
        }
        float glint = 0.12f + 0.15f * Math.min(2.0f, shimmer);
        float hue = time * 0.05f + fiber * 0.13f + along;
        color[0] = MathHelper.lerp(glint, color[0], 200 + 55 * MathHelper.sin(hue * MathHelper.TAU));
        color[1] = MathHelper.lerp(glint, color[1], 200 + 55 * MathHelper.sin((hue + 0.33f) * MathHelper.TAU));
        color[2] = MathHelper.lerp(glint, color[2], 200 + 55 * MathHelper.sin((hue + 0.66f) * MathHelper.TAU));
        if (glowing) {
            color[0] = MathHelper.lerp(0.4f, color[0], 200);
            color[1] = MathHelper.lerp(0.4f, color[1], 255);
            color[2] = MathHelper.lerp(0.4f, color[2], 255);
        }
        return new int[] {clamp(color[0]), clamp(color[1]), clamp(color[2])};
    }

    private static int clamp(float value) {
        return Math.round(MathHelper.clamp(value, 0.0f, 255.0f));
    }

    /**
     * The Soap Strike's bubble on the mop head: a thin film forming between the fibers from a third of the
     * charge, then a big, growing, trembling bubble from two thirds.
     */
    private static void drawChargeBubble(MatrixStack matrices, VertexConsumer buffer, float charge, float shimmer,
                                         float time) {
        if (charge < 1.0f / 3.0f) {
            return;
        }
        matrices.push();
        matrices.translate(0.0f, 0.0f, MopFibers.ROOT_Z - HEAD_OFFSET);
        Vector3f camera = new Matrix4f(matrices.peek().getPositionMatrix()).invert()
                .transformPosition(new Vector3f());
        Vector3f sky = new Vector3f(0.6f, 0.75f, 1.0f);
        boolean big = charge >= 2.0f / 3.0f;
        float stage = big ? (charge - 2.0f / 3.0f) * 3.0f : (charge - 1.0f / 3.0f) * 3.0f;
        float radius = big ? 0.32f + 0.38f * stage : 0.18f + 0.06f * stage;
        BubbleShell.Look look = new BubbleShell.Look(time, 0.04f, big ? 0.03f + 0.09f * stage : 0.01f,
                shimmer + (big ? 1.0f + 1.5f * stage : 0.5f), big ? 1.0f : 0.5f, sky, 0.0f, !big);
        BubbleShell.sphere(matrices.peek(), buffer, LightmapTextureManager.MAX_LIGHT_COORDINATE, camera,
                BubbleShell.Shape.round(radius), look, big ? 14 : 10, 0.0f, 7);
        matrices.pop();
    }

    /** The bright rainbow glint of a critical hit on the mop head. */
    private static void drawFlare(MatrixStack matrices, VertexConsumer buffer, float strength, float time) {
        matrices.push();
        matrices.translate(0.0f, 0.0f, MopFibers.ROOT_Z - HEAD_OFFSET);
        Vector3f camera = new Matrix4f(matrices.peek().getPositionMatrix()).invert()
                .transformPosition(new Vector3f());
        BubbleShell.Look look = new BubbleShell.Look(time, 0.0f, 0.0f, 3.0f, 1.5f * strength,
                new Vector3f(1.0f, 1.0f, 1.0f), 0.0f, true);
        BubbleShell.sphere(matrices.peek(), buffer, LightmapTextureManager.MAX_LIGHT_COORDINATE, camera,
                BubbleShell.Shape.round(0.2f + 0.35f * (1.0f - strength)), look, 8, 0.0f, 11);
        matrices.pop();
    }

    /** A short ribbon behind the mop head when it moves fast. */
    private void drawTrail(VertexConsumerProvider consumers, long key, Matrix4f toWorld, Matrix4f worldToRender,
                           long now, float shimmer, float time) {
        Deque<TrailPoint> trail = trails.computeIfAbsent(key, k -> new ArrayDeque<>());
        Vector3f head = toWorld.transformPosition(new Vector3f(0.0f, 0.0f, MopFibers.ROOT_Z - HEAD_OFFSET),
                new Vector3f());
        trail.addFirst(new TrailPoint(head, now));
        while (trail.size() > TRAIL_SAMPLES || (!trail.isEmpty() && now - trail.peekLast().nanos() > TRAIL_NANOS)) {
            trail.removeLast();
        }
        if (trail.size() < 3) {
            return;
        }
        TrailPoint newest = trail.peekFirst();
        TrailPoint oldest = trail.peekLast();
        float seconds = Math.max(1.0E-3f, (newest.nanos() - oldest.nanos()) / 1.0E9f);
        float speed = newest.position().distance(oldest.position()) / seconds;
        if (speed < TRAIL_MIN_SPEED) {
            return;
        }
        TrailFx.emit(TrailFx.Source.MOP, key, newest.position().x, newest.position().y, newest.position().z,
                WeaponVisuals.of(ModItems.BUBBLE_MOP));
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        int light = LightmapTextureManager.MAX_LIGHT_COORDINATE;
        TrailPoint previous = null;
        int index = 0;
        for (TrailPoint point : trail) {
            if (previous != null) {
                Vector3f a = worldToRender.transformPosition(previous.position(), new Vector3f());
                Vector3f b = worldToRender.transformPosition(point.position(), new Vector3f());
                Vector3f side = new Vector3f(b).sub(a).cross(a);
                if (side.lengthSquared() > 1.0E-10f) {
                    side.normalize().mul(0.09f);
                    float fade = 1.0f - index / (float) trail.size();
                    float hue = time + index * 0.1f;
                    int[] color = shimmer > 0.0f
                            ? new int[] {clamp(180 + 75 * MathHelper.sin(hue * 6.0f)),
                                clamp(200 + 55 * MathHelper.sin(hue * 6.0f + 2.0f)),
                                clamp(220 + 35 * MathHelper.sin(hue * 6.0f + 4.0f))}
                            : TIP_COLOR;
                    Vector3f normal = new Vector3f(0.0f, 1.0f, 0.0f);
                    int alpha = Math.round(150 * fade);
                    int alphaNext = Math.round(150 * (1.0f - (index + 1) / (float) trail.size()));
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

    private static void vertex(VertexConsumer buffer, Vector3f position, Vector3f normal, int[] color, int alpha,
                               int light) {
        buffer.vertex(position.x, position.y, position.z)
                .color(color[0], color[1], color[2], Math.max(0, Math.min(255, alpha)))
                .texture(0.5f, 0.5f)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(normal.x, normal.y, normal.z);
    }

    /** Forgets fiber states and trails of mops not drawn for a while. */
    private void cleanup(long now) {
        if (now - lastCleanup < STALE_NANOS) {
            return;
        }
        lastCleanup = now;
        fibers.values().removeIf(state -> now - state.lastUsed > STALE_NANOS);
        trails.values().removeIf(trail -> trail.isEmpty() || now - trail.peekFirst().nanos() > STALE_NANOS);
    }
}
