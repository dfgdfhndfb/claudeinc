package com.example.bubblegun.client.ultimate.logic;

/**
 * The five phases every expansion ultimate's look goes through, as cast ticks: it appears (the caster calls it), it
 * forms (the gate, the portals, the dome, the hands take shape), it is active (the wave rolls, the patterns fire,
 * the meteors fall, the hands grasp), it strikes (the crash, the judgment, the divine impact, the crush) and it
 * fades. Built from the ability's own timeline ({@code OceanTimeline}, {@code ThousandGatePlan},
 * {@code HeavenTimeline}, {@code HandsTimeline}); a phase the server moves (the wave breaking early on an obstacle)
 * is set again with {@link #withImpact}.
 *
 * @param form   the tick it starts to form
 * @param active the tick it becomes active
 * @param impact the tick it strikes
 * @param fade   the tick it starts to fade
 * @param end    the tick it has faded
 */
public record PhaseClock(int form, int active, int impact, int fade, int end) {

    /** The phases of an expansion ultimate's look. */
    public enum Phase {
        /** The caster calls it. */
        APPEAR,
        /** It takes shape. */
        FORM,
        /** It acts. */
        ACTIVE,
        /** It strikes. */
        IMPACT,
        /** It fades. */
        FADE
    }

    /** A clock with its ticks in order (each phase starts no earlier than the one before). */
    public PhaseClock {
        form = Math.max(0, form);
        active = Math.max(form, active);
        impact = Math.max(active, impact);
        fade = Math.max(impact, fade);
        end = Math.max(fade + 1, end);
    }

    /** This clock with the strike moved to {@code tick} (and what follows it moved with it). */
    public PhaseClock withImpact(int tick) {
        int moved = Math.max(active, tick);
        int shift = moved - impact;
        return new PhaseClock(form, active, moved, fade + shift, end + shift);
    }

    /** This clock with the fade starting at {@code tick} (and its end moved with it). */
    public PhaseClock withFade(int tick) {
        int moved = Math.max(impact, tick);
        return new PhaseClock(form, active, impact, moved, end + (moved - fade));
    }

    /** The phase at a (fractional) cast tick. */
    public Phase at(double tick) {
        if (!(tick >= form)) {
            return Phase.APPEAR;
        }
        if (tick < active) {
            return Phase.FORM;
        }
        if (tick < impact) {
            return Phase.ACTIVE;
        }
        if (tick < fade) {
            return Phase.IMPACT;
        }
        return Phase.FADE;
    }

    /** Whether a tick is at or past the start of a phase. */
    public boolean reached(Phase phase, double tick) {
        return Double.isFinite(tick) && tick >= start(phase);
    }

    /** The tick a phase starts. */
    public int start(Phase phase) {
        return switch (phase) {
            case APPEAR -> 0;
            case FORM -> form;
            case ACTIVE -> active;
            case IMPACT -> impact;
            case FADE -> fade;
        };
    }

    /** The tick a phase ends (the next one's start; the fade ends at {@link #end}). */
    public int finish(Phase phase) {
        return switch (phase) {
            case APPEAR -> form;
            case FORM -> active;
            case ACTIVE -> impact;
            case IMPACT -> fade;
            case FADE -> end;
        };
    }

    /** How far through a phase a tick is: 0 before it, 1 after it, linear in between. */
    public double share(Phase phase, double tick) {
        if (!Double.isFinite(tick)) {
            return 0.0;
        }
        int start = start(phase);
        int length = finish(phase) - start;
        if (length <= 0) {
            return tick >= start ? 1.0 : 0.0;
        }
        return Math.max(0.0, Math.min(1.0, (tick - start) / length));
    }

    /** How much of the look is left at a tick: 1 until the fade, falling smoothly to 0 at {@link #end}. */
    public double presence(double tick) {
        double share = share(Phase.FADE, tick);
        double left = 1.0 - share;
        return left * left * (3.0 - 2.0 * left);
    }
}
