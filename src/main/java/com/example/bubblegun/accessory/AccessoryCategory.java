package com.example.bubblegun.accessory;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Kinds of accessories. An accessory belongs to a kind through the item tag {@code bubblegun:accessory/<id>};
 * the kind decides which equipment slots it fits ({@link AccessorySlotType}).
 */
public enum AccessoryCategory {
    AMULET("amulets"),
    RING("rings"),
    NECKLACE("necklaces"),
    BRACELET("bracelets"),
    PENDANT("pendants"),
    CRYSTAL("crystals"),
    ARTIFACT("artifacts"),
    BUBBLE_TALISMAN("bubble_talismans");

    private final String id;
    private final TagKey<Item> tag;

    AccessoryCategory(String id) {
        this.id = id;
        this.tag = TagKey.of(RegistryKeys.ITEM, Identifier.of(BubbleGunMod.MOD_ID, "accessory/" + id));
    }

    /** Translation key of the kind's name. */
    public String translationKey() {
        return "accessory_category." + BubbleGunMod.MOD_ID + "." + id;
    }

    /** The kind of an accessory, or {@code null} if it is in none of the kind tags. */
    @Nullable
    public static AccessoryCategory of(ItemStack stack) {
        for (AccessoryCategory category : values()) {
            if (stack.isIn(category.tag)) {
                return category;
            }
        }
        return null;
    }
}
