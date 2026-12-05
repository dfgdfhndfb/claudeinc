package com.example.bubblegun.summon;

import net.minecraft.util.math.MathHelper;

/**
 * Client-side timer of a creature's appearance: it swells from nothing to its full size with a springy overshoot.
 * Started by an entity status the server sends when the creature is summoned or spawns in the wild (never when
 * it is merely loaded with its chunk).
 */
public final class SpawnAnimation {

    /** Entity status sent to clients when the creature appears. */
    public static final byte SPAWN_STATUS = 62;
    /** Ticks the swelling lasts. */
    public static final int SPAWN_TICKS = 14;
    /** Size at the very start, so the body is never drawn at zero size. */
    private static final float START_SCALE = 0.05f;
    /** How far the swelling overshoots before it settles (the "back" easing constant). */
    private static final float OVERSHOOT = 1.70158f;

    private int ticks;

    /** Starts the swelling. */
    public void start() {
        ticks = SPAWN_TICKS;
    }

    /** Counts the swelling down; call every client tick. */
    public void tick() {
        if (ticks > 0) {
            ticks--;
        }
    }

    /** The size multiplier right now: from nearly 0 up past 1 and back, then 1 for good. */
    public float scale(float tickDelta) {
        if (ticks <= 0) {
            return 1.0f;
        }
        float progress = MathHelper.clamp(1.0f - (ticks - tickDelta) / SPAWN_TICKS, 0.0f, 1.0f);
        float back = progress - 1.0f;
        float eased = 1.0f + (OVERSHOOT + 1.0f) * back * back * back + OVERSHOOT * back * back;
        return Math.max(START_SCALE, eased);
    }
}
