package com.example.bubblegun.summon;

/**
 * Client-side timers of a creature's attack and special animations, started by entity status bytes the server
 * sends. Shared by battle minions and the wild bubble creatures.
 */
public final class ActionAnimations {

    /** Entity status sent to clients when the creature attacks, to start its attack animation. */
    public static final byte ATTACK_STATUS = 60;
    /** Entity status sent to clients when the creature uses its special ability. */
    public static final byte SPECIAL_STATUS = 61;
    /** Ticks the attack and special animations last. */
    public static final int ACTION_ANIMATION_TICKS = 12;
    /** Ticks a death takes before the body is removed (vanilla). */
    private static final float DEATH_TICKS = 20.0f;
    /** Ticks a hurt flinch lasts (vanilla hurt time). */
    private static final float HURT_TICKS = 10.0f;

    private int attackTicks;
    private int specialTicks;

    /** Counts the running animations down; call every client tick. */
    public void tick() {
        if (attackTicks > 0) {
            attackTicks--;
        }
        if (specialTicks > 0) {
            specialTicks--;
        }
    }

    /**
     * Starts the animation an entity status asks for.
     *
     * @return whether the status was one of these animations
     */
    public boolean handleStatus(byte status) {
        if (status == ATTACK_STATUS) {
            attackTicks = ACTION_ANIMATION_TICKS;
            return true;
        }
        if (status == SPECIAL_STATUS) {
            specialTicks = ACTION_ANIMATION_TICKS;
            return true;
        }
        return false;
    }

    /** Attack animation left, 1 down to 0. */
    public float attack(float tickDelta) {
        return Math.max(0.0f, attackTicks - tickDelta) / ACTION_ANIMATION_TICKS;
    }

    /** Special animation left, 1 down to 0. */
    public float special(float tickDelta) {
        return Math.max(0.0f, specialTicks - tickDelta) / ACTION_ANIMATION_TICKS;
    }

    /** Death progress from a vanilla death time, 0 alive up to 1. */
    public static float death(boolean dead, int deathTime, float tickDelta) {
        return dead ? Math.min(1.0f, (deathTime + tickDelta) / DEATH_TICKS) : 0.0f;
    }

    /** Hurt flinch from a vanilla hurt time, 1 at the hit down to 0. */
    public static float hurt(int hurtTime, float tickDelta) {
        return Math.max(0.0f, hurtTime - tickDelta) / HURT_TICKS;
    }
}
