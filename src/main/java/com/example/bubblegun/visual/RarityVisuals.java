package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.accessory.AccessoryRarity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

/**
 * Rarity as the mod's effects show it, on the six steps of {@link AccessoryRarity} (common to mythic) for every
 * item of the mod: accessories carry their own, legendary weapons are legendary, everything else follows the
 * game's rarity. Shared by dropped items, pickups and equipping.
 */
public final class RarityVisuals {

    /** How fast the mythic colour runs through the rainbow, in turns per tick. */
    private static final float MYTHIC_HUE_SPEED = 0.01f;

    private RarityVisuals() {
    }

    /** Whether a stack is one of the mod's items (the only ones these effects touch). */
    public static boolean isModItem(ItemStack stack) {
        return !stack.isEmpty() && BubbleGunMod.MOD_ID.equals(Registries.ITEM.getId(stack.getItem()).getNamespace());
    }

    /** The visual rarity of a stack. */
    public static AccessoryRarity of(ItemStack stack) {
        WeaponVisuals.Look weapon = WeaponVisuals.of(stack);
        if (weapon != null && weapon.legendary()) {
            return AccessoryRarity.LEGENDARY;
        }
        return AccessoryRarity.of(stack);
    }

    /** The colour of a rarity (0xRRGGBB) at a moment: mythic runs through the rainbow. */
    public static int color(AccessoryRarity rarity, float time) {
        return rarity == AccessoryRarity.MYTHIC ? VisualPalette.rainbow(time * MYTHIC_HUE_SPEED)
                : rarity.color() & 0xFFFFFF;
    }

    /** The step of a rarity, 0 (common) to 5 (mythic). */
    public static int rank(AccessoryRarity rarity) {
        return rarity.ordinal();
    }
}
