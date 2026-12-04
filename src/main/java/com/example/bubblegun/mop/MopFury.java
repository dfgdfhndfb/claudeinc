package com.example.bubblegun.mop;

import com.example.bubblegun.armor.WarriorArmorItem;
import com.example.bubblegun.armor.WarriorArmorTier;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * "Foam Fury" of the mop: warrior armour empowers the Bubble Mop Spear. Every worn warrior piece adds a quarter
 * of its set's {@link WarriorArmorTier#mopFury()}, and a whole set of one kind adds a quarter on top, so fury
 * runs from 0 (no warrior armour) to {@link #MAX} (the full top set).
 *
 * <p>Fury makes every mop move hit harder and spray more bubbles, and the slam most of all: a wider, harder
 * shockwave that throws enemies higher, a bigger fountain of bubbles and a rebound that bounces the player back
 * up. Holding the mop, the player also jumps higher and survives longer falls (see
 * {@link com.example.bubblegun.armor.WarriorSetBonus}).
 */
public final class MopFury {

    /** Fury of the full top set. */
    public static final float MAX = 1.25f;
    /** A whole set of one kind is worth this much more than its pieces. */
    public static final float FULL_SET_SYNERGY = 1.25f;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
    };

    /** Extra damage of every mop move per point of fury, as a fraction. */
    public static final float DAMAGE_PER_FURY = 0.35f;
    /** Extra slam damage per point of fury, on top of the general bonus. */
    public static final float SLAM_DAMAGE_PER_FURY = 0.5f;
    /** Extra slam radius per point of fury, as a fraction. */
    public static final float SLAM_RADIUS_PER_FURY = 0.4f;
    /** Extra bubbles per point of fury, as a fraction of the usual number. */
    public static final float BUBBLES_PER_FURY = 1.0f;
    /** Extra jump strength per point of fury while holding the mop, as a fraction. */
    public static final float JUMP_PER_FURY = 0.28f;
    /** Extra safe fall distance per point of fury while holding the mop, in blocks. */
    public static final float SAFE_FALL_PER_FURY = 3.0f;

    private MopFury() {
    }

    /** The player's fury, 0 to {@link #MAX}. */
    public static float of(PlayerEntity player) {
        float total = 0.0f;
        WarriorArmorTier setTier = null;
        boolean fullSet = true;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getEquippedStack(slot);
            if (!(stack.getItem() instanceof WarriorArmorItem piece)) {
                fullSet = false;
                continue;
            }
            total += piece.getTier().mopFury() / ARMOR_SLOTS.length;
            if (setTier == null) {
                setTier = piece.getTier();
            } else if (setTier != piece.getTier()) {
                fullSet = false;
            }
        }
        return Math.min(MAX, fullSet ? total * FULL_SET_SYNERGY : total);
    }

    /** A number of bubbles scaled up by the player's fury. */
    public static int bubbles(PlayerEntity player, int count) {
        return Math.round(count * (1.0f + BUBBLES_PER_FURY * of(player)));
    }
}
