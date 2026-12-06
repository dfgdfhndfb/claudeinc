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

    /** Bubble Gun shot: a soft air puff and a wet bubble leaving the barrel. */
    public static final SoundEvent GUN_SHOT = register("bubble_gun.shot");
    /** Bubble Gun fire mode switched: a latch click and a squeak of soap. */
    public static final SoundEvent GUN_MODE_SWITCH = register("bubble_gun.mode_switch");
    /** Soap grenade thrown: a whoosh and soap sloshing inside. */
    public static final SoundEvent GRENADE_THROW = register("soap_grenade.throw");
    /** Soap grenade bouncing: a rubbery boing. */
    public static final SoundEvent GRENADE_BOUNCE = register("soap_grenade.bounce");
    /** Soap grenade bursting: a deep foamy boom and a shower of pops. */
    public static final SoundEvent GRENADE_BURST = register("soap_grenade.burst");
    /** Soap splashing over the ground. */
    public static final SoundEvent SOAP_SPLASH = register("soap.splash");
    /** Jellyfish Staff summon: a rising column of bubbles and a glassy bloom. */
    public static final SoundEvent JELLYFISH_STAFF_SUMMON = register("jellyfish_staff.summon");
    /** Slug Bell summon: a damp hand bell. */
    public static final SoundEvent SLUG_BELL_SUMMON = register("slug_bell.summon");
    /** A summoner weapon switched to its next minion. */
    public static final SoundEvent SUMMON_VARIANT = register("summon.variant");
    /** Soap slug leaping at its prey. */
    public static final SoundEvent SOAP_SLUG_LEAP = register("soap_slug.leap");
    /** Bubble jellyfish stinging. */
    public static final SoundEvent BUBBLE_JELLYFISH_STING = register("bubble_jellyfish.sting");
    /** Kamikaze jellyfish fuse fizzing before the burst. */
    public static final SoundEvent KAMIKAZE_FUSE = register("kamikaze_jellyfish.fuse");
    /** Kamikaze jellyfish re-forming after its burst. */
    public static final SoundEvent KAMIKAZE_REFORM = register("kamikaze_jellyfish.reform");
    /** Summoner armour put on. */
    public static final SoundEvent ARMOR_EQUIP_FOAM = register("armor.equip_foam");
    /** Warrior armour put on. */
    public static final SoundEvent ARMOR_EQUIP_PLATE = register("armor.equip_plate");
    /** Accessory bag opened. */
    public static final SoundEvent UI_BAG_OPEN = register("ui.bag_open");
    /** Accessory bag closed. */
    public static final SoundEvent UI_BAG_CLOSE = register("ui.bag_close");
    /** A button of the mod's windows pressed. */
    public static final SoundEvent UI_CLICK = register("ui.click");
    /** An ability ready again (its ring on the HUD filled). */
    public static final SoundEvent UI_READY = register("ui.ready");
    /** Healed by the mod (a harvest wisp). */
    public static final SoundEvent FX_HEAL = register("fx.heal");
    /** A status effect of the mod taking hold (soaked). */
    public static final SoundEvent FX_EFFECT_ON = register("fx.effect_on");
    /** A status effect of the mod wearing off. */
    public static final SoundEvent FX_EFFECT_OFF = register("fx.effect_off");
    /** Footsteps in a soap puddle. */
    public static final SoundEvent PUDDLE_STEP = register("soap_puddle.step");
    /** A soap puddle wiped away. */
    public static final SoundEvent PUDDLE_BREAK = register("soap_puddle.break");
    /** A lone bubble drifting up from water. */
    public static final SoundEvent AMBIENT_BUBBLE = register("ambient.bubble");

    private ModSounds() {
    }

    /** A quick blade cutting the air: a short, sharp hiss with a thin whistle (three takes). */
    public static final SoundEvent WHOOSH_SHORT = register("warrior.whoosh.short");
    /** A long blade's drawn-out sweep with a singing whistle. */
    public static final SoundEvent WHOOSH_LONG = register("warrior.whoosh.long");
    /** A heavy weapon's deep roar of displaced air. */
    public static final SoundEvent WHOOSH_HEAVY = register("warrior.whoosh.heavy");
    /** Air ripped open by a very fast cut. */
    public static final SoundEvent WHOOSH_CUT = register("warrior.whoosh.cut");
    /** The whirring rush of a spinning weapon. */
    public static final SoundEvent WHOOSH_SPIN = register("warrior.whoosh.spin");
    /** A scythe reaping the air, a thin ring behind the hook. */
    public static final SoundEvent WHOOSH_SCYTHE = register("warrior.whoosh.scythe");
    /** A chain whipped out, rattling and creaking taut. */
    public static final SoundEvent WHOOSH_CHAIN = register("warrior.whoosh.chain");
    /** The low surge of a great heavy wind-up. */
    public static final SoundEvent WHOOSH_LOW = register("warrior.whoosh.low");
    /** A fist driven through the air. */
    public static final SoundEvent WHOOSH_PUNCH = register("warrior.whoosh.punch");
    /** A whip: the lash hissing round faster and faster and its tip cracking. */
    public static final SoundEvent WHOOSH_WHIP = register("warrior.whoosh.whip");
    /** Energy humming in a held charge (a seamless loop, swelling with the charge). */
    public static final SoundEvent CHARGE_HUM = register("warrior.charge_hum");

    private static SoundEvent register(String name) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    /** Registers the sound events (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered sound events");
    }
}
