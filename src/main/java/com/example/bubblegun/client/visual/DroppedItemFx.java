package com.example.bubblegun.client.visual;

import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.client.warrior.BoxQuads;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.RarityVisuals;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * How the mod's items look lying on the ground, by rarity: from uncommon up sparks of the rarity's colour rise
 * off them (more often for rarer ones); epic items stand in a short pillar of light, legendary ones in a tall
 * golden one and mythic ones in a tall pillar running through the rainbow, so a precious drop is easy to find.
 * The pillar softly breathes. Sparks follow the particle settings, pillars the glow setting.
 */
@Environment(EnvType.CLIENT)
public final class DroppedItemFx {

    private static final float BEAM_BASE = 0.1f;
    private static final float CORE_HALF_WIDTH = 0.04f;
    private static final float HALO_HALF_WIDTH = 0.14f;
    private static final int CORE_ALPHA = 200;
    private static final int HALO_ALPHA = 80;
    private static final float BREATH_SPEED = 0.08f;

    private static final Map<ItemEntity, Integer> LAST_SPARK_AGE = new WeakHashMap<>();

    private DroppedItemFx() {
    }

    /**
     * Called after a dropped item is drawn, with the matrices at the item entity's position.
     *
     * @param tickDelta progress to the next tick
     */
    public static void render(ItemEntity item, float tickDelta, MatrixStack matrices,
                              VertexConsumerProvider consumers) {
        ItemStack stack = item.getStack();
        if (!RarityVisuals.isModItem(stack)) {
            return;
        }
        AccessoryRarity rarity = RarityVisuals.of(stack);
        if (rarity == AccessoryRarity.COMMON) {
            return;
        }
        float time = item.age + tickDelta;
        int color = RarityVisuals.color(rarity, time);
        float height = beamHeight(rarity);
        if (height > 0.0f && VisualConfig.get().glow()) {
            beam(matrices, consumers, color, height, time);
        }
        sparks(item, rarity, color);
    }

    /** How tall the pillar of light of a rarity is, 0 for none. */
    private static float beamHeight(AccessoryRarity rarity) {
        return switch (rarity) {
            case COMMON, UNCOMMON, RARE -> 0.0f;
            case EPIC -> 1.0f;
            case LEGENDARY -> 2.5f;
            case MYTHIC -> 3.0f;
        };
    }

    /** Ticks between the sparks of a rarity. */
    private static int sparkInterval(AccessoryRarity rarity) {
        return switch (rarity) {
            case COMMON, UNCOMMON -> 20;
            case RARE -> 10;
            case EPIC -> 7;
            case LEGENDARY -> 5;
            case MYTHIC -> 4;
        };
    }

    /** A pillar of light facing the camera: a bright core in a soft halo, fading out upwards. */
    private static void beam(MatrixStack matrices, VertexConsumerProvider consumers, int color, float height,
                             float time) {
        float breath = 0.8f + 0.2f * MathHelper.sin(time * BREATH_SPEED);
        float cameraYaw = MinecraftClient.getInstance().gameRenderer.getCamera().getYaw();
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-cameraYaw));
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        MatrixStack.Entry entry = matrices.peek();
        column(buffer, entry, HALO_HALF_WIDTH, height, color, Math.round(HALO_ALPHA * breath));
        column(buffer, entry, CORE_HALF_WIDTH, height, color, Math.round(CORE_ALPHA * breath));
        matrices.pop();
    }

    private static void column(VertexConsumer buffer, MatrixStack.Entry entry, float halfWidth, float height,
                               int color, int alpha) {
        BoxQuads.quad(buffer, entry, new Vector3f(-halfWidth, BEAM_BASE, 0.0f), new Vector3f(halfWidth, BEAM_BASE,
                0.0f), new Vector3f(halfWidth, BEAM_BASE + height, 0.0f), new Vector3f(-halfWidth,
                BEAM_BASE + height, 0.0f), color, alpha, color, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
    }

    /** Sparks rising off the item now and then (once per tick at most, however fast the frames come). */
    private static void sparks(ItemEntity item, AccessoryRarity rarity, int color) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.isPaused() || item.age % sparkInterval(rarity) != 0) {
            return;
        }
        Integer last = LAST_SPARK_AGE.put(item, item.age);
        if (last != null && last == item.age) {
            return;
        }
        Random random = item.getWorld().getRandom();
        item.getWorld().addParticle(BubbleParticles.MAGIC_SPARK.of(color, 0.6f),
                item.getX() + (random.nextDouble() - 0.5) * 0.4, item.getY() + 0.1 + random.nextDouble() * 0.3,
                item.getZ() + (random.nextDouble() - 0.5) * 0.4, 0.0, 0.03, 0.0);
    }
}
