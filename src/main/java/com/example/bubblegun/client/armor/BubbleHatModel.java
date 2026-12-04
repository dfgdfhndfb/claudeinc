package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.anim.motion.HatMotion;
import com.example.bubblegun.client.model.RigModels;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;

/**
 * Model layer of the bubble hat. Geometry and motion live in {@link HatMotion} (shared with the animation preview).
 */
@Environment(EnvType.CLIENT)
public final class BubbleHatModel {

    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "bubble_hat"), "main");

    private BubbleHatModel() {
    }

    /** The boxes of the hat and where they sit in the texture. */
    public static TexturedModelData getTexturedModelData() {
        return RigModels.texturedModelData(HatMotion.SPEC);
    }
}
