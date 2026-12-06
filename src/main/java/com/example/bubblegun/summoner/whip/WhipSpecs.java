package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;

/**
 * The numbers of the summoner's whips: summon damage per crack, cracks per second, how far the lash reaches, the
 * moves and their timing. Every whip has the same set of moves: a crack, a double crack, a spin, a charged crack,
 * a crack from the air and its ability; none blocks.
 */
public final class WhipSpecs {

    /**
     * Bubble Tamer: the first whip. A short soapy lash that marks what it hits so the minions hit it a little
     * harder; Bubble Mark sets every minion on one creature under a big rainbow seal.
     */
    public static final WarriorWeaponSpec BUBBLE_TAMER = whip("bubble_tamer", 6.0f, 1.4f, 1).build();

    /**
     * Serpent Lash: venom with every crack, worse the more it bites; Serpent Coil binds one creature in coils of
     * light for three constricting blows.
     */
    public static final WarriorWeaponSpec SERPENT_LASH = whip("serpent_lash", 8.5f, 1.4f, 2)
            .move(WarriorMove.SPECIAL, 32, 12, 18, 24)
            .build();

    /**
     * Jellyfish Tendril: shocks and slows what it cracks, the minions attack it faster; Electric Bloom opens a
     * flower of lightning tendrils round a creature, three discharges.
     */
    public static final WarriorWeaponSpec JELLYFISH_TENDRIL = whip("jellyfish_tendril", 8.0f, 1.5f, 2)
            .move(WarriorMove.SPECIAL, 26, 12, 15, 18)
            .build();

    /**
     * Rainbow Catastrophe: every crack gives the minions a random colour's blessing, stronger as the marks pile
     * up; Rainbow Storm brings five rainbow arcs crashing down round the aimed spot.
     */
    public static final WarriorWeaponSpec RAINBOW_CATASTROPHE = whip("rainbow_catastrophe", 11.0f, 1.45f, 3)
            .move(WarriorMove.SPECIAL, 34, 12, 15, 18, 21, 24)
            .specialCooldown(300)
            .build();

    /**
     * Abyssal Chainwhip: a heavy chain, slower and harder; it drags small creatures in and brands big ones;
     * Abyssal Execution tears four chains out of the ground into the marked creature.
     */
    public static final WarriorWeaponSpec ABYSSAL_CHAINWHIP = whip("abyssal_chainwhip", 15.0f, 1.0f, 3)
            .weight(WarriorWeaponSpec.Weight.MEDIUM).knockback(0.4f).crit(0.06f, 1.6f).durability(1400)
            .move(WarriorMove.EQUIP, 22, 11)
            .move(WarriorMove.COMBO_1, 20, 9)
            .move(WarriorMove.COMBO_2, 26, 9, 17)
            .move(WarriorMove.COMBO_3, 28, 11, 15, 19)
            .move(WarriorMove.AIR, 22, 10)
            .move(WarriorMove.CHARGED, 26, 13)
            .move(WarriorMove.SPECIAL, 36, 14, 18, 22, 26)
            .specialCooldown(320)
            .build();

    /**
     * Dragonheart Whip: sets what it cracks alight and brands it; five brands burst in fire; Dragon's Wrath calls
     * a spectral dragon down on the aimed spot.
     */
    public static final WarriorWeaponSpec DRAGONHEART_WHIP = whip("dragonheart_whip", 18.0f, 1.35f, 4)
            .crit(0.07f, 1.7f).durability(2000)
            .move(WarriorMove.SPECIAL, 40, 10, 24, 28)
            .specialCooldown(400)
            .build();

    private WhipSpecs() {
    }

    /**
     * The moves every whip shares, with the usual timing: a crack lands as the lash straightens, the double
     * crack's second as the backhand comes through, the spin three times round, the charged crack at its long
     * reach, the ability's first blow after its wind-up.
     */
    static WarriorWeaponSpec.Builder whip(String id, float damage, float speed, int stage) {
        return WarriorWeaponSpec.builder(id).summoner()
                .damage(damage).attackSpeed(speed).reach(2.0f).knockback(0.2f).crit(0.04f, 1.5f).stage(stage)
                .weight(WarriorWeaponSpec.Weight.LIGHT).combo(3, 24).charge(30).specialCooldown(240)
                .durability(800)
                .move(WarriorMove.EQUIP, 20, 10)
                .move(WarriorMove.COMBO_1, 16, 7)
                .move(WarriorMove.COMBO_2, 22, 7, 14)
                .move(WarriorMove.COMBO_3, 24, 9, 13, 17)
                .move(WarriorMove.AIR, 18, 8)
                .move(WarriorMove.CHARGED, 22, 11)
                .move(WarriorMove.SPECIAL, 30, 12);
    }
}
