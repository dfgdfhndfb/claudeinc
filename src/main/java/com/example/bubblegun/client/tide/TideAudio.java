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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The tide weapons' sounds ({@code tide.hammer.*}, {@code tide.bow.*}) played at a point in the world, now or a few
 * ticks later (a chain of blasts the server sets off without a message of its own): never more than
 * {@link #MAX_PER_TICK} start in one client tick, and at most {@link #MAX_PENDING} wait. The mod's effects volume
 * applies to them in {@code SoundSystemMixin}.
 */
@Environment(EnvType.CLIENT)
public final class TideAudio {

    /** The most tide sounds started in one client tick. */
    public static final int MAX_PER_TICK = 4;
    /** The most sounds waiting to be played later; more are dropped. */
    public static final int MAX_PENDING = 32;
    private static final float MIN_PITCH = 0.5f;
    private static final float MAX_PITCH = 2.0f;

    private record Pending(String name, Vec3d at, float volume, float pitch, int dueTick) {
    }

    private static final Map<String, SoundEvent> EVENTS = new HashMap<>();
    private static final List<Pending> PENDING = new ArrayList<>();
    private static int thisTick;
    private static int tick;

    private TideAudio() {
    }

    /** A new client tick: the budget starts again and the sounds that are due play. */
    static void newTick() {
        thisTick = 0;
        tick++;
        Iterator<Pending> iterator = PENDING.iterator();
        while (iterator.hasNext()) {
            Pending pending = iterator.next();
            if (tick >= pending.dueTick) {
                iterator.remove();
                play(pending.name, pending.at, pending.volume, pending.pitch);
            }
        }
    }

    /** Forgets the sounds still waiting (a world change). */
    static void clear() {
        PENDING.clear();
    }

    /**
     * Plays a sound ({@code tide.<name>}, e.g. {@code bow.impact}) at a point unless this tick's budget is spent.
     *
     * @param volume loudness, before the effects volume
     * @param pitch  pitch, clamped to 0.5..2
     */
    public static void play(String name, Vec3d at, float volume, float pitch) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null || thisTick >= MAX_PER_TICK || !(volume > 0.0f)
                || VisualConfig.get().effectsVolume() <= 0.0f) {
            return;
        }
        thisTick++;
        SoundEvent event = EVENTS.computeIfAbsent(name, key -> SoundEvent.of(Identifier.of(BubbleGunMod.MOD_ID,
                "tide." + key)));
        float clamped = Float.isFinite(pitch) ? Math.max(MIN_PITCH, Math.min(MAX_PITCH, pitch)) : 1.0f;
        world.playSound(at.x, at.y, at.z, event, SoundCategory.PLAYERS, volume, clamped, false);
    }

    /** Plays a sound {@code ticks} client ticks from now (at once for 0 or less), as {@link #play} would. */
    public static void later(String name, Vec3d at, float volume, float pitch, int ticks) {
        if (ticks <= 0) {
            play(name, at, volume, pitch);
            return;
        }
        if (PENDING.size() < MAX_PENDING) {
            PENDING.add(new Pending(name, at, volume, pitch, tick + ticks));
        }
    }
}
