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

    /** A mop swing: a soft whoosh. */
    public static final SoundEvent MOP_SWING = register("mop.swing");
    /** A fast mop swing: a sharper whoosh. */
    public static final SoundEvent MOP_SWING_FAST = register("mop.swing_fast");
    /** A mop thrust cutting the air. */
    public static final SoundEvent MOP_THRUST = register("mop.thrust");
    /** The mop hitting: a wet slap with a soft metallic ring. */
    public static final SoundEvent MOP_HIT = register("mop.hit");
    /** The mop slammed down from a jump: a deep thud. */
    public static final SoundEvent MOP_SLAM = register("mop.slam");
    /** Bubble Sweep: fast whooshes and bubble pops. */
    public static final SoundEvent MOP_SWEEP = register("mop.sweep");
    /** Soap Strike charging: a rising magical hum. */
    public static final SoundEvent MOP_CHARGE = register("mop.charge");
    /** Soap Strike released: a loud rainbow pop. */
    public static final SoundEvent MOP_STRIKE = register("mop.strike");
    /** A critical mop hit. */
    public static final SoundEvent MOP_CRIT = register("mop.crit");

    /** Any critical hit with a mod weapon: a bright glassy chime over a soft pop. */
    public static final SoundEvent FX_CRIT = register("fx.crit");
    /** A kill with a mod weapon: a rising shimmer as the bubbles of the fallen lift away. */
    public static final SoundEvent FX_KILL = register("fx.kill");
    /** Drawing a mod weapon: a soft sparkle, brighter for rarer weapons. */
    public static final SoundEvent FX_EQUIP = register("fx.equip");
    /** A whole armour set put on: a rising chord with a shimmer. */
    public static final SoundEvent FX_SET_COMPLETE = register("fx.set_complete");
    /** Picking up a rare or epic item of the mod: a bright two-note chime. */
    public static final SoundEvent FX_PICKUP = register("fx.pickup");
    /** Picking up a legendary or mythic item: a short fanfare of bells and sparkle. */
    public static final SoundEvent FX_PICKUP_LEGENDARY = register("fx.pickup_legendary");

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
