package com.example.bubblegun.ultimate.item;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ultimate.core.UltimateKind;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The sigils that unseal the expansion's ultimates ({@code <ultimate id>_sigil}). */
public final class UltimateItems {

    private static final Map<UltimateKind, Item> SIGILS = register();

    /** Every sigil, in the ultimates' order. */
    public static final List<Item> ALL = List.copyOf(SIGILS.values());

    private UltimateItems() {
    }

    /** The sigil of an expansion ultimate, or null for the first two (they need none). */
    public static Item sigil(UltimateKind kind) {
        return SIGILS.get(kind);
    }

    private static Map<UltimateKind, Item> register() {
        Map<UltimateKind, Item> sigils = new EnumMap<>(UltimateKind.class);
        for (UltimateKind kind : UltimateKind.values()) {
            if (!kind.expansion()) {
                continue;
            }
            Item item = new UltimateSigilItem(kind, new Item.Settings().maxCount(16).rarity(Rarity.EPIC)
                    .fireproof());
            Identifier id = Identifier.of(BubbleGunMod.MOD_ID, kind.id() + "_sigil");
            sigils.put(kind, Registry.register(Registries.ITEM, id, item));
        }
        return sigils;
    }

    /** Registers the sigils (through class loading). Call once with the ultimates. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered {} ultimate sigils", ALL.size());
    }
}
