package com.example.bubblegun.ultimate.core;

/**
 * How many cascade bubbles one cast may still make, so a cascade can never multiply without end: every bubble a
 * burst wants to throw is taken from this budget, and once it runs out bursts throw none. Separate budgets keep the
 * flying bubbles (game entities) and the final swarm (drawn only, with puddles where it lands) apart.
 */
public final class CascadeBudget {

    private final int limit;
    private int used;

    /**
     * A budget.
     *
     * @param limit the most bubbles; less than 0 counts as 0
     */
    public CascadeBudget(int limit) {
        this.limit = Math.max(0, limit);
    }

    /**
     * Takes up to {@code wanted} bubbles from the budget.
     *
     * @return how many were granted, 0 to {@code wanted}
     */
    public int take(int wanted) {
        if (wanted <= 0) {
            return 0;
        }
        int granted = Math.min(wanted, limit - used);
        used += granted;
        return granted;
    }

    /** How many have been taken. */
    public int used() {
        return used;
    }

    /** How many are left. */
    public int left() {
        return limit - used;
    }
}
