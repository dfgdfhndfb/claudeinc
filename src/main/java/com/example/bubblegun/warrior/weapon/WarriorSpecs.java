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

    /**
     * Dragon Slayer: very slow, enormous damage, Berserker Weight (the longer the charge, the mightier the blow);
     * combo of three (slow sweep, overhead slam, ground drag), blocks heavy blows and counters, special Dragon
     * Execution every 20 s.
     */
    public static final WarriorWeaponSpec DRAGON_SLAYER = WarriorWeaponSpec.builder("dragon_slayer")
            .damage(15.0f).attackSpeed(0.6f).reach(1.0f).knockback(0.9f).crit(0.05f, 2.0f)
            .weight(WarriorWeaponSpec.Weight.HEAVY).combo(3, 30).charge(50).specialCooldown(400)
            .block(0.6f, 5, 25).durability(2200)
            .move(WarriorMove.EQUIP, 24, 12)
            .move(WarriorMove.COMBO_1, 26, 13)
            .move(WarriorMove.COMBO_2, 30, 15)
            .move(WarriorMove.COMBO_3, 28, 12)
            .move(WarriorMove.AIR, 24, 10)
            .move(WarriorMove.CHARGED, 24, 8)
            .move(WarriorMove.SPECIAL, 40, 22)
            .move(WarriorMove.COUNTER, 20, 8)
            .build();

    /**
     * Cataclysm Maul: slow, high damage, stuns; combo of four (side swing, overhead, ground smash, dashing blow),
     * no block, special Ground Collapse every 15 s.
     */
    public static final WarriorWeaponSpec CATACLYSM_MAUL = WarriorWeaponSpec.builder("cataclysm_maul")
            .damage(13.0f).attackSpeed(0.7f).reach(0.5f).knockback(1.1f).crit(0.05f, 1.8f)
            .weight(WarriorWeaponSpec.Weight.HEAVY).combo(4, 28).charge(40).specialCooldown(300)
            .durability(2000)
            .move(WarriorMove.EQUIP, 22, 11)
            .move(WarriorMove.COMBO_1, 22, 11)
            .move(WarriorMove.COMBO_2, 24, 12)
            .move(WarriorMove.COMBO_3, 26, 13)
            .move(WarriorMove.COMBO_4, 20, 9)
            .move(WarriorMove.AIR, 22, 10)
            .move(WarriorMove.CHARGED, 24, 9)
            .move(WarriorMove.SPECIAL, 34, 18)
            .build();

    /**
     * Titanbreaker Axe: slow, very high damage, pierces armour and sunders it; combo of four (side blow, overhead
     * chop, butt strike, dashing blow), a short haft block and counter, special Titan Breaker every 16 s.
     */
    public static final WarriorWeaponSpec TITANBREAKER_AXE = WarriorWeaponSpec.builder("titanbreaker_axe")
            .damage(16.0f).attackSpeed(0.65f).reach(0.5f).knockback(0.8f).crit(0.07f, 2.0f)
            .weight(WarriorWeaponSpec.Weight.HEAVY).combo(4, 28).charge(40).specialCooldown(320)
            .block(0.4f, 4, 20).durability(2100)
            .move(WarriorMove.EQUIP, 20, 10)
            .move(WarriorMove.COMBO_1, 22, 10)
            .move(WarriorMove.COMBO_2, 24, 12)
            .move(WarriorMove.COMBO_3, 16, 6)
            .move(WarriorMove.COMBO_4, 20, 9)
            .move(WarriorMove.AIR, 22, 10)
            .move(WarriorMove.CHARGED, 24, 9)
            .move(WarriorMove.SPECIAL, 36, 20)
            .move(WarriorMove.COUNTER, 18, 7)
            .build();

    private WarriorSpecs() {
    }
}
