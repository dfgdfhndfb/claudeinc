package com.example.bubblegun.accessory;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.EnumSet;
import java.util.Set;

/**
 * The eight equipment slots of the accessory bag. Only accessories in these slots work. Each slot takes some
 * kinds of accessories; the special slot takes any accessory, including ones of no kind.
 */
public enum AccessorySlotType {
    HEAD("head", EnumSet.of(AccessoryCategory.CRYSTAL)),
    NECK("neck", EnumSet.of(AccessoryCategory.AMULET, AccessoryCategory.NECKLACE)),
    CHEST("chest", EnumSet.of(AccessoryCategory.PENDANT)),
    BACK("back", EnumSet.of(AccessoryCategory.ARTIFACT)),
    LEFT_HAND("left_hand", EnumSet.of(AccessoryCategory.BRACELET)),
    RIGHT_HAND("right_hand", EnumSet.of(AccessoryCategory.BRACELET)),
    FINGER("finger", EnumSet.of(AccessoryCategory.RING)),
    SPECIAL("special", EnumSet.allOf(AccessoryCategory.class));

    private final String id;
    private final Set<AccessoryCategory> accepted;

    AccessorySlotType(String id, Set<AccessoryCategory> accepted) {
        this.id = id;
        this.accepted = accepted;
    }

    /** Translation key of the slot's name. */
    public String translationKey() {
        return "accessory_slot." + BubbleGunMod.MOD_ID + "." + id;
    }

    /** The empty-slot icon, a sprite of the block atlas. */
    public Identifier emptyIcon() {
        return Identifier.of(BubbleGunMod.MOD_ID, "item/empty_accessory_slot_" + id);
    }

    /** Whether the stack may be worn in this slot. */
    public boolean accepts(ItemStack stack) {
        if (!AccessoryBagItem.isAccessory(stack)) {
            return false;
        }
        AccessoryCategory category = AccessoryCategory.of(stack);
        return this == SPECIAL || (category != null && accepted.contains(category));
    }
}
