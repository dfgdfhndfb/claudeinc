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
