package com.example.bubblegun.client.summoner;

import com.example.bubblegun.client.summon.GlowingEyesFeatureRenderer;
import com.example.bubblegun.client.visual.CreatureScale;
import com.example.bubblegun.summon.AnimatedCreature;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Draws a summoner-expansion creature: its translucent model, an optional glowing layer (eyes, cores) and its
 * size. Creatures do not topple over when they die like vanilla mobs; their own death animation plays instead.
 *
 * @param <T> the creature's entity class
 */
@Environment(EnvType.CLIENT)
public class CreatureRenderer<T extends MobEntity & AnimatedCreature> extends MobEntityRenderer<T, CreatureModel<T>> {

    private final Identifier texture;
    private final float scale;

    /**
     * @param glowTexture a texture with only the glowing bits painted, or {@code null} for none
     * @param scale       the model's drawn size
     * @param shadow      the shadow's radius, in blocks
     */
    public CreatureRenderer(EntityRendererFactory.Context context, CreatureModel<T> model, Identifier texture,
                            @Nullable Identifier glowTexture, float scale, float shadow) {
        super(context, model, shadow);
        this.texture = texture;
        this.scale = scale;
        if (glowTexture != null) {
            addFeature(new GlowingEyesFeatureRenderer<>(this, glowTexture));
        }
    }

    @Override
    public Identifier getTexture(T entity) {
        return texture;
    }

    @Override
    protected void scale(T entity, MatrixStack matrices, float amount) {
        matrices.scale(scale, scale, scale);
        CreatureScale.apply(entity, matrices, amount);
    }

    @Override
    protected float getLyingAngle(T entity) {
        return 0.0f;
    }
}
