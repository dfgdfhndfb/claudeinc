package com.example.bubblegun;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * Sound events of the mod. Each is its own event with its own subtitle; {@code sounds.json} builds them out of
 * soft vanilla sounds. Volume and pitch are set where they are played, from the size of the bubble.
 */
public final class ModSounds {

    /** The first puff into the bubble blower. */
    public static final SoundEvent BLOWER_START = register("blower.start");
    /** The steady airflow while the bubble grows. */
    public static final SoundEvent BLOWER_INFLATE = register("blower.inflate");
    /** The taut, humming film of a big bubble. */
    public static final SoundEvent BLOWER_STRETCH = register("blower.stretch");
    /** The soft tear when a bubble leaves the ring. */
    public static final SoundEvent BLOWER_DETACH = register("blower.detach");
    /** A small bubble popping: a short bright plop. */
    public static final SoundEvent BUBBLE_POP_SMALL = register("bubble.pop_small");
    /** A medium bubble popping: deeper and fuller. */
    public static final SoundEvent BUBBLE_POP_MEDIUM = register("bubble.pop_medium");
    /** A giant bubble popping: a rich layered burst. */
    public static final SoundEvent BUBBLE_POP_GIANT = register("bubble.pop_giant");
    /** The rainbow chime of a giant pop and its fading echo. */
    public static final SoundEvent BUBBLE_SHIMMER = register("bubble.shimmer");

    private ModSounds() {
    }

    private static SoundEvent register(String name) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    /** Registers the sound events (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered sound events");
    }
}
