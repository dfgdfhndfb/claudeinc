package com.example.bubblegun.client.visual;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.VisualPalette;
import com.example.bubblegun.visual.WeaponVisuals;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/**
 * A soft poof when one of the mod's items is dropped or flung out (not when a chunk with items lying about loads):
 * a puff of foam and a few bubbles, sparks in the item's rarity colour from uncommon up, and motes in a weapon's
 * own colour. Switched off with the equipment effects setting.
 */
@Environment(EnvType.CLIENT)
public final class DropFx {

    /** Squared speed (blocks per tick) above which a newly seen item counts as just dropped. */
    private static final double MOVING_SQUARED = 0.005;

    private static final List<ItemEntity> PENDING = new ArrayList<>();

    private DropFx() {
    }

    /** Watches items appear. Call once from the client entrypoint. */
    public static void register() {
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof ItemEntity item && item.getVelocity().lengthSquared() > MOVING_SQUARED) {
                PENDING.add(item);
            }
        });
        // The item's stack arrives just after the entity itself, so look at it a tick later.
        ClientTickEvents.END_CLIENT_TICK.register(DropFx::tick);
    }

    private static void tick(MinecraftClient client) {
        if (PENDING.isEmpty()) {
            return;
        }
        ClientWorld world = client.world;
        if (world != null && VisualConfig.get().equipmentEffects()) {
            for (ItemEntity item : PENDING) {
                if (!item.isRemoved() && item.getWorld() == world) {
                    poof(world, item);
                }
            }
        }
        PENDING.clear();
    }

    private static void poof(ClientWorld world, ItemEntity item) {
        ItemStack stack = item.getStack();
        if (stack.isEmpty() || !BubbleGunMod.MOD_ID.equals(Registries.ITEM.getId(stack.getItem()).getNamespace())) {
            return;
        }
        Vec3d at = item.getPos().add(0.0, 0.2, 0.0);
        Random random = world.getRandom();
        VisualConfig config = VisualConfig.get();
        world.addParticle(BubbleParticles.FOAM_PUFF, at.x, at.y, at.z, 0.0, 0.01, 0.0);
        for (int i = 0; i < config.count(3); i++) {
            world.addParticle(BubbleParticles.TINY_BUBBLE, at.x + offset(random), at.y + offset(random),
                    at.z + offset(random), 0.0, 0.02, 0.0);
        }
        Rarity rarity = stack.getRarity();
        if (rarity != Rarity.COMMON) {
            int color = VisualPalette.rarity(rarity);
            for (int i = 0; i < config.count(2 * rarity.ordinal()); i++) {
                world.addParticle(BubbleParticles.MAGIC_SPARK.of(color, 0.6f), at.x + offset(random),
                        at.y + offset(random), at.z + offset(random), 0.0, 0.03, 0.0);
            }
        }
        WeaponVisuals.Look look = WeaponVisuals.of(stack);
        if (look != null) {
            for (int i = 0; i < config.count(3); i++) {
                world.addParticle(BubbleParticles.ENERGY_MOTE.of(look.accent()), at.x + offset(random),
                        at.y + offset(random), at.z + offset(random), 0.0, 0.02, 0.0);
            }
        }
    }

    private static double offset(Random random) {
        return (random.nextDouble() - 0.5) * 0.4;
    }
}
