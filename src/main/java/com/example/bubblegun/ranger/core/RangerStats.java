package com.example.bubblegun.ranger.core;

/**
 * A player's ranger attributes at one moment (read from the {@code bubblegun:ranged_*} attributes on the server,
 * and from the same synced attributes on the client for prediction). Every value is cleaned on the way in: a
 * missing or broken value (NaN, infinite) falls back to the neutral one, the rest are clamped to sane ranges, so the
 * code using them never divides by zero.
 *
 * @param rangedDamage      multiplier of all ranger damage
 * @param critChance        chance 0..1 of a critical hit
 * @param velocity          multiplier of projectile speed
 * @param reloadSpeed       multiplier of reload speed (2: reloads take half as long)
 * @param drawSpeed         multiplier of draw and charge speed
 * @param accuracy          divides the spread
 * @param penetration       extra creatures every projectile passes through
 * @param ammoEfficiency    chance 0..0.9 that a shot spends no ammunition
 * @param specialAmmoDamage multiplier of the damage of shots fired with special charges
 * @param chargedShotDamage multiplier of the damage of drawn and charged shots
 */
public record RangerStats(float rangedDamage, float critChance, float velocity, float reloadSpeed, float drawSpeed,
                          float accuracy, int penetration, float ammoEfficiency, float specialAmmoDamage,
                          float chargedShotDamage) {

    /** Base critical chance of every player. */
    public static final float BASE_CRIT_CHANCE = 0.04f;
    /** Highest chance a shot spends no ammunition. */
    public static final float MAX_AMMO_EFFICIENCY = 0.9f;

    /** A player with no bonuses. */
    public static final RangerStats DEFAULT = new RangerStats(1.0f, BASE_CRIT_CHANCE, 1.0f, 1.0f, 1.0f, 1.0f, 0, 0.0f,
            1.0f, 1.0f);

    public RangerStats {
        rangedDamage = clean(rangedDamage, 1.0f, 0.0f, 10.0f);
        critChance = clean(critChance, BASE_CRIT_CHANCE, 0.0f, 1.0f);
        velocity = clean(velocity, 1.0f, 0.25f, 4.0f);
        reloadSpeed = clean(reloadSpeed, 1.0f, 0.1f, 5.0f);
        drawSpeed = clean(drawSpeed, 1.0f, 0.1f, 5.0f);
        accuracy = clean(accuracy, 1.0f, 0.1f, 10.0f);
        penetration = Math.max(0, Math.min(20, penetration));
        ammoEfficiency = clean(ammoEfficiency, 0.0f, 0.0f, MAX_AMMO_EFFICIENCY);
        specialAmmoDamage = clean(specialAmmoDamage, 1.0f, 0.0f, 10.0f);
        chargedShotDamage = clean(chargedShotDamage, 1.0f, 0.0f, 10.0f);
    }

    private static float clean(float value, float fallback, float min, float max) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    /** Ticks a reload of {@code baseTicks} takes with this reload speed (at least one). */
    public int reloadTicks(int baseTicks) {
        return Math.max(1, Math.round(Math.max(0, baseTicks) / reloadSpeed));
    }
}
