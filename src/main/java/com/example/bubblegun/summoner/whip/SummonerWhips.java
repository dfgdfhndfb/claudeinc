package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponSounds;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The summoner's whips and artefacts fought with like them (see {@link WhipItem}), with the systems they drive:
 * the marks they leave ({@link MinionMarks}) and the orders they give ({@link MinionOrders}).
 */
public final class SummonerWhips {

    /** Uncommon, stage 1: the first whip. */
    public static final WhipItem BUBBLE_TAMER = register(WhipSpecs.BUBBLE_TAMER.id(), new WhipItem(
            WhipSpecs.BUBBLE_TAMER, new BubbleTamer(), WeaponSounds.register(WhipSpecs.BUBBLE_TAMER.id()),
            AccessoryRarity.UNCOMMON, MarkType.BUBBLE));

    /** Rare, stage 2: venom that worsens with every bite. */
    public static final WhipItem SERPENT_LASH = whip(WhipSpecs.SERPENT_LASH, new SerpentLash(), AccessoryRarity.RARE,
            MarkType.SERPENT);

    /** Rare, stage 2: shocks and slows, the minions attack faster. */
    public static final WhipItem JELLYFISH_TENDRIL = whip(WhipSpecs.JELLYFISH_TENDRIL, new JellyfishTendril(),
            AccessoryRarity.RARE, MarkType.JELLY);

    /** Epic, stage 3: random blessings for the minions. */
    public static final WhipItem RAINBOW_CATASTROPHE = whip(WhipSpecs.RAINBOW_CATASTROPHE, new RainbowCatastrophe(),
            AccessoryRarity.EPIC, MarkType.RAINBOW);

    /** Epic, stage 3: a heavy chain that drags in the small and brands the big. */
    public static final WhipItem ABYSSAL_CHAINWHIP = whip(WhipSpecs.ABYSSAL_CHAINWHIP, new AbyssalChainwhip(),
            AccessoryRarity.EPIC, MarkType.ABYSSAL);

    /** Legendary, stage 4: fire, brands that burst, a spectral dragon. */
    public static final WhipItem DRAGONHEART_WHIP = whip(WhipSpecs.DRAGONHEART_WHIP, new DragonheartWhip(),
            AccessoryRarity.LEGENDARY, MarkType.DRAGON);

    /** Legendary, stage 4: quickens the minions, a parade of spirits. */
    public static final WhipItem CELESTIAL_RIBBON = whip(WhipSpecs.CELESTIAL_RIBBON, new CelestialRibbon(),
            AccessoryRarity.LEGENDARY, MarkType.CELESTIAL);

    /** Mythic, stage 5: three heads, three bites. */
    public static final WhipItem BUBBLE_HYDRA = whip(WhipSpecs.BUBBLE_HYDRA, new BubbleHydra(), AccessoryRarity.MYTHIC,
            MarkType.HYDRA);

    /** Mythic, stage 5: crushes one creature, tentacles out of the ground. */
    public static final WhipItem WORLD_EATER_TENDRIL = whip(WhipSpecs.WORLD_EATER_TENDRIL, new WorldEaterTendril(),
            AccessoryRarity.MYTHIC, MarkType.WORLD_EATER);

    /** Mythic, stage 5: cleanses foes, blesses minions, judgment from the sky. */
    public static final WhipItem DIVINE_SOAPWHIP = whip(WhipSpecs.DIVINE_SOAPWHIP, new DivineSoapwhip(),
            AccessoryRarity.MYTHIC, MarkType.DIVINE);

    /** Mythic, stage 5: slows time. */
    public static final WhipItem CHRONO_LASH = whip(WhipSpecs.CHRONO_LASH, new ChronoLash(), AccessoryRarity.MYTHIC,
            MarkType.CHRONO);

    /** Supreme, stage 5: the summoner's last whip. */
    public static final WhipItem BUBBLE_SOVEREIGN = register(WhipSpecs.BUBBLE_SOVEREIGN.id(), new WhipItem(
            WhipSpecs.BUBBLE_SOVEREIGN, new BubbleSovereign(), WeaponSounds.register(WhipSpecs.BUBBLE_SOVEREIGN.id()),
            AccessoryRarity.MYTHIC, MarkType.SOVEREIGN, true));

    /** Rare, stage 2 artefact: strings to the minions, Puppet Master. */
    public static final WhipItem MARIONETTE_STRINGS = artifact(WhipSpecs.MARIONETTE_STRINGS, new MarionetteStrings(),
            AccessoryRarity.RARE, MarkType.PUPPET);

    /** Epic, stage 3 artefact: rings of soap energy, Grand Resonance. */
    public static final WhipItem BUBBLE_BELL = artifact(WhipSpecs.BUBBLE_BELL, new BubbleBell(), AccessoryRarity.EPIC,
            MarkType.BUBBLE);

    /** Legendary, stage 4 artefact: notes of light, formations, Abyssal Orchestra. */
    public static final WhipItem ABYSSAL_CONDUCTOR = artifact(WhipSpecs.ABYSSAL_CONDUCTOR, new AbyssalConductor(),
            AccessoryRarity.LEGENDARY, MarkType.ABYSSAL);

    /** Mythic, stage 5 artefact: crystals for every minion, Eternal Court. */
    public static final WhipItem ETERNAL_BUBBLE_CROWN = artifact(WhipSpecs.ETERNAL_BUBBLE_CROWN,
            new EternalBubbleCrown(), AccessoryRarity.MYTHIC, MarkType.SOVEREIGN);

    /** Every whip and artefact, the whips in progression order, then the artefacts. */
    public static final List<WhipItem> ALL = List.of(BUBBLE_TAMER, SERPENT_LASH, JELLYFISH_TENDRIL,
            RAINBOW_CATASTROPHE, ABYSSAL_CHAINWHIP, DRAGONHEART_WHIP, CELESTIAL_RIBBON, BUBBLE_HYDRA,
            WORLD_EATER_TENDRIL, DIVINE_SOAPWHIP, CHRONO_LASH, BUBBLE_SOVEREIGN, MARIONETTE_STRINGS, BUBBLE_BELL,
            ABYSSAL_CONDUCTOR, ETERNAL_BUBBLE_CROWN);

    private SummonerWhips() {
    }

    private static WhipItem whip(WarriorWeaponSpec spec, WhipBehavior behavior, AccessoryRarity tier,
                                 MarkType mark) {
        return register(spec.id(), new WhipItem(spec, behavior, WeaponSounds.register(spec.id()), tier, mark));
    }

    private static WhipItem artifact(WarriorWeaponSpec spec, WhipBehavior behavior, AccessoryRarity tier,
                                     MarkType mark) {
        return register(spec.id(), new ArtifactItem(spec, behavior, WeaponSounds.register(spec.id()), tier, mark));
    }

    private static WhipItem register(String name, WhipItem item) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, name), item);
    }

    /** Registers the whips and starts the marks and orders. Call once from the common entrypoint. */
    public static void initialize() {
        WhipEffects.initialize();
        WhipDrops.initialize();
        MinionMarks.initialize();
        MinionOrders.initialize();
        TimeZones.initialize();
        SerpentLash.registerMarkEffects();
        DragonheartWhip.registerMarkEffects();
        WorldEaterTendril.registerMarkEffects();
        BubbleGunMod.LOGGER.debug("Registered {} summoner whips", ALL.size());
    }
}
