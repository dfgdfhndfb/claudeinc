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
    public static final WarriorWeaponSpec ABYSSAL_CHAINWHIP = whip("abyssal_chainwhip", 19.0f, 1.0f, 4)
            .weight(WarriorWeaponSpec.Weight.MEDIUM).knockback(0.4f).crit(0.06f, 1.6f).durability(1400)
            .move(WarriorMove.EQUIP, 22, 11)
            .move(WarriorMove.COMBO_1, 20, 5)
            .move(WarriorMove.COMBO_2, 26, 6, 14)
            .move(WarriorMove.COMBO_3, 28, 8, 13, 17)
            .move(WarriorMove.AIR, 22, 6)
            .move(WarriorMove.CHARGED, 26, 8)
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

    /**
     * Celestial Ribbon: speeds the minions with every crack and seals what it hits; Celestial Parade sends
     * spirits of light diving at every sealed creature.
     */
    public static final WarriorWeaponSpec CELESTIAL_RIBBON = whip("celestial_ribbon", 17.0f, 1.5f, 4)
            .crit(0.07f, 1.7f).durability(2000)
            .move(WarriorMove.SPECIAL, 40, 8, 22, 25, 28)
            .specialCooldown(360)
            .build();

    /**
     * Bubble Hydra: three heads, three bites, up to three creatures at once; Triple Devour throws the heads at
     * three creatures in turn, each bite bursting.
     */
    public static final WarriorWeaponSpec BUBBLE_HYDRA = whip("bubble_hydra", 24.0f, 1.3f, 5)
            .crit(0.08f, 1.8f).durability(2600)
            .move(WarriorMove.SPECIAL, 34, 10, 14, 18, 22, 26)
            .specialCooldown(380)
            .build();

    /**
     * World Eater Tendril: a huge living tendril, slow and crushing on one creature, small tentacles lashing at
     * those near it; World Devour raises giant tentacles out of the ground.
     */
    public static final WarriorWeaponSpec WORLD_EATER_TENDRIL = whip("world_eater_tendril", 30.0f, 0.95f, 5)
            .weight(WarriorWeaponSpec.Weight.MEDIUM).knockback(0.5f).crit(0.08f, 1.8f).durability(3000)
            .move(WarriorMove.EQUIP, 24, 12)
            .move(WarriorMove.COMBO_1, 22, 6)
            .move(WarriorMove.COMBO_2, 28, 6, 15)
            .move(WarriorMove.COMBO_3, 30, 9, 14, 19)
            .move(WarriorMove.AIR, 24, 7)
            .move(WarriorMove.CHARGED, 28, 9)
            .move(WarriorMove.SPECIAL, 44, 14, 19, 24, 29, 34)
            .specialCooldown(420)
            .build();

    /**
     * Divine Soapwhip: cleanses what it hits of its blessings and blesses the minions instead; Divine Judgment
     * opens a great seal over the creatures and strikes them from the heavens again and again.
     */
    public static final WarriorWeaponSpec DIVINE_SOAPWHIP = whip("divine_soapwhip", 26.0f, 1.4f, 5)
            .crit(0.1f, 1.8f).durability(2800)
            .move(WarriorMove.SPECIAL, 44, 12, 20, 23, 26, 29, 32)
            .specialCooldown(400)
            .build();

    /**
     * Chrono Lash: slows what it hits more with every crack until its time stands still; Time Collapse slows a
     * whole area for eight seconds while the minions there strike faster.
     */
    public static final WarriorWeaponSpec CHRONO_LASH = whip("chrono_lash", 25.0f, 1.45f, 5)
            .crit(0.08f, 1.8f).durability(2800)
            .move(WarriorMove.SPECIAL, 30, 12, 16, 20)
            .specialCooldown(480)
            .build();

    /**
     * Bubble Sovereign: the summoner's last whip. Every crack crowns its creature for the minions, strengthens
     * them all and builds Sovereign Charge; SOVEREIGN DOMINION is a seal, summoning rings, chains, every minion
     * striking at once, a giant crown and a rainbow blast.
     */
    public static final WarriorWeaponSpec BUBBLE_SOVEREIGN = whip("bubble_sovereign", 34.0f, 1.35f, 5)
            .crit(0.1f, 2.0f).durability(4000)
            .move(WarriorMove.EQUIP, 26, 13)
            .move(WarriorMove.SPECIAL, 60, 8, 16, 22, 28, 34, 40, 50)
            .specialCooldown(600)
            .build();

    // The summoner's artefacts: fought with like whips (same controls, same framework), each its own way.

    /**
     * Marionette Strings: threads of light that pull the minions onto what they touch; Puppet Master jerks every
     * minion into one synchronized attack.
     */
    public static final WarriorWeaponSpec MARIONETTE_STRINGS = whip("marionette_strings", 7.0f, 1.5f, 2)
            .move(WarriorMove.SPECIAL, 30, 10, 16, 22)
            .specialCooldown(300)
            .build();

    /**
     * Bubble Bell: every ring sends out rings of soap energy and rouses the minions; Grand Resonance is a huge
     * wave that calls up temporary spirits.
     */
    public static final WarriorWeaponSpec BUBBLE_BELL = whip("bubble_bell", 10.0f, 1.3f, 3)
            .move(WarriorMove.SPECIAL, 34, 12, 18, 24)
            .specialCooldown(400)
            .build();

    /**
     * Abyssal Conductor: a conductor's staff with rings floating round its head; it shoots notes of abyssal
     * light, and its charged stroke switches the minions' formation; Abyssal Orchestra has every minion play its
     * own part of one attack.
     */
    public static final WarriorWeaponSpec ABYSSAL_CONDUCTOR = whip("abyssal_conductor", 16.0f, 1.4f, 4)
            .move(WarriorMove.SPECIAL, 44, 10, 14, 18, 22, 26, 30, 34, 38)
            .specialCooldown(420)
            .build();

    /**
     * Eternal Bubble Crown: a crown floating over the hand, crystals circling the player, one for every minion;
     * Eternal Court summons a temporary army of magical creatures.
     */
    public static final WarriorWeaponSpec ETERNAL_BUBBLE_CROWN = whip("eternal_bubble_crown", 24.0f, 1.4f, 5)
            .crit(0.1f, 1.8f).durability(3200)
            .move(WarriorMove.SPECIAL, 40, 10, 20, 30)
            .specialCooldown(900)
            .build();

    private WhipSpecs() {
    }

    /**
     * The moves every whip shares, with the usual timing: a crack lands as the lash straightens, a fifth of a
     * second after the click (a longer wind-up felt like the blow came late), the double
     * crack's second as the backhand comes through, the spin three times round, the charged crack at its long
     * reach, the ability's first blow after its wind-up.
     */
    static WarriorWeaponSpec.Builder whip(String id, float damage, float speed, int stage) {
        return WarriorWeaponSpec.builder(id).summoner()
                .damage(damage).attackSpeed(speed).reach(2.0f).knockback(0.2f).crit(0.04f, 1.5f).stage(stage)
                .weight(WarriorWeaponSpec.Weight.LIGHT).combo(3, 24).charge(30).specialCooldown(240)
                .durability(800)
                .move(WarriorMove.EQUIP, 20, 10)
                .move(WarriorMove.COMBO_1, 16, 4)
                .move(WarriorMove.COMBO_2, 22, 5, 12)
                .move(WarriorMove.COMBO_3, 24, 7, 11, 15)
                .move(WarriorMove.AIR, 18, 5)
                .move(WarriorMove.CHARGED, 22, 7)
                .move(WarriorMove.SPECIAL, 30, 12);
    }
}
