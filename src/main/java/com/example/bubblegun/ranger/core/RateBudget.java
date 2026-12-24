package com.example.bubblegun.ranger.core;

/**
 * At most {@code perWindow} things per window of {@code windowTicks} ticks (critters a player makes per second).
 * The window starts with the first thing taken after the last one ended. Not thread-safe.
 */
public final class RateBudget {

    private final int perWindow;
    private final int windowTicks;
    private long windowStart = Long.MIN_VALUE;
    private int taken;

    /**
     * @param perWindow   how many per window (at least 0)
     * @param windowTicks how long a window lasts, ticks (at least 1)
     */
    public RateBudget(int perWindow, int windowTicks) {
        this.perWindow = Math.max(0, perWindow);
        this.windowTicks = Math.max(1, windowTicks);
    }

    /**
     * Takes one at {@code now} if the window allows it.
     *
     * @return whether it was allowed
     */
    public boolean tryTake(long now) {
        if (windowStart == Long.MIN_VALUE || now - windowStart >= windowTicks || now < windowStart) {
            windowStart = now;
            taken = 0;
        }
        if (taken >= perWindow) {
            return false;
        }
        taken++;
        return true;
    }

    /** Whether the window that holds {@code now} is over (the budget can be forgotten). */
    public boolean idle(long now) {
        return windowStart == Long.MIN_VALUE || now - windowStart >= windowTicks;
    }
}
