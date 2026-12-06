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

    /** Every whip, in progression order. */
    public static final List<WhipItem> ALL = List.of(BUBBLE_TAMER, SERPENT_LASH, JELLYFISH_TENDRIL,
            RAINBOW_CATASTROPHE, ABYSSAL_CHAINWHIP, DRAGONHEART_WHIP);

    private SummonerWhips() {
    }

    private static WhipItem whip(WarriorWeaponSpec spec, WhipBehavior behavior, AccessoryRarity tier,
                                 MarkType mark) {
        return register(spec.id(), new WhipItem(spec, behavior, WeaponSounds.register(spec.id()), tier, mark));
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
        SerpentLash.registerMarkEffects();
        DragonheartWhip.registerMarkEffects();
        BubbleGunMod.LOGGER.debug("Registered {} summoner whips", ALL.size());
    }
}
