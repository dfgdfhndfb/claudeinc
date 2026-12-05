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

    /**
     * Twin Abyss Blades: two curved blades, one a little longer. The fastest weapon: a five-step combo of
     * alternating slashes ending in a cross strike, a dash, an air flurry, a charged dash through every foe in the
     * way, a quick parry with a double counter, and Phantom Dance (seven strikes around a foe, the last a crossing
     * wave). Paired: one blade in each hand.
     */
    public static final WarriorWeaponSpec TWIN_ABYSS_BLADES = WarriorWeaponSpec.builder("twin_abyss_blades")
            .damage(5.0f).attackSpeed(2.0f).knockback(0.25f).crit(0.12f, 1.6f)
            .weight(WarriorWeaponSpec.Weight.LIGHT).combo(5, 16).charge(16).specialCooldown(260)
            .block(0.3f, 8, 30).durability(1400).paired()
            .move(WarriorMove.EQUIP, 14, 7)
            .move(WarriorMove.COMBO_1, 8, 3)
            .move(WarriorMove.COMBO_2, 8, 3)
            .move(WarriorMove.COMBO_3, 10, 4)
            .move(WarriorMove.COMBO_4, 12, 5)
            .move(WarriorMove.COMBO_5, 16, 7)
            .move(WarriorMove.AIR, 14, 4, 8)
            .move(WarriorMove.CHARGED, 14, 5)
            .move(WarriorMove.SPECIAL, 40, 6, 10, 14, 18, 22, 26, 32)
            .move(WarriorMove.COUNTER, 10, 3, 6)
            .build();

    /**
     * Bubblebreaker Gauntlets: massive gauntlets on both fists. Left and right jabs, a flurry, an uppercut that
     * throws foes up and a two-handed hammer blow; a dive punch from the air, a charged power punch, a guard that
     * turns a parried blow into a quick counter, and Bubble Barrage (a storm of punches whose final soap shockwave
     * grows with the hit streak). Paired: one gauntlet on each hand.
     */
    public static final WarriorWeaponSpec BUBBLEBREAKER_GAUNTLETS = WarriorWeaponSpec.builder("bubblebreaker_gauntlets")
            .damage(6.0f).attackSpeed(1.8f).reach(-0.5f).knockback(0.5f).crit(0.1f, 1.75f)
            .weight(WarriorWeaponSpec.Weight.MEDIUM).combo(5, 18).charge(24).specialCooldown(280)
            .block(0.5f, 6, 24).durability(1800).paired()
            .move(WarriorMove.EQUIP, 12, 6)
            .move(WarriorMove.COMBO_1, 7, 2)
            .move(WarriorMove.COMBO_2, 7, 2)
            .move(WarriorMove.COMBO_3, 12, 3, 6, 9)
            .move(WarriorMove.COMBO_4, 14, 5)
            .move(WarriorMove.COMBO_5, 18, 8)
            .move(WarriorMove.AIR, 16, 8)
            .move(WarriorMove.CHARGED, 16, 5)
            .move(WarriorMove.SPECIAL, 40, 4, 7, 10, 13, 16, 19, 22, 25, 32)
            .move(WarriorMove.COUNTER, 8, 2, 5)
            .build();

    private WarriorSpecs() {
    }
}
