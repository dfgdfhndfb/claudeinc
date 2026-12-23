package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoRenderer;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.ranger.RangerEntityModels;
import com.example.bubblegun.client.ranger.RangerModels;
import com.example.bubblegun.client.ultimate.logic.AbyssHandLook;
import com.example.bubblegun.ultimate.core.HandAction;
import com.example.bubblegun.ultimate.entity.AbyssHandEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws an abyss hand of the Hands of the Abyss with its model ({@link AbyssHandLook}): standing where the entity
 * stands, turned to its facing, sized by its scale, mirrored for the left roles, its water see-through and its veins
 * glowing. The animation follows the tracked action exactly: it stands at {@code age - start + tickDelta} of the
 * action's animation, so every client shows the same moment; when the action changes, the one before it plays on
 * under the new one while the new one blends in ({@link AbyssHandLook#BLEND_SECONDS}).
 */
@Environment(EnvType.CLIENT)
public final class AbyssHandRenderer extends EntityRenderer<AbyssHandEntity> {

    private static final Identifier MODEL = Identifier.of(BubbleGunMod.MOD_ID, AbyssHandLook.MODEL);
    private static final Identifier TEXTURE = Identifier.of(BubbleGunMod.MOD_ID, AbyssHandLook.TEXTURE);
    /** The smallest scale drawn (a hand tracked with no size yet is drawn at this, not at nothing). */
    private static final float MIN_SCALE = 0.05f;
    private static final String ACTION_LAYER = "action";
    private static final String PREVIOUS_LAYER = "previous";

    /** One action as tracked: which, and the entity's age when it began. */
    private record Played(HandAction action, int start) {
    }

    /** What each hand played last and before that, to blend from one to the next. */
    private record Change(Played now, @Nullable Played before) {
    }

    private final Map<AbyssHandEntity, Change> changes = new WeakHashMap<>();

    /** A renderer for the abyss hand entity type. */
    public AbyssHandRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(AbyssHandEntity hand, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        GeoModel model = GeoResources.model(MODEL);
        GeoStates.State state = GeoStates.of(hand, model);
        animate(hand, state.controller(), tickDelta);
        matrices.push();
        float facing = MathHelper.lerpAngleDegrees(tickDelta, hand.prevYaw, hand.getYaw());
        RangerEntityModels.face(matrices, Vec3d.fromPolar(0.0f, facing));
        float scale = Math.max(MIN_SCALE, hand.scale());
        matrices.scale(scale, scale, scale);
        if (AbyssHandLook.mirrored(hand.role())) {
            matrices.scale(-1.0f, 1.0f, 1.0f);
        }
        RangerModels.toWeaponSpace(matrices);
        Identifier skin = GeoResources.loaded(MODEL) ? TEXTURE : MissingSprite.getMissingSpriteId();
        float distance = dispatcher.camera == null ? 0.0f
                : (float) dispatcher.camera.getPos().distanceTo(hand.getLerpedPos(tickDelta));
        GeoRenderer.render(model, state.pose(tickDelta), skin, null, matrices, consumers, light,
                OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, new GeoRenderer.Detail(distance, false, true, null));
        matrices.pop();
        super.render(hand, yaw, tickDelta, matrices, consumers, light);
    }

    /**
     * Stands the action's animation at its moment, and the one before it at its own under it while the new one
     * blends in.
     */
    private void animate(AbyssHandEntity hand, AnimationController controller, float tickDelta) {
        Played now = new Played(hand.action(), hand.actionStart());
        Change change = changes.get(hand);
        if (change == null) {
            // First seen (spawned, or come into view mid-action): no action to blend from.
            change = new Change(now, null);
            changes.put(hand, change);
        } else if (!change.now().equals(now)) {
            change = new Change(now, change.now());
            changes.put(hand, change);
        }
        float seconds = AbyssHandLook.seconds(hand.age, now.start(), tickDelta);
        float share = change.before() == null ? 1.0f : AbyssHandLook.blend(seconds);
        play(controller.layer(ACTION_LAYER), now.action(), seconds, share);
        Played before = change.before();
        if (before != null && share < 1.0f) {
            play(controller.layer(PREVIOUS_LAYER), before.action(),
                    AbyssHandLook.seconds(hand.age, before.start(), tickDelta), 1.0f - share);
        } else {
            controller.layer(PREVIOUS_LAYER).stop();
        }
    }

    /** Stands a layer at a moment of an action's animation with a weight (stops it if the animation is missing). */
    private static void play(AnimationController.Layer layer, HandAction action, float seconds, float weight) {
        GeoAnimation animation = GeoResources.animation(AbyssHandLook.animation(action));
        if (animation == null) {
            layer.stop();
            return;
        }
        layer.play(animation).time(seconds).weight(weight);
    }

    @Override
    public boolean shouldRender(AbyssHandEntity hand, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(hand, frustum, x, y, z)) {
            return true;
        }
        // A slam or a throw swings the hand well out of its hitbox: test a box round everything it can reach.
        Box box = hand.getBoundingBox();
        double reach = box.getLengthY() * AbyssHandLook.REACH;
        return frustum.isVisible(box.expand(reach, 0.0, reach).stretch(0.0, reach * 0.25, 0.0));
    }

    @Override
    public Identifier getTexture(AbyssHandEntity hand) {
        return TEXTURE;
    }
}
