package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.game.FxAnchors;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoPose;
import com.example.bubblegun.client.geo.GeoRenderer;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.ranger.logic.HoldStyle;
import com.example.bubblegun.client.ranger.logic.Placement;
import com.example.bubblegun.client.ranger.logic.Vec3;
import com.example.bubblegun.client.ranger.logic.WeaponPoseSolver;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * A ranger weapon in first person, replacing the vanilla held item: its Bedrock model drawn by code, placed every
 * frame by {@link WeaponPoseSolver} from procedural layers (drawn and put away, breathing and walking at rest,
 * swaying behind the view, carried while sprinting, brought up to the eye, kicked by recoil, turned over for
 * inspection), its mechanisms animated by {@link RangerWeaponAnimator}, and the player's own arms stretched from the
 * shoulders to its grips ({@link RangerArms}). While a scope has the view, the weapon is not drawn.
 *
 * <p>The weapon's bones the effects and arms need ({@code muzzle}, {@code eject}, {@code grip_r}, {@code grip_l}) are
 * recorded where they were drawn, after every animation. The renderer reports them through everything on the matrix
 * stack, and the game's hand pass starts that stack with the inverse of the camera's rotation (the model-view
 * matrix carries the rotation), so they are brought back into the space this drawing places things in (the inverse
 * of the stack's matrix when the drawing starts) for the arms, and turned into true view space with the model-view
 * matrix, moved from the hand's fixed field of view to the world's and into the world for the effects.
 */
@Environment(EnvType.CLIENT)
public final class RangerFirstPerson {

    /** The weapon is hidden once a scope has the view this far. */
    private static final float SCOPE_HIDES = 0.98f;
    /** The hand projection's fixed field of view, degrees (the game draws held items at 70 whatever the setting). */
    private static final double HAND_FOV_DEGREES = 70.0;
    private static final float PIXEL = 1.0f / 16.0f;

    private static final RangerWeaponAnimator ANIMATOR = new RangerWeaponAnimator();

    /** Collects where the anchored bones were drawn, in view space. */
    private static final class Sink implements GeoRenderer.Anchors {
        private final Map<String, Vector3f> drawn = new HashMap<>();

        @Override
        public boolean wants(String bone) {
            return RangerWeaponAnimator.ANCHORS.contains(bone);
        }

        @Override
        public void anchor(String bone, float x, float y, float z) {
            drawn.computeIfAbsent(bone, ignored -> new Vector3f()).set(x, y, z);
        }

        @Nullable
        private Vector3f get(String bone) {
            return drawn.get(bone);
        }
    }

    private static final Sink SINK = new Sink();

    private RangerFirstPerson() {
    }

    /**
     * Draws the main-hand ranger weapon in first person, with the arms holding it.
     *
     * @param equipProgress how far the vanilla hand has lowered it for switching items, 0 (up) .. 1 (down)
     */
    public static void render(AbstractClientPlayerEntity player, float tickDelta, ItemStack stack,
                              RangerHeld.Weapon weapon, float equipProgress, MatrixStack matrices,
                              VertexConsumerProvider consumers, int light) {
        if (RangerView.scope(tickDelta) >= SCOPE_HIDES) {
            return;
        }
        HoldStyle style = HoldStyle.of(weapon.entry().category());
        RangerModels.Anchors anchors = RangerModels.anchors(weapon.id());
        boolean mirrored = player.getMainArm() == Arm.LEFT;
        Vec3 eye = anchors.eye() != null ? anchors.eye() : style.defaultEye().scale(PIXEL);
        RangerAnimations.Played inspect = RangerAnimations.action(player, RangerEvent.INSPECT, tickDelta);
        float[] sway = RangerView.sway(tickDelta);
        WeaponPoseSolver.Input input = new WeaponPoseSolver.Input(style, eye, anchors.center(), mirrored,
                RangerView.aim(tickDelta), RangerView.sprint(tickDelta), equipProgress, player.age + tickDelta,
                player.limbAnimator.getPos(tickDelta), Math.min(1.0f, player.limbAnimator.getSpeed(tickDelta)),
                sway[0], sway[1], sway[2], RangerView.recoil(tickDelta),
                inspect == null ? -1.0f : inspect.progress(player, tickDelta));
        Placement placement = WeaponPoseSolver.solve(input);

        Identifier modelId = RangerModels.model(weapon.id());
        GeoModel model = GeoResources.model(modelId);
        Identifier texture = GeoResources.loaded(modelId) ? RangerModels.texture(weapon.id())
                : MissingSprite.getMissingSpriteId();
        GeoStates.State state = GeoStates.of(player, model);
        ANIMATOR.animate(state, player, stack);
        GeoPose pose = state.pose(tickDelta);
        ANIMATOR.adjust(pose, model, player, stack);

        SINK.drawn.clear();
        // Anchors come back through the whole stack: this brings them into the space placed in below.
        Matrix4f toLocal = new Matrix4f(matrices.peek().getPositionMatrix()).invert();
        matrices.push();
        matrices.translate(placement.translation().x(), placement.translation().y(), placement.translation().z());
        matrices.multiply(new Quaternionf(placement.rotation().x(), placement.rotation().y(),
                placement.rotation().z(), placement.rotation().w()));
        matrices.scale(placement.scale(), placement.scale(), placement.scale());
        RangerModels.toWeaponSpace(matrices);
        GeoRenderer.render(model, pose, texture, null, matrices, consumers, light, OverlayTexture.DEFAULT_UV,
                0xFFFFFFFF, new GeoRenderer.Detail(0.0f, stack.hasGlint(), false, SINK));
        matrices.pop();

        Vec3 gripRight = drawn("grip_r", toLocal, placement.apply(Vec3.ZERO));
        Vec3 gripLeft = anchors.gripLeft() == null ? null
                : drawn("grip_l", toLocal, placement.apply(anchors.gripLeft()));
        float offHand = style.twoHanded() ? 1.0f : RangerView.aim(tickDelta);
        RangerArms.draw(player, matrices, consumers, light, mirrored, gripRight, gripLeft, offHand);
        recordInWorld(player, tickDelta);
    }

    /**
     * Where a bone was drawn this frame, in the space the weapon was placed in, or its rest place there if it was
     * not drawn.
     *
     * @param toLocal the inverse of the stack's matrix when the drawing started
     */
    private static Vec3 drawn(String bone, Matrix4f toLocal, Vec3 fallback) {
        Vector3f point = SINK.get(bone);
        if (point == null) {
            return fallback;
        }
        Vector3f local = toLocal.transformPosition(new Vector3f(point));
        return new Vec3(local.x(), local.y(), local.z());
    }

    /**
     * Records the drawn bones as world positions for the effects. The hand is drawn with its own fixed field of
     * view, so each point is moved to where it shows on screen in the world's view.
     */
    private static void recordInWorld(AbstractClientPlayerEntity player, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        Camera camera = client.gameRenderer.getCamera();
        double worldFov = RangerView.adjustFov(client.options.getFov().getValue(), tickDelta);
        float stretch = (float) (Math.tan(Math.toRadians(worldFov) / 2.0)
                / Math.tan(Math.toRadians(HAND_FOV_DEGREES) / 2.0));
        Vec3d origin = camera.getPos();
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
        for (Map.Entry<String, Vector3f> entry : SINK.drawn.entrySet()) {
            // Into true view space, stretched to the world's field of view, then turned into the world.
            Vector3f view = modelView.transformPosition(new Vector3f(entry.getValue())).mul(stretch, stretch, 1.0f);
            camera.getRotation().transform(view);
            FxAnchors.record(player, entry.getKey(), origin.x + view.x, origin.y + view.y, origin.z + view.z);
        }
    }

    /**
     * Whether the vanilla hand should keep a ranger weapon raised although its stack changed (the server rewrites the
     * stack with every shot as its magazine changes): the same weapon is still in the hand.
     */
    public static boolean steady(ItemStack shown, ItemStack inHand) {
        RangerHeld.Weapon weapon = RangerHeld.of(shown);
        return weapon != null && weapon == RangerHeld.of(inHand);
    }
}
