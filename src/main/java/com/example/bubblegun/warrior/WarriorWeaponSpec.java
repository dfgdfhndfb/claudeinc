package com.example.bubblegun.warrior;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The numbers of one warrior weapon: its stats, how it blocks, and the timing of each of its moves. Shared by the
 * server (which deals the damage) and the client (which predicts the player's own moves and animates them).
 *
 * @param id                   item id (without the namespace)
 * @param damage               base attack damage, as the item's attack damage attribute shows it
 * @param attackSpeed          attack speed shown in the tooltip (the moves' own timing is in {@code timings})
 * @param reach                extra reach in blocks over a bare hand
 * @param knockback            base knockback of a hit
 * @param critChance           chance 0..1 that a hit is critical
 * @param critMultiplier       damage multiplier of a critical hit
 * @param weight               how heavy the weapon is: heavy weapons shake the camera and slow charging more
 * @param comboLength          steps in the combo (1..5)
 * @param comboResetTicks      the combo starts over after this long without an attack
 * @param chargeFullTicks      ticks to a full charge; 0 if the weapon has no charged attack
 * @param specialCooldownTicks cooldown of the special ability
 * @param block                how the weapon blocks
 * @param durability           item durability
 * @param paired               whether the weapon is a pair held in both hands (twin blades, gauntlets): the
 *                             second one is drawn in the off hand
 * @param stage                where in the mod's progression it is made, 1 (start) to 5 (late game)
 * @param legendary            whether it is the class's legendary weapon (its name shows in gold)
 * @param summoner             whether it is a summoner's weapon (a whip): its blows are worth its damage times
 *                             the player's summon damage, build no berserker momentum and command minions
 * @param timings              timing of every move the weapon has
 */
public record WarriorWeaponSpec(String id, float damage, float attackSpeed, float reach, float knockback,
                                float critChance, float critMultiplier, Weight weight, int comboLength,
                                int comboResetTicks, int chargeFullTicks, int specialCooldownTicks, Block block,
                                int durability, boolean paired, int stage, boolean legendary, boolean summoner,
                                Map<WarriorMove, MoveTiming> timings) {

    /** How heavy a weapon is. */
    public enum Weight {
        LIGHT, MEDIUM, HEAVY
    }

    /**
     * How a weapon blocks.
     *
     * @param guard       share 0..1 of a frontal blow a held block takes off; 0 if the weapon cannot block
     * @param parryTicks  a blow within this many ticks of raising the block is parried (negated and countered)
     * @param counterTicks after a parry, an attack within this many ticks is a counter
     */
    public record Block(float guard, int parryTicks, int counterTicks) {

        /** A weapon that cannot block. */
        public static final Block NONE = new Block(0.0f, 0, 0);

        /** Whether the weapon can block at all. */
        public boolean canBlock() {
            return guard > 0.0f || parryTicks > 0;
        }
    }

    /**
     * Timing of one move.
     *
     * @param duration  ticks until the next move may start
     * @param impact    ticks from the start to the moment it lands (the damage is dealt then)
     * @param followUps ticks from the start of further strikes of the same move (a flurry), in order, after the
     *                  impact; empty for a single blow
     */
    public record MoveTiming(int duration, int impact, List<Integer> followUps) {

        public MoveTiming {
            if (duration <= 0 || impact < 0 || impact > duration) {
                throw new IllegalArgumentException("bad move timing " + duration + "/" + impact);
            }
            int previous = impact;
            for (int strike : followUps) {
                if (strike <= previous || strike > duration) {
                    throw new IllegalArgumentException("bad follow-up strike " + strike + " in " + duration + "/"
                            + impact + " " + followUps);
                }
                previous = strike;
            }
            followUps = List.copyOf(followUps);
        }

        /** A move that lands once. */
        public MoveTiming(int duration, int impact) {
            this(duration, impact, List.of());
        }

        /** How many times the move strikes (the impact and every follow-up). */
        public int strikes() {
            return 1 + followUps.size();
        }

        /** Ticks from the start to a strike (0: the impact). */
        public int strikeAt(int strike) {
            return strike == 0 ? impact : followUps.get(strike - 1);
        }
    }

    public WarriorWeaponSpec {
        if (comboLength < 1 || comboLength > 5) {
            throw new IllegalArgumentException(id + ": combo length must be 1..5, got " + comboLength);
        }
        for (int i = 0; i < comboLength; i++) {
            if (!timings.containsKey(WarriorMove.comboStep(i))) {
                throw new IllegalArgumentException(id + ": no timing for combo step " + (i + 1));
            }
        }
        timings = Collections.unmodifiableMap(new EnumMap<>(timings));
    }

    /** Timing of a move, or {@code null} if the weapon does not have it. */
    public MoveTiming timing(WarriorMove move) {
        return timings.get(move);
    }

    /** Whether the weapon has a move. */
    public boolean has(WarriorMove move) {
        return timings.containsKey(move);
    }

    /** Starts building a spec. */
    public static Builder builder(String id) {
        return new Builder(id);
    }

    /** Builds a {@link WarriorWeaponSpec}; every value has a sensible default. */
    public static final class Builder {

        private final String id;
        private float damage = 6.0f;
        private float attackSpeed = 1.2f;
        private float reach;
        private float knockback = 0.4f;
        private float critChance = 0.05f;
        private float critMultiplier = 1.5f;
        private Weight weight = Weight.MEDIUM;
        private int comboLength = 1;
        private int comboResetTicks = 20;
        private int chargeFullTicks;
        private int specialCooldownTicks = 200;
        private Block block = Block.NONE;
        private int durability = 1000;
        private boolean paired;
        private int stage = 1;
        private boolean legendary;
        private boolean summoner;
        private final Map<WarriorMove, MoveTiming> timings = new EnumMap<>(WarriorMove.class);

        private Builder(String id) {
            this.id = id;
        }

        public Builder damage(float value) {
            this.damage = value;
            return this;
        }

        public Builder attackSpeed(float value) {
            this.attackSpeed = value;
            return this;
        }

        public Builder reach(float value) {
            this.reach = value;
            return this;
        }

        public Builder knockback(float value) {
            this.knockback = value;
            return this;
        }

        public Builder crit(float chance, float multiplier) {
            this.critChance = chance;
            this.critMultiplier = multiplier;
            return this;
        }

        public Builder weight(Weight value) {
            this.weight = value;
            return this;
        }

        public Builder combo(int length, int resetTicks) {
            this.comboLength = length;
            this.comboResetTicks = resetTicks;
            return this;
        }

        public Builder charge(int fullTicks) {
            this.chargeFullTicks = fullTicks;
            return this;
        }

        public Builder specialCooldown(int ticks) {
            this.specialCooldownTicks = ticks;
            return this;
        }

        public Builder block(float guard, int parryTicks, int counterTicks) {
            this.block = new Block(guard, parryTicks, counterTicks);
            return this;
        }

        public Builder durability(int value) {
            this.durability = value;
            return this;
        }

        /** Sets where in the progression the weapon is made, 1 to 5. */
        public Builder stage(int stage) {
            if (stage < 1 || stage > 5) {
                throw new IllegalArgumentException("stage must be 1..5, got " + stage);
            }
            this.stage = stage;
            return this;
        }

        /** Makes the weapon the class's legendary one. */
        public Builder legendary() {
            this.legendary = true;
            return this;
        }

        /** Makes the weapon a summoner's whip (see {@link WarriorWeaponSpec#summoner}). */
        public Builder summoner() {
            this.summoner = true;
            return this;
        }

        /** Makes the weapon a pair held in both hands. */
        public Builder paired() {
            this.paired = true;
            return this;
        }

        /**
         * Sets the timing of a move (and so gives the weapon that move).
         *
         * @param followUps ticks of further strikes of a flurry, after the impact, in order
         */
        public Builder move(WarriorMove move, int duration, int impact, int... followUps) {
            List<Integer> strikes = new ArrayList<>(followUps.length);
            for (int strike : followUps) {
                strikes.add(strike);
            }
            timings.put(move, new MoveTiming(duration, impact, strikes));
            return this;
        }

        public WarriorWeaponSpec build() {
            return new WarriorWeaponSpec(id, damage, attackSpeed, reach, knockback, critChance, critMultiplier,
                    weight, comboLength, comboResetTicks, chargeFullTicks, specialCooldownTicks, block, durability,
                    paired, stage, legendary, summoner, timings);
        }
    }
}
