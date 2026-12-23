package com.example.bubblegun.client.tide;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;

/**
 * The tide weapons' sounds played from their moments ({@code tide.hammer.*}, {@code tide.bow.*}): at a point in
 * the world, with the mod's effects volume, never more than {@link #MAX_PER_TICK} in one client tick (a chain of
 * blasts lands together).
 */
@Environment(EnvType.CLIENT)
final class TideAudio {

    /** The most tide sounds started in one client tick. */
    static final int MAX_PER_TICK = 4;
    private static final Map<String, SoundEvent> EVENTS = new HashMap<>();
    private static int thisTick;

    private TideAudio() {
    }

    /** A new client tick: the budget starts again. */
    static void newTick() {
        thisTick = 0;
    }

    /** Plays a sound ({@code tide.<name>}) at a point unless this tick's budget is spent. */
    static void play(String name, Vec3d at, float volume, float pitch) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null || thisTick >= MAX_PER_TICK || !(volume > 0.0f)
                || VisualConfig.get().effectsVolume() <= 0.0f) {
            return;
        }
        thisTick++;
        SoundEvent event = EVENTS.computeIfAbsent(name, key -> SoundEvent.of(Identifier.of(BubbleGunMod.MOD_ID,
                "tide." + key)));
        world.playSound(at.x, at.y, at.z, event, SoundCategory.PLAYERS, volume,
                Math.max(0.5f, Math.min(2.0f, pitch)), false);
    }
}
