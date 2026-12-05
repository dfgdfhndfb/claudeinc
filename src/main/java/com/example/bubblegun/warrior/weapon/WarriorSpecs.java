package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;

/**
 * The numbers of every warrior weapon, kept apart from their behaviors (which need the game) so the animation
 * preview can play their moves with the real timings.
 */
public final class WarriorSpecs {

    /**
     * Abyssal Glaive: medium speed and damage, long reach, a parry at reach; combo of four (sweep, chop, whirl,
     * thrust), charged spinning cleave, special Abyssal Crescent every 12 s.
     */
    public static final WarriorWeaponSpec ABYSSAL_GLAIVE = WarriorWeaponSpec.builder("abyssal_glaive")
            .damage(8.0f).attackSpeed(1.1f).reach(1.5f).knockback(0.5f).crit(0.08f, 1.6f)
            .weight(WarriorWeaponSpec.Weight.MEDIUM).combo(4, 24).charge(30).specialCooldown(240)
            .block(0.45f, 7, 30).durability(1400)
            .move(WarriorMove.EQUIP, 16, 8)
            .move(WarriorMove.COMBO_1, 14, 6)
            .move(WarriorMove.COMBO_2, 16, 8)
            .move(WarriorMove.COMBO_3, 20, 9)
            .move(WarriorMove.COMBO_4, 16, 7)
            .move(WarriorMove.AIR, 14, 6)
            .move(WarriorMove.CHARGED, 18, 6)
            .move(WarriorMove.SPECIAL, 22, 9)
            .move(WarriorMove.COUNTER, 12, 4)
            .build();

    private WarriorSpecs() {
    }
}
