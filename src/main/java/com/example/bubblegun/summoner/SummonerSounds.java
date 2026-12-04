package com.example.bubblegun.summoner;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * Sound events of the summoner expansion. The sounds themselves are synthesized by
 * {@code tools/generate_sounds.py}, each creature with its own voice.
 */
public final class SummonerSounds {

    public static final SoundEvent MINION_RECALL = register("minion.recall");
    public static final SoundEvent PROJECTILE_SPARK = register("minion_projectile.spark");
    public static final SoundEvent PROJECTILE_CRYSTAL = register("minion_projectile.crystal");

    public static final SoundEvent BUBBLE_WAND_SUMMON = register("bubble_wand.summon");
    public static final SoundEvent BUBBLELING_SHOOT = register("bubbleling.shoot");
    public static final SoundEvent BUBBLELING_HURT = register("bubbleling.hurt");
    public static final SoundEvent BUBBLELING_DEATH = register("bubbleling.death");

    public static final SoundEvent FOAM_BELL_SUMMON = register("foam_bell.summon");
    public static final SoundEvent FOAM_RAM_BUTT = register("foam_ram.butt");
    public static final SoundEvent FOAM_RAM_HURT = register("foam_ram.hurt");
    public static final SoundEvent FOAM_RAM_DEATH = register("foam_ram.death");

    public static final SoundEvent JELLYFISH_LANTERN_SUMMON = register("jellyfish_lantern.summon");
    public static final SoundEvent GLOW_JELLYFISH_ZAP = register("glow_jellyfish.zap");
    public static final SoundEvent GLOW_JELLYFISH_HURT = register("glow_jellyfish.hurt");
    public static final SoundEvent GLOW_JELLYFISH_DEATH = register("glow_jellyfish.death");

    public static final SoundEvent BUBBLE_HIVE_SUMMON = register("bubble_hive.summon");
    public static final SoundEvent SOAP_BEE_STING = register("soap_bee.sting");
    public static final SoundEvent SOAP_BEE_HURT = register("soap_bee.hurt");
    public static final SoundEvent SOAP_BEE_DEATH = register("soap_bee.death");

    public static final SoundEvent CRYSTAL_ORB_SUMMON = register("crystal_orb.summon");
    public static final SoundEvent CRYSTAL_GUARDIAN_BLAST = register("crystal_guardian.blast");
    public static final SoundEvent CRYSTAL_GUARDIAN_HURT = register("crystal_guardian.hurt");
    public static final SoundEvent CRYSTAL_GUARDIAN_DEATH = register("crystal_guardian.death");

    public static final SoundEvent FOAM_CAULDRON_SUMMON = register("foam_cauldron.summon");
    public static final SoundEvent FOAM_BUBBLER_BOIL = register("foam_bubbler.boil");
    public static final SoundEvent FOAM_BUBBLER_TAUNT = register("foam_bubbler.taunt");
    public static final SoundEvent FOAM_BUBBLER_HURT = register("foam_bubbler.hurt");
    public static final SoundEvent FOAM_BUBBLER_DEATH = register("foam_bubbler.death");

    public static final SoundEvent RAINBOW_MARIONETTE_SUMMON = register("rainbow_marionette.summon");
    public static final SoundEvent RAINBOW_PUPPET_STRING = register("rainbow_puppet.string");
    public static final SoundEvent RAINBOW_PUPPET_HURT = register("rainbow_puppet.hurt");
    public static final SoundEvent RAINBOW_PUPPET_DEATH = register("rainbow_puppet.death");

    public static final SoundEvent STORM_STAFF_SUMMON = register("storm_bubble_staff.summon");
    public static final SoundEvent STORM_BUBBLE_THUNDER = register("storm_bubble.thunder");
    public static final SoundEvent STORM_BUBBLE_HURT = register("storm_bubble.hurt");
    public static final SoundEvent STORM_BUBBLE_DEATH = register("storm_bubble.death");

    public static final SoundEvent ABYSSAL_EGG_SUMMON = register("abyssal_bubble_egg.summon");
    public static final SoundEvent ABYSSAL_ANGLER_BITE = register("abyssal_angler.bite");
    public static final SoundEvent ABYSSAL_ANGLER_HURT = register("abyssal_angler.hurt");
    public static final SoundEvent ABYSSAL_ANGLER_DEATH = register("abyssal_angler.death");

    public static final SoundEvent CELESTIAL_CORE_SUMMON = register("celestial_soap_core.summon");
    public static final SoundEvent CELESTIAL_SPIRIT_BEAM = register("celestial_spirit.beam");
    public static final SoundEvent CELESTIAL_SPIRIT_STARFALL = register("celestial_spirit.starfall");
    public static final SoundEvent CELESTIAL_SPIRIT_HURT = register("celestial_spirit.hurt");
    public static final SoundEvent CELESTIAL_SPIRIT_DEATH = register("celestial_spirit.death");
    public static final SoundEvent PROJECTILE_STAR = register("minion_projectile.star");

    public static final SoundEvent BUBBLE_CRAB_AMBIENT = register("bubble_crab.ambient");
    public static final SoundEvent BUBBLE_CRAB_PINCH = register("bubble_crab.pinch");
    public static final SoundEvent BUBBLE_CRAB_HURT = register("bubble_crab.hurt");
    public static final SoundEvent BUBBLE_CRAB_DEATH = register("bubble_crab.death");

    public static final SoundEvent FOAM_GOLEM_AMBIENT = register("foam_golem.ambient");
    public static final SoundEvent FOAM_GOLEM_SLAM = register("foam_golem.slam");
    public static final SoundEvent FOAM_GOLEM_HURT = register("foam_golem.hurt");
    public static final SoundEvent FOAM_GOLEM_DEATH = register("foam_golem.death");

    public static final SoundEvent AMBER_HOPPER_AMBIENT = register("amber_hopper.ambient");
    public static final SoundEvent AMBER_HOPPER_HOP = register("amber_hopper.hop");
    public static final SoundEvent AMBER_HOPPER_HURT = register("amber_hopper.hurt");
    public static final SoundEvent AMBER_HOPPER_DEATH = register("amber_hopper.death");

    public static final SoundEvent SOAP_MOTH_AMBIENT = register("soap_moth.ambient");
    public static final SoundEvent SOAP_MOTH_HURT = register("soap_moth.hurt");
    public static final SoundEvent SOAP_MOTH_DEATH = register("soap_moth.death");

    public static final SoundEvent PEARL_TURTLE_AMBIENT = register("pearl_turtle.ambient");
    public static final SoundEvent PEARL_TURTLE_HIDE = register("pearl_turtle.hide");
    public static final SoundEvent PEARL_TURTLE_HURT = register("pearl_turtle.hurt");
    public static final SoundEvent PEARL_TURTLE_DEATH = register("pearl_turtle.death");

    public static final SoundEvent BUBBLE_MIMIC_REVEAL = register("bubble_mimic.reveal");
    public static final SoundEvent BUBBLE_MIMIC_CHOMP = register("bubble_mimic.chomp");
    public static final SoundEvent BUBBLE_MIMIC_AMBIENT = register("bubble_mimic.ambient");
    public static final SoundEvent BUBBLE_MIMIC_HURT = register("bubble_mimic.hurt");
    public static final SoundEvent BUBBLE_MIMIC_DEATH = register("bubble_mimic.death");

    public static final SoundEvent SACRIFICIAL_BUBBLE_SAVE = register("sacrificial_bubble.save");
    public static final SoundEvent VOLATILE_BURST = register("volatile_bubble_core.burst");

    private SummonerSounds() {
    }

    private static SoundEvent register(String name) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    /** Registers the sound events (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered summoner sound events");
    }
}
