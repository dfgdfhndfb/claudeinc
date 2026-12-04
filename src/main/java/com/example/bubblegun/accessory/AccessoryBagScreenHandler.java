package com.example.bubblegun.accessory;

import com.mojang.datafixers.util.Pair;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The accessory bag window: 36 storage slots, 8 equipment slots and the player's inventory
 * (positions in {@link AccessoryBagLayout}).
 *
 * <p>Handler slot order: storage (0..35), equipment (36..43), player inventory (44..70), hotbar (71..79), which
 * matches the bag's own slot order for the first 44. Shift-click puts an accessory on if a fitting equipment slot
 * is free. The equip / take-off buttons of the screen arrive as button clicks: {@code id < 36} puts on the
 * accessory of that storage slot, {@code UNEQUIP_BUTTON + i} takes off equipment slot {@code i}.
 *
 * <p>The bag itself cannot be picked up or moved while its window is open, so it can never end up inside itself
 * or be duplicated; the window closes if the bag leaves the player.
 */
public class AccessoryBagScreenHandler extends ScreenHandler {

    /** Button ids from this value on take off equipment slots. */
    public static final int UNEQUIP_BUTTON = 100;

    private static final int HOTBAR_SIZE = 9;
    private static final int MAIN_ROWS = 3;
    private static final int BAG_END = AccessoryBagItem.TOTAL_SLOTS;

    private final Inventory bagInventory;
    /** The bag being edited; {@code null} on the client, which only mirrors the slots. */
    @Nullable
    private final ItemStack bag;

    /** Client constructor: the slots are filled by the server. */
    public AccessoryBagScreenHandler(int syncId, PlayerInventory playerInventory) {
        this(syncId, playerInventory, new SimpleInventory(AccessoryBagItem.TOTAL_SLOTS), null);
    }

    /** Server constructor for the bag the player opened. */
    public AccessoryBagScreenHandler(int syncId, PlayerInventory playerInventory, BagInventory bagInventory) {
        this(syncId, playerInventory, bagInventory, bagInventory.getBag());
    }

    private AccessoryBagScreenHandler(int syncId, PlayerInventory playerInventory, Inventory bagInventory,
                                      @Nullable ItemStack bag) {
        super(ModAccessories.ACCESSORY_BAG_SCREEN, syncId);
        this.bagInventory = bagInventory;
        this.bag = bag;
        bagInventory.onOpen(playerInventory.player);
        for (int i = 0; i < AccessoryBagItem.STORAGE_SLOTS; i++) {
            addSlot(new StorageSlot(bagInventory, i,
                    AccessoryBagLayout.GRID_X + (i % AccessoryBagLayout.GRID_COLUMNS) * AccessoryBagLayout.SLOT_SIZE,
                    AccessoryBagLayout.GRID_Y + (i / AccessoryBagLayout.GRID_COLUMNS) * AccessoryBagLayout.SLOT_SIZE));
        }
        AccessorySlotType[] types = AccessorySlotType.values();
        for (int i = 0; i < types.length; i++) {
            addSlot(new EquipmentSlot(bagInventory, AccessoryBagItem.STORAGE_SLOTS + i, types[i],
                    AccessoryBagLayout.equipmentX(i), AccessoryBagLayout.equipmentY(i)));
        }
        for (int row = 0; row < MAIN_ROWS; row++) {
            for (int column = 0; column < HOTBAR_SIZE; column++) {
                addSlot(new PlayerSlot(playerInventory, column + row * HOTBAR_SIZE + HOTBAR_SIZE,
                        AccessoryBagLayout.PLAYER_INVENTORY_X + column * AccessoryBagLayout.SLOT_SIZE,
                        AccessoryBagLayout.PLAYER_INVENTORY_Y + row * AccessoryBagLayout.SLOT_SIZE));
            }
        }
        for (int column = 0; column < HOTBAR_SIZE; column++) {
            addSlot(new PlayerSlot(playerInventory, column,
                    AccessoryBagLayout.PLAYER_INVENTORY_X + column * AccessoryBagLayout.SLOT_SIZE,
                    AccessoryBagLayout.HOTBAR_Y));
        }
    }

    /** How many storage slots hold something, for the counter in the header. */
    public int storedCount() {
        int count = 0;
        for (int i = 0; i < AccessoryBagItem.STORAGE_SLOTS; i++) {
            if (!bagInventory.getStack(i).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        if (bag == null) {
            return true;
        }
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.getStack(i) == bag) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean onButtonClick(PlayerEntity player, int id) {
        if (id >= 0 && id < AccessoryBagItem.STORAGE_SLOTS) {
            return equip(id);
        }
        int equipment = id - UNEQUIP_BUTTON;
        if (equipment >= 0 && equipment < AccessoryBagItem.EQUIPMENT_SLOTS) {
            return insertItemFrom(AccessoryBagItem.STORAGE_SLOTS + equipment, 0, AccessoryBagItem.STORAGE_SLOTS);
        }
        return false;
    }

    /**
     * Puts on the accessory of a storage slot: into a free fitting equipment slot, or swapped with the
     * accessory of the first fitting one.
     */
    private boolean equip(int storageSlot) {
        Slot from = slots.get(storageSlot);
        ItemStack stack = from.getStack();
        if (stack.isEmpty()) {
            return false;
        }
        if (insertItemFrom(storageSlot, AccessoryBagItem.STORAGE_SLOTS, BAG_END)) {
            return true;
        }
        // A swap moves the whole stack, and equipment slots hold one item.
        if (stack.getCount() > 1) {
            return false;
        }
        for (int i = AccessoryBagItem.STORAGE_SLOTS; i < BAG_END; i++) {
            Slot target = slots.get(i);
            if (target.canInsert(stack)) {
                ItemStack worn = target.getStack();
                target.setStack(stack);
                from.setStack(worn);
                return true;
            }
        }
        return false;
    }

    /** Moves the stack of one slot into the first free slots of a range; whether anything moved. */
    private boolean insertItemFrom(int slotIndex, int start, int end) {
        Slot slot = slots.get(slotIndex);
        ItemStack stack = slot.getStack();
        if (stack.isEmpty() || !insertItem(stack, start, end, false)) {
            return false;
        }
        if (stack.isEmpty()) {
            slot.setStack(ItemStack.EMPTY);
        } else {
            slot.markDirty();
        }
        return true;
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slotIndex) {
        Slot slot = slots.get(slotIndex);
        if (!slot.hasStack() || !slot.canTakeItems(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack original = slot.getStack().copy();
        boolean moved;
        if (slotIndex < AccessoryBagItem.STORAGE_SLOTS) {
            // Storage: put it on, or else into the player's inventory.
            moved = insertItemFrom(slotIndex, AccessoryBagItem.STORAGE_SLOTS, BAG_END)
                    || insertItemFrom(slotIndex, BAG_END, slots.size());
        } else if (slotIndex < BAG_END) {
            // Equipment: take it off into the storage, or else into the player's inventory.
            moved = insertItemFrom(slotIndex, 0, AccessoryBagItem.STORAGE_SLOTS)
                    || insertItemFrom(slotIndex, BAG_END, slots.size());
        } else {
            // Player inventory: put it on, or else store it.
            moved = insertItemFrom(slotIndex, AccessoryBagItem.STORAGE_SLOTS, BAG_END)
                    || insertItemFrom(slotIndex, 0, AccessoryBagItem.STORAGE_SLOTS);
        }
        return moved ? original : ItemStack.EMPTY;
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        bagInventory.onClose(player);
    }

    /** A storage slot: accessories only. */
    public static final class StorageSlot extends Slot {

        StorageSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            return AccessoryBagItem.isAccessory(stack);
        }
    }

    /** An equipment slot: only accessories that fit it, one at a time; shows its slot icon while empty. */
    public static final class EquipmentSlot extends Slot {

        private final AccessorySlotType type;

        EquipmentSlot(Inventory inventory, int index, AccessorySlotType type, int x, int y) {
            super(inventory, index, x, y);
            this.type = type;
        }

        /** Which body slot this is. */
        public AccessorySlotType getType() {
            return type;
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            return type.accepts(stack);
        }

        @Override
        public int getMaxItemCount() {
            return 1;
        }

        @Override
        public Pair<Identifier, Identifier> getBackgroundSprite() {
            return Pair.of(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, type.emptyIcon());
        }
    }

    /** A player inventory slot that keeps any accessory bag in place while a bag window is open. */
    private static final class PlayerSlot extends Slot {

        PlayerSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean canTakeItems(PlayerEntity player) {
            return !(getStack().getItem() instanceof AccessoryBagItem) && super.canTakeItems(player);
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            return !(getStack().getItem() instanceof AccessoryBagItem) && super.canInsert(stack);
        }
    }
}
