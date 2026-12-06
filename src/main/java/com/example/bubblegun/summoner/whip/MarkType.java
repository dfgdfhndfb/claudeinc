package com.example.bubblegun.summoner.whip;

/**
 * The marks a summoner's whip (or artefact) leaves on a creature it strikes, Terraria whip-tag style but with a
 * character of its own for every weapon. While a creature wears its owner's mark, that owner's minions hit it
 * harder or faster, and some marks do more on every minion hit (see {@link MinionMarks}). A mark lasts a while,
 * is refreshed by a new strike and stacks only up to its own limit.
 *
 * <p>Each mark has its icon in {@code textures/effect/marks.png} (16 x 16 pixel icons in a row, in the order of
 * this enum), drawn above the marked creature.
 *
 * @param durationTicks    how long a mark lasts after the last strike that refreshed it
 * @param maxStacks        how many times it stacks (1: it only refreshes)
 * @param flatBonus        damage every minion hit adds per stack
 * @param damageBonus      share of a minion hit's damage it adds per stack
 * @param attackSpeedBonus share by which minions attack it faster per stack
 * @param critChance       chance a minion hit on it is critical (x{@link MinionMarks#CRIT_MULTIPLIER})
 * @param color            the mark's colour (0xRRGGBB), for its icon and its light
 */
public enum MarkType {
    /** Bubble Tamer: minions hit the marked creature a little harder. */
    BUBBLE(120, 1, 3.0f, 0.0f, 0.0f, 0.0f, 0x6ED8FF),
    /** Serpent Lash: a poisonous soap burn; minions hit poisoned creatures harder. Builds up with a series. */
    SERPENT(140, 3, 1.5f, 0.05f, 0.0f, 0.0f, 0x2FC9A4),
    /** Jellyfish Tendril: a shocking sting; minions attack the stung creature faster. */
    JELLY(120, 1, 2.0f, 0.0f, 0.25f, 0.0f, 0x9C7CFF),
    /** Rainbow Catastrophe: a shifting rainbow; stacks with a series of hits. */
    RAINBOW(160, 5, 1.5f, 0.03f, 0.03f, 0.02f, 0xFF7AD9),
    /** Abyssal Chainwhip: an anchor of the deep; minions' blows weigh more. */
    ABYSSAL(160, 3, 0.0f, 0.08f, 0.0f, 0.0f, 0xA060E8),
    /** Dragonheart Whip: Dragon's Mark; minion hits set it burning, five stacks burst into flame. */
    DRAGON(160, 5, 2.0f, 0.02f, 0.0f, 0.0f, 0xFF6A2A),
    /** Celestial Ribbon: a celestial seal; minions attack it faster. */
    CELESTIAL(160, 1, 4.0f, 0.0f, 0.2f, 0.05f, 0xA8E4FF),
    /** Bubble Hydra: one stack for each different head that bit it. */
    HYDRA(140, 3, 1.0f, 0.1f, 0.0f, 0.0f, 0x46EBA0),
    /** World Eater Tendril: minions dig in, the more so the more health it has. */
    WORLD_EATER(180, 1, 2.0f, 0.05f, 0.0f, 0.0f, 0x2EC4C4),
    /** Divine Soapwhip: a cleansing mark; minion hits on it may be critical. */
    DIVINE(160, 1, 6.0f, 0.0f, 0.1f, 0.15f, 0xFFE7A0),
    /** Chrono Lash: time slows round it; minions attack it faster per stack. */
    CHRONO(160, 5, 1.0f, 0.0f, 0.08f, 0.0f, 0xF0C060),
    /** Bubble Sovereign: the royal seal; every minion hits it far harder. */
    SOVEREIGN(200, 1, 8.0f, 0.2f, 0.15f, 0.1f, 0xFFD45A),
    /** Marionette Strings: the creature the strings point the minions at. */
    PUPPET(200, 1, 3.0f, 0.05f, 0.1f, 0.0f, 0xFF9AC8);

    private final int durationTicks;
    private final int maxStacks;
    private final float flatBonus;
    private final float damageBonus;
    private final float attackSpeedBonus;
    private final float critChance;
    private final int color;

    MarkType(int durationTicks, int maxStacks, float flatBonus, float damageBonus, float attackSpeedBonus,
             float critChance, int color) {
        this.durationTicks = durationTicks;
        this.maxStacks = maxStacks;
        this.flatBonus = flatBonus;
        this.damageBonus = damageBonus;
        this.attackSpeedBonus = attackSpeedBonus;
        this.critChance = critChance;
        this.color = color;
    }

    /** How long the mark lasts after the strike that refreshed it, ticks. */
    public int durationTicks() {
        return durationTicks;
    }

    /** The most stacks it has. */
    public int maxStacks() {
        return maxStacks;
    }

    /** Damage every minion hit adds per stack. */
    public float flatBonus() {
        return flatBonus;
    }

    /** Share of a minion hit's damage added per stack. */
    public float damageBonus() {
        return damageBonus;
    }

    /** Share by which minions attack faster per stack. */
    public float attackSpeedBonus() {
        return attackSpeedBonus;
    }

    /** Chance (per mark, not per stack) that a minion hit is critical. */
    public float critChance() {
        return critChance;
    }

    /** The mark's colour (0xRRGGBB). */
    public int color() {
        return color;
    }

    /** The mark of an ordinal sent over the network, or {@code null} if it is out of range. */
    public static MarkType byOrdinal(int ordinal) {
        MarkType[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
