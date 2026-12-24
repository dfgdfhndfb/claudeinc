package com.example.bubblegun.client.summoner;

import com.example.bubblegun.client.geo.GeoPose;
import com.example.bubblegun.client.geo.GeoRenderer;
import com.example.bubblegun.client.geo.TidefishMeshModel;
import com.example.bubblegun.summoner.wild.TidefishEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/** Renders the test fish through the indexed polygon-mesh pipeline, with a per-bone animated GeoPose. */
@Environment(EnvType.CLIENT)
public final class TidefishMeshRenderer extends EntityRenderer<TidefishEntity> {
    private static final Identifier TEXTURE = Identifier.of("bubblegun", "textures/entity/tidefish.png");
    private final GeoPose pose = new GeoPose(TidefishMeshModel.MODEL.boneCount());

    public TidefishMeshRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.85f;
    }

    @Override
    public Identifier getTexture(TidefishEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(TidefishEntity fish, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        float time = fish.age + tickDelta;
        boolean swimming = fish.isTouchingWater();
        float speed = (float) fish.getVelocity().horizontalLength();
        float swim = swimming ? Math.min(1.0f, 0.35f + speed * 2.2f) : 0.0f;
        float flop = !swimming && fish.isOnGround() ? (float) Math.sin(time * 0.95f) : 0.0f;
        float tailWave = (float) Math.sin(time * (swimming ? 0.72f : 1.05f));

        pose.reset();
        // Scale the root bone around its own pivot; child bones inherit this scale without moving the entity anchor.
        pose.scale(TidefishMeshModel.BODY, 3.2f, 3.2f, 3.2f);
        pose.rotate(TidefishMeshModel.BODY, 0.04f * (float)Math.sin(time * 0.22f) + flop * 0.22f,
                0.0f, flop * 0.18f);
        pose.rotate(TidefishMeshModel.TAIL, 0.0f, 0.48f * tailWave * (0.25f + swim * 0.75f), 0.0f);
        pose.rotate(TidefishMeshModel.TAIL_FIN, 0.0f, 0.0f, 0.10f * (float)Math.sin(time * 0.9f));
        pose.rotate(TidefishMeshModel.DORSAL_FIN, 0.08f * (float)Math.sin(time * 0.4f), 0, 0);
        pose.rotate(TidefishMeshModel.LEFT_FIN, 0.0f, 0.0f,
                0.25f * (float)Math.sin(time * 0.65f) + flop * 0.2f);
        pose.rotate(TidefishMeshModel.RIGHT_FIN, 0.0f, 0.0f,
                -0.25f * (float)Math.sin(time * 0.65f) - flop * 0.2f);
        pose.move(TidefishMeshModel.BODY, 0.0f, swimming ? (float)Math.sin(time * 0.3f) * 0.2f : Math.abs(flop) * 0.45f, 0);

        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f - fish.getYaw()));
        // Keep the original entity-relative placement; sizing is handled by the root bone pose above.
        matrices.translate(0.0f, 1.75f, 0.0f);
        matrices.scale(1.0f / 16.0f, -1.0f / 16.0f, -1.0f / 16.0f);
        GeoRenderer.render(TidefishMeshModel.MODEL, pose, TEXTURE, null, matrices, consumers, light,
                OverlayTexture.DEFAULT_UV, 0xFFFFFFFF);
        matrices.pop();
        super.render(fish, yaw, tickDelta, matrices, consumers, light);
    }
}
