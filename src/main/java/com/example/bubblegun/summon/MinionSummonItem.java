package com.example.bubblegun.summon;

import com.example.bubblegun.ModComponents;
import com.example.bubblegun.ModSounds;
import com.example.bubblegun.summoner.SummonerSounds;
import com.example.bubblegun.visual.SummonFx;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.List;

/**
 * A summoner weapon: right click summons one minion next to the player.
 *
 * <p>A weapon may offer several minion variants; sneak + right click switches between them (like the gun's
 * fire modes) and the chosen one is stored in the stack. With a weapon of a single kind, sneak + right click
 * recalls all of the player's minions instead.
 */
public class MinionSummonItem extends Item {

    private static final int COOLDOWN_TICKS = 20;
    private static final int SWITCH_COOLDOWN_TICKS = 6;
    private static final float SWITCH_VOLUME = 0.5f;
    private static final float SWITCH_PITCH = 1.4f;
    /** The minion appears this high above the player's feet. */
    private static final double SPAWN_HEIGHT = 1.0;

    private final List<MinionVariant> variants;
    private final SoundEvent summonSound;

    /**
     * @param variants    the minions this weapon can summon, in switching order; the first is the default
     * @param summonSound played when a minion appears
     * @throws IllegalArgumentException if no variant is given
     */
    public MinionSummonItem(Settings settings, List<MinionVariant> variants, SoundEvent summonSound) {
        super(settings.component(ModComponents.MINION_VARIANT, 0));
        if (variants.isEmpty()) {
            throw new IllegalArgumentException("a summoner weapon needs at least one minion variant");
        }
        this.variants = List.copyOf(variants);
        this.summonSound = summonSound;
    }

    /** The variant currently chosen on this stack (the first one for stacks without a valid choice). */
    public MinionVariant getVariant(ItemStack stack) {
        int index = stack.getOrDefault(ModComponents.MINION_VARIANT, 0);
        return variants.get(MathHelper.floorMod(index, variants.size()));
    }

    private boolean hasVariants() {
        return variants.size() > 1;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user.isSneaking()) {
            if (world instanceof ServerWorld serverWorld) {
                if (hasVariants()) {
                    switchVariant(world, user, stack);
                } else {
                    recall(serverWorld, user);
                }
            }
            user.getItemCooldownManager().set(this, SWITCH_COOLDOWN_TICKS);
            return TypedActionResult.consume(stack);
        }
        if (!(world instanceof ServerWorld serverWorld)) {
            return TypedActionResult.success(stack, true);
        }
        MinionEntity minion = getVariant(stack).type().get().create(serverWorld);
        if (minion == null) {
            return TypedActionResult.fail(stack);
        }
        minion.refreshPositionAndAngles(user.getX(), user.getY() + SPAWN_HEIGHT, user.getZ(), user.getYaw(), 0.0f);
        if (!MinionSummoning.summon(serverWorld, user, minion)) {
            return TypedActionResult.fail(stack);
        }
        world.playSound(null, user.getX(), user.getY(), user.getZ(), summonSound, SoundCategory.PLAYERS, 1.0f, 1.0f);
        SummonFx.play(serverWorld, user, minion, this);
        onSummoned(serverWorld, user, minion);
        user.getItemCooldownManager().set(this, COOLDOWN_TICKS);
        user.incrementStat(Stats.USED.getOrCreateStat(this));
        return TypedActionResult.success(stack, false);
    }

    /**
     * Called on the server right after a minion was summoned with this weapon, for the weapon's own summoning
     * effect (particles, a sound). Does nothing by default.
     */
    protected void onSummoned(ServerWorld world, PlayerEntity user, MinionEntity minion) {
    }

    /** Recalls all of the player's minions (sneak + right click with a weapon of a single minion kind). */
    private static void recall(ServerWorld world, PlayerEntity user) {
        int recalled = MinionSummoning.recallAll(world, user);
        user.sendMessage(Text.translatable("message.bubblegun.minions_recalled", recalled), true);
        if (recalled > 0) {
            world.playSound(null, user.getX(), user.getY(), user.getZ(), SummonerSounds.MINION_RECALL,
                    SoundCategory.PLAYERS, 0.8f, 1.0f);
        }
    }

    private void switchVariant(World world, PlayerEntity user, ItemStack stack) {
        int next = MathHelper.floorMod(stack.getOrDefault(ModComponents.MINION_VARIANT, 0) + 1, variants.size());
        stack.set(ModComponents.MINION_VARIANT, next);
        user.sendMessage(Text.translatable("message.bubblegun.variant",
                Text.translatable(variants.get(next).translationKey())), true);
        world.playSound(null, user.getX(), user.getY(), user.getZ(), ModSounds.SUMMON_VARIANT,
                SoundCategory.PLAYERS, SWITCH_VOLUME, SWITCH_PITCH);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        MinionVariant variant = getVariant(stack);
        tooltip.add(Text.translatable("tooltip.bubblegun.summoner_class").formatted(Formatting.LIGHT_PURPLE));
        if (hasVariants()) {
            tooltip.add(Text.translatable("tooltip.bubblegun.variant", Text.translatable(variant.translationKey()))
                    .formatted(Formatting.AQUA));
        }
        tooltip.add(Text.translatable("tooltip.bubblegun.minion_damage", formatDamage(variant.damage()))
                .formatted(Formatting.GRAY));
        tooltip.add(variant.slotCost() == 1
                ? Text.translatable("tooltip.bubblegun.minion_slot").formatted(Formatting.GRAY)
                : Text.translatable("tooltip.bubblegun.minion_slots", variant.slotCost()).formatted(Formatting.GRAY));
        tooltip.add(Text.translatable(variant.translationKey() + ".desc").formatted(Formatting.DARK_AQUA));
        tooltip.add(Text.translatable(hasVariants() ? "tooltip.bubblegun.variant_hint" : "tooltip.bubblegun.recall_hint")
                .formatted(Formatting.DARK_GRAY));
    }

    private static String formatDamage(float damage) {
        return damage == Math.rint(damage) ? Integer.toString((int) damage) : Float.toString(damage);
    }
}
