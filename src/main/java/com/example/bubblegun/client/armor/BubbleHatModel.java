package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;

/**
 * Geometry of the bubble hat: a band around the top of the head, a big round-ish bubble sitting on it
 * (a core cube plus slabs sticking out on every axis, so it reads as round), and a crown for the top set.
 *
 * <p>Coordinates are model pixels with y pointing down and 0 at the top of the head; the bubble's base is at 0,
 * so the wobble turns it around where it sits. The texture layout (128x64) matches the boxes below and is painted
 * by {@code tools/generate_armor_assets.py}.
 */
@Environment(EnvType.CLIENT)
public final class BubbleHatModel {

    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "bubble_hat"), "main");

    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 64;

    private BubbleHatModel() {
    }

    /** The boxes of the hat and where they sit in the texture. */
    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        root.addChild("band", ModelPartBuilder.create().uv(0, 0).cuboid(-4.5f, -1.0f, -4.5f, 9, 2, 9),
                ModelTransform.NONE);
        root.addChild("bubble", ModelPartBuilder.create()
                        .uv(0, 11).cuboid(-5.0f, -11.0f, -5.0f, 10, 10, 10)
                        .uv(0, 31).cuboid(-6.0f, -10.0f, -4.0f, 12, 8, 8)
                        .uv(40, 11).cuboid(-4.0f, -10.0f, -6.0f, 8, 8, 12)
                        .uv(40, 0).cuboid(-4.0f, -12.0f, -4.0f, 8, 1, 8),
                ModelTransform.NONE);
        root.addChild("crown", ModelPartBuilder.create()
                        .uv(80, 0).cuboid(-3.0f, -13.5f, -3.0f, 6, 2, 6)
                        .uv(80, 8).cuboid(-3.0f, -15.0f, -0.5f, 1, 2, 1)
                        .uv(80, 8).cuboid(2.0f, -15.0f, -0.5f, 1, 2, 1)
                        .uv(80, 8).cuboid(-0.5f, -15.5f, -3.0f, 1, 2, 1)
                        .uv(80, 8).cuboid(-0.5f, -15.5f, 2.0f, 1, 2, 1),
                ModelTransform.NONE);
        return TexturedModelData.of(data, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    /** The parts of a baked hat, for drawing. */
    public record Parts(ModelPart band, ModelPart bubble, ModelPart crown) {

        /** Picks the parts out of the baked model root. */
        public static Parts of(ModelPart root) {
            return new Parts(root.getChild("band"), root.getChild("bubble"), root.getChild("crown"));
        }
    }
}
