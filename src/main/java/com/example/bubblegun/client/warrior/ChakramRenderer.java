package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.anim.motion.warrior.WeaponAnchors;
import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.client.slash.EffectMesh;
import com.example.bubblegun.client.slash.SlashLayers;
import com.example.bubblegun.client.slash.SlashTextures;
import com.example.bubblegun.client.slash.WeaponSlashes;
import com.example.bubblegun.client.visual.TrailFx;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.WeaponVisuals;
import com.example.bubblegun.warrior.weapon.ChakramEntity;
import com.example.bubblegun.warrior.weapon.HandAnchor;
import com.example.bubblegun.warrior.weapon.WarriorWeapons;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.List;

/**
 * Draws a Royal Chakram in flight: its own model ({@code royal_chakrams} or the off hand's
 * {@code royal_chakrams_off}) lying almost flat, tilted into its flight and spinning fast around its centre, with a
 * ring of light spinning round its rim (three arcs chasing each other, so the spin shows), and a swept trail
 * behind it as wide as the disc ({@link WeaponSlashes}): gold on the way out, turquoise and brighter on the way
 * back, when a faint thread of light also draws it to its owner's hand.
 */
@Environment(EnvType.CLIENT)
public class ChakramRenderer extends EntityRenderer<ChakramEntity> {

    /** Distance of the disc's centre from the model's grip, in pixels. */
    public static final float DISC_CENTER = 4.5f;
    private static final float PIXEL = 1.0f / 16.0f;
    private static final float SPIN_PER_TICK = 0.95f;
    private static final float TILT = 0.3f;
    private static final double SHED_SPEED_SQUARED = 0.04;
    private static final String WEAPON_ID = "royal_chakrams";
    private static final int GOLD = 0xFFD76A;
    private static final int TURQUOISE = 0x40E8D8;
    private static final float RING_INNER = 5.0f * PIXEL;
    private static final float RING_OUTER = 9.5f * PIXEL;
    private static final int RING_SEGMENTS = 24;
    private static final int THREAD_POINTS = 12;
    private static final float THREAD_WIDTH = 0.12f;
    /** The line the flight trail sweeps: across the disc, at right angles to its flight (model pixels). */
    private static final WeaponAnchors FLIGHT = new WeaponAnchors(new WeaponAnchors.Point(0.0f, 0.0f, 0.0f), null,
            new WeaponAnchors.Point(0.0f, 0.0f, -1.0f), List.of(new WeaponAnchors.Blade(
                    List.of(new WeaponAnchors.Point(-7.5f, 0.0f, 0.0f), new WeaponAnchors.Point(0.0f, 0.0f, 0.0f),
                            new WeaponAnchors.Point(7.5f, 0.0f, 0.0f)),
                    List.of(new WeaponAnchors.Edge(
                            List.of(new WeaponAnchors.Point(-7.5f, 0.0f, 0.0f),
                                    new WeaponAnchors.Point(7.5f, 0.0f, 0.0f)),
                            List.of(new WeaponAnchors.Point(0.0f, 0.0f, -1.0f),
                                    new WeaponAnchors.Point(0.0f, 0.0f, -1.0f)))), true)));

    public ChakramRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(ChakramEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ChakramEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        Vec3d position = entity.getLerpedPos(tickDelta);
        Vec3d velocity = entity.getVelocity();
        float heading = velocity.horizontalLengthSquared() > 1.0e-4
                ? (float) Math.atan2(velocity.x, velocity.z) : 0.0f;
        float time = entity.age + tickDelta;
        boolean returning = entity.phase() == ChakramEntity.Phase.RETURN;
        String model = entity.offHand() ? "royal_chakrams_off" : "royal_chakrams";
        int color = returning ? TURQUOISE : GOLD;
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(heading));
        // The flight trail, swept by a line across the disc that does not spin with it.
        WeaponSlashes.flying(entity, 0, WEAPON_ID, FLIGHT, color, returning ? 1.3f : 1.0f, returning ? 1 : 0,
                matrices, consumers, (ghostMatrices, ghostConsumers, ghostColor) -> {
                    ghostMatrices.multiply(RotationAxis.POSITIVE_X.rotation(TILT));
                    ghostMatrices.multiply(RotationAxis.POSITIVE_Z.rotation((float) (Math.PI / 2.0)));
                    ghostMatrices.translate(0.0f, 0.0f, DISC_CENTER * PIXEL);
                    WarriorModels.drawGhost(model, ghostMatrices, ghostConsumers, ghostColor);
                });
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(TILT));
        // The model's disc stands in its y-z plane: lay it flat, then spin it about its own centre.
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation((float) (Math.PI / 2.0)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(time * SPIN_PER_TICK));
        matrices.translate(0.0f, 0.0f, DISC_CENTER * PIXEL);
        WarriorModels.draw(model, matrices, consumers, light, OverlayTexture.DEFAULT_UV);
        if (VisualConfig.get().weaponTrails()) {
            spinRing(matrices, consumers, color, returning);
        }
        matrices.pop();
        if (VisualConfig.get().weaponTrails() && returning && entity.getOwner() instanceof PlayerEntity owner) {
            thread(matrices, consumers, position, HandAnchor.hand(owner, entity.offHand(), tickDelta));
        }
        if (VisualConfig.get().trails() && velocity.lengthSquared() > SHED_SPEED_SQUARED) {
            TrailFx.emit(TrailFx.Source.CHAKRAM, entity.getId(), position.x, position.y, position.z,
                    WeaponVisuals.of(WarriorWeapons.ROYAL_CHAKRAMS));
        }
        super.render(entity, yaw, tickDelta, matrices, consumers, light);
    }

    /** The ring of light round the spinning disc's rim, in the disc's plane (y-z of the model). */
    private static void spinRing(MatrixStack matrices, VertexConsumerProvider consumers, int color,
                                 boolean returning) {
        MatrixStack.Entry entry = matrices.peek();
        VertexConsumer buffer = consumers.getBuffer(SlashLayers.glow(SlashTextures.CHAKRAM_RING));
        Vector3f center = new Vector3f(0.0f, 0.0f, -DISC_CENTER * PIXEL);
        EffectMesh.ring(buffer, entry, center, new Vector3f(0.0f, 1.0f, 0.0f), new Vector3f(0.0f, 0.0f, 1.0f),
                RING_INNER, RING_OUTER, RING_SEGMENTS, 0.0f, color, returning ? 0.95f : 0.7f, true);
    }

    /** A faint thread of light drawing a returning chakram back to the hand. */
    private void thread(MatrixStack matrices, VertexConsumerProvider consumers, Vec3d from, Vec3d hand) {
        Vec3d camera = dispatcher.camera.getPos();
        Vector3f[] points = new Vector3f[THREAD_POINTS];
        float[] strengths = new float[THREAD_POINTS];
        Vec3d span = hand.subtract(from);
        for (int index = 0; index < THREAD_POINTS; index++) {
            float share = index / (float) (THREAD_POINTS - 1);
            // A gentle sag, as if the thread had weight.
            double sag = Math.sin(share * Math.PI) * span.length() * 0.06;
            points[index] = new Vector3f((float) (span.x * share), (float) (span.y * share - sag),
                    (float) (span.z * share));
            strengths[index] = 0.35f * (1.0f - share * 0.7f);
        }
        Vector3f eye = new Vector3f((float) (camera.x - from.x), (float) (camera.y - from.y),
                (float) (camera.z - from.z));
        EffectMesh.strip(consumers.getBuffer(SlashLayers.glow(SlashTextures.CUT)), matrices.peek(), points,
                strengths, eye, THREAD_WIDTH, TURQUOISE, true);
    }

    @Override
    public Identifier getTexture(ChakramEntity entity) {
        return BubbleShell.TEXTURE;
    }
}
