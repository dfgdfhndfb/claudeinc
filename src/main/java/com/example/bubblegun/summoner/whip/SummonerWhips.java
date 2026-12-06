package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.accessory.AccessoryRarity;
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

    /** Every whip, in progression order. */
    public static final List<WhipItem> ALL = List.of(BUBBLE_TAMER);

    private SummonerWhips() {
    }

    private static WhipItem register(String name, WhipItem item) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, name), item);
    }

    /** Registers the whips and starts the marks and orders. Call once from the common entrypoint. */
    public static void initialize() {
        MinionMarks.initialize();
        MinionOrders.initialize();
        BubbleGunMod.LOGGER.debug("Registered {} summoner whips", ALL.size());
    }
}
