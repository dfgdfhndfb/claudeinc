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
            .damage(9.0f).attackSpeed(1.1f).reach(1.5f).knockback(0.5f).crit(0.08f, 1.6f).stage(4)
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
            .damage(18.0f).attackSpeed(0.6f).reach(1.0f).knockback(0.9f).crit(0.05f, 2.0f).stage(5)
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
            .damage(11.0f).attackSpeed(0.7f).reach(0.5f).knockback(1.1f).crit(0.05f, 1.8f).stage(2)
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
            .damage(13.0f).attackSpeed(0.65f).reach(0.5f).knockback(0.8f).crit(0.07f, 2.0f).stage(2)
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
            .damage(5.0f).attackSpeed(2.0f).knockback(0.25f).crit(0.12f, 1.6f).stage(4)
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
            .damage(4.0f).attackSpeed(1.8f).reach(-0.5f).knockback(0.5f).crit(0.1f, 1.75f).stage(1)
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

    /**
     * Royal Chakrams: two large round blades, one in each hand. Quick spinning slashes, a throw of one chakram that
     * curves out and back to the hand, both thrown one after the other, a spin in the air, a charged circular
     * attack with both chakrams sent round the player, and Royal Orbit (both circling the player for six seconds).
     * Paired: one in each hand.
     */
    public static final WarriorWeaponSpec ROYAL_CHAKRAMS = WarriorWeaponSpec.builder("royal_chakrams")
            .damage(5.5f).attackSpeed(1.6f).knockback(0.3f).crit(0.1f, 1.7f).stage(3)
            .weight(WarriorWeaponSpec.Weight.LIGHT).combo(4, 20).charge(24).specialCooldown(320)
            .block(0.35f, 7, 26).durability(1600).paired()
            .move(WarriorMove.EQUIP, 14, 7)
            .move(WarriorMove.COMBO_1, 9, 4)
            .move(WarriorMove.COMBO_2, 9, 4)
            .move(WarriorMove.COMBO_3, 12, 5)
            .move(WarriorMove.COMBO_4, 16, 5, 9)
            .move(WarriorMove.AIR, 14, 5)
            .move(WarriorMove.CHARGED, 22, 6)
            .move(WarriorMove.SPECIAL, 24, 8)
            .move(WarriorMove.COUNTER, 10, 3)
            .build();

    /**
     * Serpent Chainblade: a sickle blade on a long chain from a short heavy handle. Lashes along an arc, a spin
     * with the chain at full length, a throw that hooks light foes and drags them back, a vertical lash from the
     * air, a charged spin that grows wider, and Serpent Bind (the chain wraps a foe: slows it, pulls a light one
     * in). The chain's reach is its own: the blade sweeps four and more blocks out.
     */
    public static final WarriorWeaponSpec SERPENT_CHAINBLADE = WarriorWeaponSpec.builder("serpent_chainblade")
            .damage(8.0f).attackSpeed(1.2f).knockback(0.4f).crit(0.08f, 1.8f).stage(4)
            .weight(WarriorWeaponSpec.Weight.MEDIUM).combo(4, 24).charge(30).specialCooldown(300)
            .block(0.4f, 6, 24).durability(1700)
            .move(WarriorMove.EQUIP, 14, 7)
            .move(WarriorMove.COMBO_1, 15, 2)
            .move(WarriorMove.COMBO_2, 15, 2)
            .move(WarriorMove.COMBO_3, 21, 2)
            .move(WarriorMove.COMBO_4, 18, 3)
            .move(WarriorMove.AIR, 15, 2)
            .move(WarriorMove.CHARGED, 26, 3)
            .move(WarriorMove.SPECIAL, 30, 4)
            .move(WarriorMove.COUNTER, 13, 2)
            .build();

    /**
     * Eclipse Scythe: a huge curved blade on a long ringed haft, a small core floating where blade meets haft.
     * Wide sweeps both ways, a whirl round the player, a reaping pull that drags foes in, a downward reap from the
     * air, a charged circular reap, and Eclipse Harvest (a great circular sweep; the foes it cuts give off motes of
     * energy that fly back and heal the wielder). Every hit heals a little too, within a limit.
     */
    public static final WarriorWeaponSpec ECLIPSE_SCYTHE = WarriorWeaponSpec.builder("eclipse_scythe")
            .damage(11.0f).attackSpeed(0.9f).reach(1.5f).knockback(0.5f).crit(0.06f, 1.8f).stage(4)
            .weight(WarriorWeaponSpec.Weight.MEDIUM).combo(4, 26).charge(36).specialCooldown(360)
            .block(0.45f, 6, 24).durability(2000)
            .move(WarriorMove.EQUIP, 18, 9)
            .move(WarriorMove.COMBO_1, 18, 8)
            .move(WarriorMove.COMBO_2, 18, 8)
            .move(WarriorMove.COMBO_3, 22, 10)
            .move(WarriorMove.COMBO_4, 20, 9)
            .move(WarriorMove.AIR, 18, 8)
            .move(WarriorMove.CHARGED, 22, 8)
            .move(WarriorMove.SPECIAL, 30, 14)
            .move(WarriorMove.COUNTER, 16, 6)
            .build();

    /**
     * Quadruple Reaper: a long black haft with two hooked scythe blades at each end, four in all, crimson light in
     * their veins; held in the middle and spun. A rising reap with the upper blades, a reap back with the lower
     * ones, a twirl that sweeps all four through the front, a crossing double reap, a cartwheel from the air, a
     * charged full spin, a quick double riposte, and Reaper's Maelstrom (the reaper spins in place while the
     * blades drag foes in, then flings them out with a final cross). Every fourth blow that lands in quick
     * succession is a Fourfold Cut, much harder.
     */
    public static final WarriorWeaponSpec QUADRUPLE_REAPER = WarriorWeaponSpec.builder("quadruple_reaper")
            .damage(12.0f).attackSpeed(0.85f).reach(1.5f).knockback(0.5f).crit(0.07f, 1.8f).stage(5)
            .weight(WarriorWeaponSpec.Weight.MEDIUM).combo(4, 28).charge(40).specialCooldown(400)
            .block(0.45f, 6, 24).durability(2200)
            .move(WarriorMove.EQUIP, 20, 10)
            .move(WarriorMove.COMBO_1, 18, 8)
            .move(WarriorMove.COMBO_2, 18, 8)
            .move(WarriorMove.COMBO_3, 24, 8, 12, 16)
            .move(WarriorMove.COMBO_4, 22, 9, 12)
            .move(WarriorMove.AIR, 20, 7, 11)
            .move(WarriorMove.CHARGED, 26, 8, 12, 16, 20)
            .move(WarriorMove.SPECIAL, 44, 6, 10, 14, 18, 22, 26, 32)
            .move(WarriorMove.COUNTER, 14, 4, 7)
            .build();

    /**
     * Worldsplitter Greatblade: the class's legendary weapon, a vast pearl-layered blade split by a glowing rainbow
     * crack, gold and dark metal at the hilt, fragments floating round the blade. A heavy horizontal blow, a
     * vertical one, a strike behind a short dash, a double slash, a plunge from the air, a charged blow that throws
     * an energy wave, and Worldsplitter (the blade raised while energy gathers round it, then brought down: a vast
     * glowing cut opens in the air ahead, a wave runs along the ground, rainbow cracks split the ground and slowly
     * close).
     */
    public static final WarriorWeaponSpec WORLDSPLITTER_GREATBLADE =
            WarriorWeaponSpec.builder("worldsplitter_greatblade")
            .damage(17.0f).attackSpeed(0.7f).reach(1.0f).knockback(0.9f).crit(0.08f, 2.0f).stage(5).legendary()
            .weight(WarriorWeaponSpec.Weight.HEAVY).combo(4, 28).charge(40).specialCooldown(480)
            .block(0.55f, 6, 24).durability(3000)
            .move(WarriorMove.EQUIP, 24, 12)
            .move(WarriorMove.COMBO_1, 24, 11)
            .move(WarriorMove.COMBO_2, 26, 12)
            .move(WarriorMove.COMBO_3, 22, 9)
            .move(WarriorMove.COMBO_4, 28, 8, 16)
            .move(WarriorMove.AIR, 24, 10)
            .move(WarriorMove.CHARGED, 26, 9)
            .move(WarriorMove.SPECIAL, 44, 4, 10, 16, 24)
            .move(WarriorMove.COUNTER, 20, 8)
            .build();

    /**
     * Tidal Breaker: the legendary hammer of the endless ocean, a massive two-handed head of dark sea-metal round a
     * churning water core. Fast side swings for a hammer that splash water (combo 1-3), a two-handed overhead that
     * sends a wave (combo 4), a slam from the air, a charged whirlpool slam that becomes Ocean Breaker with enough
     * Ocean Pressure, landing waves, and Tidal Impact (special, every 18 s); sneaking with full pressure, the special
     * is World Tidebreaker instead (its own 90 s cooldown). No block: it is all offence. The special's first strike
     * (tick 2) raises the hammer, the second (tick 18) is Tidal Impact's slam.
     */
    public static final WarriorWeaponSpec TIDAL_BREAKER = WarriorWeaponSpec.builder("tidal_breaker")
            .damage(15.0f).attackSpeed(0.75f).reach(0.5f).knockback(1.0f).crit(0.07f, 1.9f).stage(5).legendary()
            .weight(WarriorWeaponSpec.Weight.HEAVY).combo(4, 28).charge(40).specialCooldown(360)
            .durability(2800)
            .move(WarriorMove.EQUIP, 22, 11)
            .move(WarriorMove.COMBO_1, 16, 7)
            .move(WarriorMove.COMBO_2, 16, 7)
            .move(WarriorMove.COMBO_3, 18, 8)
            .move(WarriorMove.COMBO_4, 28, 14)
            .move(WarriorMove.AIR, 22, 10)
            .move(WarriorMove.CHARGED, 24, 9)
            .move(WarriorMove.SPECIAL, 32, 2, 18)
            .build();

    private WarriorSpecs() {
    }
}
