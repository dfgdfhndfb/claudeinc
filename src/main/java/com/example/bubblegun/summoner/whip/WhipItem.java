package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.accessory.ModAccessories;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import com.example.bubblegun.warrior.WeaponSounds;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Rarity;

import java.util.List;

/**
 * A summoner's whip (or another summoner weapon fought with like one): moves like a warrior weapon (same controls,
 * the server times every blow), but strikes with the player's summon damage, marks what it hits for the player's
 * minions ({@link MarkType}) and commands them ({@link MinionOrders}). Its rarity runs on the mod's six steps (up
 * to mythic), its name in that rarity's colour.
 */
public class WhipItem extends WarriorWeaponItem {

    private final AccessoryRarity tier;
    private final MarkType mark;
    private final boolean supreme;

    /**
     * @param tier how rare it is (its name's colour and its glow when dropped)
     * @param mark the mark its strikes leave
     */
    public WhipItem(WarriorWeaponSpec spec, WeaponBehavior behavior, WeaponSounds sounds, AccessoryRarity tier,
                    MarkType mark) {
        this(spec, behavior, sounds, tier, mark, false);
    }

    /**
     * @param tier    how rare it is (its name's colour and its glow when dropped)
     * @param mark    the mark its strikes leave
     * @param supreme whether it stands above its rarity: the summoner's last weapon, called Supreme in its tooltip
     */
    public WhipItem(WarriorWeaponSpec spec, WeaponBehavior behavior, WeaponSounds sounds, AccessoryRarity tier,
                    MarkType mark, boolean supreme) {
        super(spec, behavior, sounds, settings(spec, vanillaRarity(tier))
                .component(ModAccessories.ACCESSORY_RARITY, tier), 15);
        if (!spec.summoner()) {
            throw new IllegalArgumentException(spec.id() + " is not a summoner weapon");
        }
        this.tier = tier;
        this.mark = mark;
        this.supreme = supreme;
    }

    private static Rarity vanillaRarity(AccessoryRarity tier) {
        return switch (tier) {
            case COMMON -> Rarity.COMMON;
            case UNCOMMON -> Rarity.UNCOMMON;
            case RARE -> Rarity.RARE;
            case EPIC, LEGENDARY, MYTHIC -> Rarity.EPIC;
        };
    }

    /** How rare it is. */
    public AccessoryRarity tier() {
        return tier;
    }

    /** The mark its strikes leave. */
    public MarkType mark() {
        return mark;
    }

    @Override
    public Text getName(ItemStack stack) {
        return Text.translatable(getTranslationKey()).setStyle(Style.EMPTY.withColor(tier.color() & 0xFFFFFF));
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        String key = getTranslationKey();
        Text rarity = supreme ? Text.translatable("tooltip.bubblegun.whip_supreme").formatted(Formatting.GOLD)
                : Text.translatable("accessory_rarity.bubblegun." + tier.asString());
        tooltip.add(Text.translatable(tierKey(), rarity, spec().stage())
                .formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.bubblegun.whip_damage", formatted(spec().damage()))
                .formatted(Formatting.DARK_GREEN));
        tooltip.add(Text.translatable(key + ".role").formatted(Formatting.GOLD));
        tooltip.add(Text.translatable(key + ".mark").setStyle(Style.EMPTY.withColor(mark.color())));
        tooltip.add(Text.translatable(key + ".special").formatted(Formatting.LIGHT_PURPLE));
        tooltip.add(Text.translatable(controlsKey()).formatted(Formatting.DARK_GRAY));
    }

    /** The tooltip line naming what it is ("%s whip · stage %s"). */
    protected String tierKey() {
        return "tooltip.bubblegun.whip_tier";
    }

    /** The tooltip line explaining its controls. */
    protected String controlsKey() {
        return "tooltip.bubblegun.whip_controls";
    }

    private static String formatted(float value) {
        return value == Math.round(value) ? Integer.toString(Math.round(value)) : String.format("%.1f", value);
    }
}
