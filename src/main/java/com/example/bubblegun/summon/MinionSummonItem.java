package com.example.bubblegun.summon;

import net.minecraft.entity.EntityType;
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
import net.minecraft.world.World;

import java.util.List;
import java.util.function.Supplier;

/**
 * A summoner weapon: right click summons one minion of the given type next to the player.
 */
public class MinionSummonItem extends Item {

    private static final int COOLDOWN_TICKS = 20;
    /** The minion appears this high above the player's feet. */
    private static final double SPAWN_HEIGHT = 1.0;

    private final Supplier<? extends EntityType<? extends MinionEntity>> minionType;
    private final SoundEvent summonSound;
    private final float minionDamage;

    /**
     * @param minionType   the minion to summon; a supplier, because the entity types are registered after the items
     * @param summonSound  played when the minion appears
     * @param minionDamage base damage of one hit of the minion, shown in the tooltip
     */
    public MinionSummonItem(Settings settings, Supplier<? extends EntityType<? extends MinionEntity>> minionType,
                            SoundEvent summonSound, float minionDamage) {
        super(settings);
        this.minionType = minionType;
        this.summonSound = summonSound;
        this.minionDamage = minionDamage;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(world instanceof ServerWorld serverWorld)) {
            return TypedActionResult.success(stack, true);
        }
        MinionEntity minion = minionType.get().create(serverWorld);
        if (minion == null) {
            return TypedActionResult.fail(stack);
        }
        minion.refreshPositionAndAngles(user.getX(), user.getY() + SPAWN_HEIGHT, user.getZ(), user.getYaw(), 0.0f);
        if (!MinionSummoning.summon(serverWorld, user, minion)) {
            return TypedActionResult.fail(stack);
        }
        world.playSound(null, user.getX(), user.getY(), user.getZ(), summonSound, SoundCategory.PLAYERS, 1.0f, 1.0f);
        user.getItemCooldownManager().set(this, COOLDOWN_TICKS);
        user.incrementStat(Stats.USED.getOrCreateStat(this));
        return TypedActionResult.success(stack, false);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("tooltip.bubblegun.summoner_class").formatted(Formatting.LIGHT_PURPLE));
        tooltip.add(Text.translatable("tooltip.bubblegun.minion_damage", formatDamage(minionDamage))
                .formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.bubblegun.minion_slot").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable(getTranslationKey() + ".desc").formatted(Formatting.DARK_AQUA));
    }

    private static String formatDamage(float damage) {
        return damage == Math.rint(damage) ? Integer.toString((int) damage) : Float.toString(damage);
    }
}
