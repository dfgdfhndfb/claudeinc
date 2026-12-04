package com.example.bubblegun.accessory;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;

/**
 * The slots of one accessory bag (storage first, then the equipment slots), written back into the bag's
 * {@code container} component on every change.
 */
public class BagInventory extends SimpleInventory {

    private final ItemStack bag;

    public BagInventory(ItemStack bag) {
        super(AccessoryBagItem.TOTAL_SLOTS);
        this.bag = bag;
        bag.getOrDefault(DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT).copyTo(heldStacks);
    }

    /** The bag these slots belong to. */
    public ItemStack getBag() {
        return bag;
    }

    @Override
    public boolean isValid(int slot, ItemStack stack) {
        return AccessoryBagItem.fits(slot, stack);
    }

    @Override
    public void markDirty() {
        super.markDirty();
        bag.set(DataComponentTypes.CONTAINER, ContainerComponent.fromStacks(heldStacks));
    }
}
