package com.example.bubblegun.accessory;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModSounds;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import com.example.bubblegun.visual.VisualPalette;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/**
 * The soap accessory bag: right click opens its window with 36 storage slots and 8 equipment slots. Accessories
 * only work while worn in the equipment slots of the first bag the player carries (see {@link AccessoryEffects}).
 * The bag swells as it fills: its model has six variants picked by the {@code bubblegun:fill} item predicate
 * ({@link #fillStage}).
 *
 * <p>The bag keeps everything in its {@code container} component: storage slots first, then equipment slots in
 * {@link AccessorySlotType} order.
 */
public class AccessoryBagItem extends Item {

    public static final int STORAGE_SLOTS = 36;
    public static final int EQUIPMENT_SLOTS = AccessorySlotType.values().length;
    public static final int TOTAL_SLOTS = STORAGE_SLOTS + EQUIPMENT_SLOTS;
    /** Number of swollen model variants after the empty one. */
    public static final int FILL_STAGES = 5;
    /** Accessory counts at which the bag reaches each next fill stage. */
    private static final int[] STAGE_THRESHOLDS = {1, 4, 9, 18, 30};
    /** Items that may go into the bag; accessories add themselves to this tag. */
    public static final TagKey<Item> ACCESSORIES = TagKey.of(RegistryKeys.ITEM,
            Identifier.of(BubbleGunMod.MOD_ID, "accessories"));

    public AccessoryBagItem(Settings settings) {
        super(settings.maxCount(1).component(DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT));
    }

    /** Whether the stack may go into an accessory bag. */
    public static boolean isAccessory(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(ACCESSORIES) && !(stack.getItem() instanceof AccessoryBagItem);
    }

    /** Whether the stack may go into bag slot {@code slot}: any accessory in storage, fitting ones in equipment. */
    public static boolean fits(int slot, ItemStack stack) {
        if (slot < STORAGE_SLOTS) {
            return isAccessory(stack);
        }
        int equipment = slot - STORAGE_SLOTS;
        return equipment < EQUIPMENT_SLOTS && AccessorySlotType.values()[equipment].accepts(stack);
    }

    /** All bag slots in order, empty ones included, always {@link #TOTAL_SLOTS} long. */
    public static List<ItemStack> slots(ItemStack bag) {
        DefaultedList<ItemStack> stacks = DefaultedList.ofSize(TOTAL_SLOTS, ItemStack.EMPTY);
        bag.getOrDefault(DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT).copyTo(stacks);
        return stacks;
    }

    /** Worn accessories by equipment slot; empty stacks for free slots. */
    public static List<ItemStack> equipped(ItemStack bag) {
        return slots(bag).subList(STORAGE_SLOTS, TOTAL_SLOTS);
    }

    /** How many accessories the bag holds, worn ones included. */
    public static int count(ItemStack bag) {
        return (int) slots(bag).stream().filter(stack -> !stack.isEmpty()).count();
    }

    /** How swollen the bag looks: 0 when empty up to {@link #FILL_STAGES}. */
    public static int fillStage(ItemStack bag) {
        int count = count(bag);
        int stage = 0;
        while (stage < STAGE_THRESHOLDS.length && count >= STAGE_THRESHOLDS[stage]) {
            stage++;
        }
        return stage;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack bag = user.getStackInHand(hand);
        if (!world.isClient()) {
            user.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                    (syncId, playerInventory, player) ->
                            new AccessoryBagScreenHandler(syncId, playerInventory, new BagInventory(bag)),
                    bag.getName()));
            world.playSound(null, user.getX(), user.getY(), user.getZ(), ModSounds.UI_BAG_OPEN,
                    SoundCategory.PLAYERS, 0.8f, 1.0f);
            if (world instanceof ServerWorld serverWorld) {
                // A puff of bubbles from the bag's mouth as it opens.
                Vec3d mouth = user.getEyePos().add(user.getRotationVector().multiply(0.5)).add(0.0, -0.4, 0.0);
                VisualFx.burst(serverWorld, mouth, BubbleParticles.TINY_BUBBLE, 6, 0.15, 0.04);
                VisualFx.burst(serverWorld, mouth, BubbleParticles.MAGIC_SPARK.of(VisualPalette.TURQUOISE, 0.6f), 3,
                        0.15, 0.03);
            }
        }
        return TypedActionResult.success(bag, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        List<ItemStack> slots = slots(stack);
        long stored = slots.subList(0, STORAGE_SLOTS).stream().filter(item -> !item.isEmpty()).count();
        List<ItemStack> worn = slots.subList(STORAGE_SLOTS, TOTAL_SLOTS).stream()
                .filter(item -> !item.isEmpty()).toList();
        tooltip.add(Text.translatable("tooltip.bubblegun.bag_fill", stored, STORAGE_SLOTS)
                .formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("tooltip.bubblegun.bag_worn", worn.size(), EQUIPMENT_SLOTS)
                .formatted(Formatting.AQUA));
        for (ItemStack accessory : worn) {
            tooltip.add(Text.literal(" • ").append(accessory.getName()).formatted(Formatting.GRAY));
        }
        tooltip.add(Text.translatable("tooltip.bubblegun.bag_hint").formatted(Formatting.DARK_GRAY));
    }
}
