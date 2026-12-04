package com.example.bubblegun.summon;

/**
 * Characteristics of a minion that can be hurt. Health, damage, speed, attack speed and range are multiplied by
 * the owner's minion attributes (summoner armour and accessories) when they are used.
 *
 * @param health         hit points before the owner's minion health multiplier
 * @param damage         damage of one hit (or one projectile) before the owner's summon damage multiplier
 * @param speed          movement speed (the vanilla movement and flying speed attributes)
 * @param attackInterval ticks between attacks before the owner's attack speed multiplier
 * @param detectRange    how far around the owner enemies are looked for, in blocks
 * @param attackRange    how close the minion must be to attack, in blocks
 * @param slotCost       how many minion slots it takes
 * @param regeneration   health healed per second when it has not been hurt for a while
 * @param role           its battle role
 */
public record MinionStats(float health, float damage, float speed, int attackInterval, double detectRange,
                          double attackRange, int slotCost, float regeneration, MinionRole role) {

    public MinionStats {
        if (!(health > 0.0f) || damage < 0.0f || !(speed > 0.0f) || attackInterval < 1 || !(detectRange > 0.0)
                || !(attackRange > 0.0) || slotCost < 1 || regeneration < 0.0f || role == null) {
            throw new IllegalArgumentException("invalid minion stats");
        }
    }
}
