package com.example.bubblegun.client.mop;

import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.mop.MopAnimation;
import com.example.bubblegun.mop.MopAnimationPayload;
import com.example.bubblegun.mop.MopCooldownPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

/**
 * Client side of the Bubble Mop Spear: the item renderer, the strike bubble renderer, the input, the HUD,
 * the animation messages and the small ambient effects (soap drops flung off a swing, bubbles rising from the
 * fibers, sparks along the pole while a Soap Strike charges).
 */
@Environment(EnvType.CLIENT)
public final class MopClient {

    /** Rough distance from the eyes to the mop head, for effects drawn in the world. */
    private static final double HEAD_DISTANCE = 2.3;

    private MopClient() {
    }

    /** Registers everything. Call once from the client entrypoint. */
    public static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.BUBBLE_MOP, new MopItemRenderer());
        EntityRendererRegistry.register(ModEntities.SOAP_STRIKE, SoapStrikeEntityRenderer::new);
        MopInput.register();
        MopHud.register();
        ClientPlayNetworking.registerGlobalReceiver(MopAnimationPayload.ID, (payload, context) -> {
            MopAnimation animation = MopAnimation.byIndex(payload.animation());
            Entity entity = context.client().world == null ? null
                    : context.client().world.getEntityById(payload.entityId());
            if (animation != null && entity != null) {
                MopAnimations.play(entity, animation, payload.power());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(MopCooldownPayload.ID, (payload, context) ->
                MopInput.setCooldowns(payload.sweepTicks(), payload.sweepTotal(), payload.strikeTicks(),
                        payload.strikeTotal()));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            MopAnimations.clear();
            MopInput.reset();
        });
        ClientTickEvents.END_WORLD_TICK.register(MopClient::tickEffects);
    }

    private static void tickEffects(ClientWorld world) {
        Random random = world.getRandom();
        for (PlayerEntity player : world.getPlayers()) {
            if (!MopAnimations.holdsMop(player)) {
                continue;
            }
            Vec3d eye = player.getEyePos();
            Vec3d look = player.getRotationVec(1.0f);
            Vec3d head = eye.add(look.multiply(HEAD_DISTANCE)).add(0.0, -0.35, 0.0);
            // Now and then a bubble rises from the fibers.
            if (random.nextFloat() < 0.06f) {
                world.addParticle(ModParticles.SOAP_BUBBLE, head.x, head.y, head.z, 0.0, 0.02, 0.0);
            }
            // Soap drops fly off the head in the middle of a swing.
            float swing = player.getHandSwingProgress(1.0f);
            if (swing > 0.3f && swing < 0.6f) {
                float yaw = MathHelper.lerp((swing - 0.3f) / 0.3f, -0.7f, 1.0f);
                Vec3d across = look.rotateY(-yaw);
                Vec3d at = eye.add(across.multiply(HEAD_DISTANCE)).add(0.0, -0.4, 0.0);
                for (int i = 0; i < 2; i++) {
                    world.addParticle(ParticleTypes.SPLASH, at.x, at.y, at.z,
                            across.x * 0.2 + random.nextGaussian() * 0.05, 0.1, across.z * 0.2);
                }
                world.addParticle(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, across.x * 0.1, 0.03, across.z * 0.1);
            }
            // While a Soap Strike charges: bubbles at the head, and in the last stage sparks along the pole.
            float strike = MopAnimations.strikeCharge(player, 1.0f);
            if (strike >= 0.0f) {
                if (random.nextFloat() < 0.3f + 0.5f * strike) {
                    world.addParticle(ModParticles.SOAP_BUBBLE, head.x + random.nextGaussian() * 0.15,
                            head.y + random.nextGaussian() * 0.15, head.z + random.nextGaussian() * 0.15,
                            0.0, 0.03, 0.0);
                }
                if (strike >= 2.0f / 3.0f) {
                    Vec3d along = eye.add(look.multiply(0.5 + random.nextDouble() * 1.6)).add(0.0, -0.45, 0.0);
                    world.addParticle(ParticleTypes.ELECTRIC_SPARK, along.x, along.y, along.z, 0.0, 0.0, 0.0);
                }
            }
        }
    }
}
