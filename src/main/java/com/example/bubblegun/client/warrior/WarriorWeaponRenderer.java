package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.client.visual.TrailFx;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.WeaponVisuals;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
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
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Draws a warrior weapon wherever it appears, from its box model ({@code item_models/<id>.json}, generated with its
 * texture by {@code tools/generate_warrior_assets.py}): the solid {@code body}, the see-through {@code glass} and
 * the full-bright {@code glow}. The weapon lies along -z from the grip at the origin (units: pixels).
 *
 * <p>In hands it also shows the weapon's state: while it charges, a bubble of energy swells around its core; a
 * critical hit flares there; and fast blows leave a trail behind the tip in the weapon's colours (golden at
 * Master mastery). Who holds it is passed in {@link #HOLDER} by the held item mixin.
 *
 * <p>A paired weapon (twin blades, gauntlets) has a second half with its own model ({@code off} look), drawn when
 * the weapon is shown in the holder's off hand, and crossed over the first in the inventory. A half that is away
 * from the hand (see {@link #whenAway}) is not drawn there, or is replaced by a stand-in.
 */
@Environment(EnvType.CLIENT)
public final class WarriorWeaponRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    /** The creature whose weapon is being drawn, if any; set around held-item rendering. */
    public static final ThreadLocal<LivingEntity> HOLDER = new ThreadLocal<>();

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
     * @param centerZ    distance of the model's middle from the grip along -z, in pixels (centring in the
     *                   inventory)
     */
    public record Look(String id, float tipZ, float coreZ, float trailWidth, int[] trailFrom, int[] trailTo,
                       float guiScale, float centerZ) {

        /** A look whose model runs from the grip to the tip, so its middle is halfway to the tip. */
        public Look(String id, float tipZ, float coreZ, float trailWidth, int[] trailFrom, int[] trailTo,
                    float guiScale) {
            this(id, tipZ, coreZ, trailWidth, trailFrom, trailTo, guiScale, tipZ * 0.5f);
        }
    }

    private record TrailPoint(Vector3f position, long nanos) {
    }

    /**
     * Whether a half of a weapon is away from the holder's hand (thrown, or out on its chain), so the hand shows
     * something else.
     */
    @FunctionalInterface
    public interface AwayCheck {

        /** @param offHand the half in the off hand rather than the main hand */
        boolean away(LivingEntity holder, boolean offHand);
    }

    private final Look main;
    @Nullable
    private final Look off;
    @Nullable
    private AwayCheck awayCheck;
    @Nullable
    private Look awayLook;
    @Nullable
    private Look restLook;
    @Nullable
    private String dockedId;
    private float dockedZ;
    private final Map<Long, Deque<TrailPoint>> trails = new HashMap<>();
    private long lastCleanup;

    /** A renderer for a single weapon. */
    public WarriorWeaponRenderer(Look look) {
        this(look, null);
    }

    /** A renderer for a weapon with an optional second half drawn in the off hand ({@code null} if single). */
    public WarriorWeaponRenderer(Look look, @Nullable Look off) {
        this.main = look;
        this.off = off;
    }

    /**
     * Makes a hand whose half is away show {@code standIn} instead (a chain's handle without its blade), or nothing
     * if it is null (a thrown chakram).
     *
     * @return this renderer
     */
    public WarriorWeaponRenderer whenAway(AwayCheck check, @Nullable Look standIn) {
        this.awayCheck = check;
        this.awayLook = standIn;
        return this;
    }

    /**
     * Makes the weapon look different in the hand while no move plays: {@code standIn} with the model
     * {@code dockedId} attached {@code dockedZ} pixels along it (a chainblade with its blade docked on the handle,
     * the chain wound away). Any move shows the whole weapon again.
     *
     * @return this renderer
     */
    public WarriorWeaponRenderer restingAs(Look standIn, String dockedId, float dockedZ) {
        this.restLook = standIn;
        this.dockedId = dockedId;
        this.dockedZ = dockedZ;
        return this;
    }

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light, int overlay) {
        LivingEntity holder = HOLDER.get();
        boolean handMode = mode.isFirstPerson() || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;
        if (holder == null || !handMode) {
            matrices.push();
            matrices.translate(0.5f, 0.5f, 0.5f);
            if (off != null) {
                matrices.push();
                showDiagonally(matrices, mode, off, true);
                WarriorModels.draw(off.id(), matrices, consumers, light, overlay);
                matrices.pop();
            }
            showDiagonally(matrices, mode, main, false);
            WarriorModels.draw(main.id(), matrices, consumers, light, overlay);
            matrices.pop();
            return;
        }
        boolean leftMode = mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND;
        boolean offHand = leftMode == (holder.getMainArm() == Arm.RIGHT);
        boolean offHalf = offHand && off != null;
        Look look = offHalf ? off : main;
        if (awayCheck != null && awayCheck.away(holder, offHalf)) {
            if (awayLook == null) {
                return;
            }
            look = awayLook;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickDelta(true);
        boolean docked = restLook != null && dockedId != null && look == main
                && WarriorAnimations.move(holder, tickDelta) == null;
        if (docked) {
            look = restLook;
        }
        matrices.push();
        matrices.translate(0.5f, 0.5f, 0.5f);
        if (!mode.isFirstPerson()) {
            holdInFist(matrices, holder, offHalf);
        }
        WarriorModels.draw(look.id(), matrices, consumers, light, overlay);
        if (docked) {
            matrices.push();
            matrices.translate(0.0f, 0.0f, -dockedZ * PIXEL);
            WarriorModels.draw(dockedId, matrices, consumers, light, overlay);
            matrices.pop();
        }
        float time = (holder.age + tickDelta) / 20.0f;
        VertexConsumer film = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        float charge = WarriorAnimations.charge(holder, tickDelta);
        if (WarriorAnimations.charging(holder, tickDelta) && charge > 0.05f) {
            coreBubble(matrices, film, look, 0.12f + 0.3f * charge, 0.5f + 1.5f * charge,
                    charge >= 1.0f ? 1.0f : 0.6f, time);
        }
        WarriorAnimations.Playing flash = WarriorAnimations.flash(holder, tickDelta);
        if (flash != null && flash.move() == WarriorMove.CRIT) {
            float progress = flash.elapsed(holder, tickDelta) / 10.0f;
            coreBubble(matrices, film, look, 0.2f + 0.4f * progress, 3.0f, 1.5f * (1.0f - progress), time);
        }
        WarriorAnimations.Playing move = WarriorAnimations.move(holder, tickDelta);
        if (move != null && move.move() == WarriorMove.EQUIP) {
            float progress = move.elapsed(holder, tickDelta) / 16.0f;
            coreBubble(matrices, film, look, 0.1f + 0.35f * progress, 2.0f, 1.2f * (1.0f - progress), time);
        }
        if (!mode.isFirstPerson() && VisualConfig.get().trails()) {
            trail(consumers, holder, look, WeaponVisuals.of(stack), offHalf, matrices, time);
        }
        matrices.pop();
        cleanup(System.nanoTime());
    }

    /** In third person: the grip ends up in the fist, turned as the holder's pose says. */
    private static void holdInFist(MatrixStack matrices, LivingEntity holder, boolean offHand) {
        matrices.translate(0.0f, -0.1125f, 0.084f);
        float[] grip = WarriorPoses.grip(holder, offHand);
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(grip[0]));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(grip[1]));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(grip[2]));
    }

    /**
     * Along the diagonal of the slot (or of the item frame, or on the ground), tip to the upper right (to the upper
     * left if {@code mirrored}, for a pair's second half), centred on the weapon's middle.
     */
    private static void showDiagonally(MatrixStack matrices, ModelTransformationMode mode, Look look,
                                       boolean mirrored) {
        float scale = switch (mode) {
            case FIXED -> look.guiScale() * 1.15f;
            case GROUND, HEAD -> look.guiScale() * 1.3f;
            default -> look.guiScale();
        };
        matrices.scale(scale, scale, scale);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(mirrored ? 45.0f : -45.0f));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));
        matrices.translate(0.0f, 0.0f, look.centerZ() * PIXEL);
    }

    /** A glowing bubble of energy around the weapon's core. */
    private static void coreBubble(MatrixStack matrices, VertexConsumer buffer, Look look, float radius,
                                   float shimmer, float alpha, float time) {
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
    private void trail(VertexConsumerProvider consumers, LivingEntity holder, Look look,
                       @Nullable WeaponVisuals.Look visuals, boolean offHand, MatrixStack matrices, float time) {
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
        long key = holder.getId() * 2L + (offHand ? 1L : 0L);
        Deque<TrailPoint> trail = trails.computeIfAbsent(key, id -> new ArrayDeque<>());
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
        Vector3f tip = trail.peekFirst().position();
        TrailFx.emit(offHand ? TrailFx.Source.WARRIOR_OFF : TrailFx.Source.WARRIOR_MAIN, holder.getId(), tip.x, tip.y,
                tip.z, visuals);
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
