package com.example.bubblegun.client.visual;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.VisualPalette;
import com.example.bubblegun.visual.WeaponVisuals;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Arm;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Drawing one of the mod's weapons: sparks in its rarity's colour and motes in its own swirl round the hand that
 * takes it (more and brighter for rarer weapons, a rainbow for legendary ones, a ring of light from rare up), with
 * a soft sparkle. Warrior weapons keep their own drawing sound. Works for every player in sight; switched off with
 * the equipment effects setting.
 */
@Environment(EnvType.CLIENT)
public final class EquipFx {

    private static final int MIN_TICKS_BETWEEN = 4;
    private static final int LEGENDARY_EXTRA_SPARKS = 6;
    private static final double SPREAD = 0.18;
    private static final float SPEED = 0.05f;

    private record Held(Item item, long since) {
    }

    private static final Map<Integer, Held> HELD = new HashMap<>();

    private EquipFx() {
    }

    /** Watches what players hold. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(EquipFx::tick);
    }

    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null) {
            HELD.clear();
            return;
        }
        long time = world.getTime();
        Set<Integer> present = new HashSet<>();
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            present.add(player.getId());
            ItemStack stack = player.getMainHandStack();
            Held before = HELD.get(player.getId());
            if (before != null && before.item() == stack.getItem()) {
                continue;
            }
            // The first sight of a player only notes what they hold.
            boolean show = before != null && time - before.since() >= MIN_TICKS_BETWEEN;
            HELD.put(player.getId(), new Held(stack.getItem(), time));
            WeaponVisuals.Look look = WeaponVisuals.of(stack);
            if (show && look != null && VisualConfig.get().equipmentEffects()) {
                play(world, player, stack, look);
            }
        }
        HELD.keySet().retainAll(present);
    }

    private static void play(ClientWorld world, AbstractClientPlayerEntity player, ItemStack stack,
                             WeaponVisuals.Look look) {
        Rarity rarity = stack.getRarity();
        int rarityColor = look.legendary() ? VisualPalette.RARITY_LEGENDARY : VisualPalette.rarity(rarity);
        int sparks = switch (rarity) {
            case COMMON -> 4;
            case UNCOMMON -> 6;
            case RARE -> 9;
            case EPIC -> 12;
        };
        if (look.legendary()) {
            sparks += LEGENDARY_EXTRA_SPARKS;
        }
        Vec3d hand = handOf(player);
        Random random = world.getRandom();
        int count = VisualConfig.get().count(sparks);
        for (int i = 0; i < count; i++) {
            int color = look.legendary() ? VisualPalette.rainbow(i / (float) count) : rarityColor;
            spawn(world, hand, random, BubbleParticles.MAGIC_SPARK.of(color, 0.7f));
        }
        for (int i = 0; i < VisualConfig.get().count(3); i++) {
            spawn(world, hand, random, BubbleParticles.ENERGY_MOTE.of(look.accent()));
        }
        if (rarity == Rarity.RARE || rarity == Rarity.EPIC) {
            world.addParticle(BubbleParticles.LIGHT_RING.of(rarityColor, 1.0f), hand.x, hand.y, hand.z, 0.0, 0.0,
                    0.0);
        }
        if (!(stack.getItem() instanceof WarriorWeaponItem)) {
            float volume = 0.25f + 0.1f * rarity.ordinal() + (look.legendary() ? 0.1f : 0.0f);
            float pitch = 1.0f + 0.08f * rarity.ordinal() + random.nextFloat() * 0.05f;
            world.playSound(player.getX(), player.getY(), player.getZ(), ModSounds.FX_EQUIP, SoundCategory.PLAYERS,
                    volume, pitch, false);
        }
    }

    private static void spawn(ClientWorld world, Vec3d at, Random random,
                              ParticleEffect effect) {
        world.addParticle(effect, at.x + (random.nextDouble() - 0.5) * 2.0 * SPREAD,
                at.y + (random.nextDouble() - 0.5) * 2.0 * SPREAD, at.z + (random.nextDouble() - 0.5) * 2.0 * SPREAD,
                (random.nextFloat() - 0.5f) * SPEED, random.nextFloat() * SPEED, (random.nextFloat() - 0.5f) * SPEED);
    }

    /** About where the hand holding the main-hand item is, in the world. */
    private static Vec3d handOf(AbstractClientPlayerEntity player) {
        double yaw = Math.toRadians(player.getBodyYaw());
        double side = player.getMainArm() == Arm.RIGHT ? 1.0 : -1.0;
        Vec3d right = new Vec3d(-Math.cos(yaw), 0.0, -Math.sin(yaw)).multiply(side);
        MinecraftClient client = MinecraftClient.getInstance();
        if (player == client.player && client.options.getPerspective().isFirstPerson()) {
            Vec3d look = player.getRotationVec(1.0f);
            return player.getEyePos().add(look.multiply(0.6)).add(right.multiply(0.35)).add(0.0, -0.3, 0.0);
        }
        return player.getPos().add(right.multiply(0.4)).add(0.0, player.getHeight() * 0.45, 0.0);
    }
}
