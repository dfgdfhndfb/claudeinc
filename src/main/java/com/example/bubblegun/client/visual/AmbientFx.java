package com.example.bubblegun.client.visual;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

/**
 * The mod's quiet touch on the world: now and then a soap bubble drifts up off still water near the player (now
 * and then with a faint blip), a rainbow one rarely, so lakes and rivers feel a little bubbly. Nothing else in the
 * world is changed. Switched off with the {@code ambient} setting; follows the particle intensity.
 */
@Environment(EnvType.CLIENT)
public final class AmbientFx {

    /** Chance per tick of looking for a spot of water for a bubble. */
    private static final float BUBBLE_CHANCE = 0.12f;
    private static final float RAINBOW_SHARE = 0.15f;
    private static final float SOUND_SHARE = 0.1f;
    private static final int RANGE = 12;
    private static final int VERTICAL_RANGE = 4;

    private AmbientFx() {
    }

    /** Starts the ambient touches. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(AmbientFx::tick);
    }

    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;
        VisualConfig config = VisualConfig.get();
        if (world == null || player == null || client.isPaused() || !config.ambient() || !config.particles()) {
            return;
        }
        Random random = world.getRandom();
        if (random.nextFloat() >= BUBBLE_CHANCE * config.intensity().countScale()) {
            return;
        }
        int x = player.getBlockX() + random.nextInt(2 * RANGE + 1) - RANGE;
        int z = player.getBlockZ() + random.nextInt(2 * RANGE + 1) - RANGE;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int dy = VERTICAL_RANGE; dy >= -VERTICAL_RANGE; dy--) {
            pos.set(x, player.getBlockY() + dy, z);
            FluidState fluid = world.getFluidState(pos);
            if (fluid.isIn(FluidTags.WATER) && fluid.isStill() && world.getBlockState(pos.up()).isAir()) {
                surfaceBubble(world, pos, random);
                return;
            }
        }
    }

    /** A bubble rising off the water's surface at {@code pos}. */
    private static void surfaceBubble(ClientWorld world, BlockPos pos, Random random) {
        double bx = pos.getX() + random.nextDouble();
        double by = pos.getY() + 0.95;
        double bz = pos.getZ() + random.nextDouble();
        boolean rainbow = random.nextFloat() < RAINBOW_SHARE;
        world.addParticle(rainbow ? BubbleParticles.IRIDESCENT_BUBBLE : BubbleParticles.TINY_BUBBLE, bx, by, bz,
                (random.nextFloat() - 0.5f) * 0.01, 0.02 + random.nextFloat() * 0.02,
                (random.nextFloat() - 0.5f) * 0.01);
        if (random.nextFloat() < SOUND_SHARE) {
            world.playSound(bx, by, bz, ModSounds.AMBIENT_BUBBLE, SoundCategory.AMBIENT, 0.25f,
                    0.9f + random.nextFloat() * 0.3f, true);
        }
    }
}
