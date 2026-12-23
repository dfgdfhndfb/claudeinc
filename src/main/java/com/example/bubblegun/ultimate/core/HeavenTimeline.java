package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;

/**
 * When the parts of a Heaven's Drop happen, and where its divine meteor is at every moment. The server and every
 * client work it out from the same numbers: the cast's {@link UltimateStage#CAST} stage carries a = dome ticks,
 * b = align ticks, c = waves, d = wave ticks, e = divine form ticks; the fall's length comes with
 * {@link UltimateStage#HEAVEN_DIVINE_FALL} (seconds).
 *
 * <p>Ticks count from the cast. The dome rises over the area for {@link #domeTicks}, its lights align into meteor
 * cores for {@link #alignTicks}, then {@link #waves} waves of meteors start {@link #waveTicks} apart (each wave's
 * meteors come in a plan payload: where, when and how big each one is). After the last wave the dome gathers into
 * the divine meteor for {@link #formTicks}, which falls for {@link #fallTicks}, ever faster, and lands at
 * {@link #divineImpactTick()}.
 *
 * @param domeTicks  how long the dome takes to appear, ticks (at least 1)
 * @param alignTicks how long the alignment lasts, ticks (at least 1)
 * @param waves      how many waves of meteors (at least 1)
 * @param waveTicks  ticks from one wave's start to the next one's (at least 1)
 * @param formTicks  how long the divine meteor takes to form, ticks (at least 1)
 * @param fallTicks  how long it falls, ticks (at least 1)
 */
public record HeavenTimeline(int domeTicks, int alignTicks, int waves, int waveTicks, int formTicks, int fallTicks) {

    /** The divine meteor's radius, as a share of its blast's radius. */
    public static final double DIVINE_METEOR_SHARE = 0.55;
    /** At the moment it lands the divine meteor's centre is this share of its radius above the ground. */
    public static final double LANDING_LIFT = 0.35;
    /** How fast it is still speeding up as it lands, against its average speed (above 2: it never slows). */
    private static final double END_SLOPE = 2.4;

    /** A timeline with every value kept sensible. */
    public HeavenTimeline {
        domeTicks = Math.max(1, domeTicks);
        alignTicks = Math.max(1, alignTicks);
        waves = Math.max(1, waves);
        waveTicks = Math.max(1, waveTicks);
        formTicks = Math.max(1, formTicks);
        fallTicks = Math.max(1, fallTicks);
    }

    /** The tick the alignment starts (the dome is up). */
    public int alignTick() {
        return domeTicks;
    }

    /** The tick a wave starts (its {@link UltimateStage#HEAVEN_WAVE} stage and plan); waves count from 0. */
    public int waveTick(int wave) {
        return domeTicks + alignTicks + Math.max(0, Math.min(waves - 1, wave)) * waveTicks;
    }

    /** The tick after the last wave's window: the divine meteor starts to form. */
    public int divineFormTick() {
        return domeTicks + alignTicks + waves * waveTicks;
    }

    /** The tick the divine meteor starts to fall. */
    public int divineFallTick() {
        return divineFormTick() + formTicks;
    }

    /** The tick it lands. */
    public int divineImpactTick() {
        return divineFallTick() + fallTicks;
    }

    /** Which wave a tick falls in (0 to waves − 1), or −1 outside the waves. */
    public int waveAt(int tick) {
        int first = domeTicks + alignTicks;
        if (tick < first || tick >= divineFormTick()) {
            return -1;
        }
        return (tick - first) / waveTicks;
    }

    /** How far the dome has risen at a (fractional) tick: 0 to 1, eased. */
    public double domeShare(double tick) {
        return ease(tick / domeTicks);
    }

    /** How far the alignment has come at a (fractional) tick: 0 to 1, linear. */
    public double alignShare(double tick) {
        return clamp((tick - alignTick()) / alignTicks);
    }

    /** How far the divine meteor has formed at a (fractional) tick: 0 to 1, eased. */
    public double formShare(double tick) {
        return ease((tick - divineFormTick()) / formTicks);
    }

    /**
     * How far along its fall the divine meteor is at a (fractional) tick: 0 at the start, 1 on landing, speeding
     * up all the way.
     */
    public double fallShare(double tick) {
        double share = clamp((tick - divineFallTick()) / fallTicks);
        // s(u) = u^2 (a + b u) with s(1) = 1, s'(1) = END_SLOPE and s'(0) = 0: still from rest, faster and faster.
        double b = END_SLOPE - 2.0;
        double a = 1.0 - b;
        return share * share * (a + b * share);
    }

    /** The divine meteor's radius for a blast of {@code blastRadius} blocks. */
    public static double divineRadius(double blastRadius) {
        return Math.max(1.0, blastRadius * DIVINE_METEOR_SHARE);
    }

    /** The dome's centre over an area's centre on the ground. */
    public static Point domeCentre(Point ground, double domeHeight) {
        return ground.add(new Point(0.0, domeHeight, 0.0));
    }

    /**
     * Where the divine meteor's centre is at a (fractional) tick: at the dome's centre while it forms, then falling
     * straight down onto the ground point, its centre ending {@link #LANDING_LIFT} of its radius above it.
     *
     * @param ground     the area's centre on the ground
     * @param domeHeight how high the dome's centre is over it, blocks
     * @param radius     the meteor's radius, blocks
     */
    public Point divineAt(Point ground, double domeHeight, double radius, double tick) {
        Point start = domeCentre(ground, domeHeight);
        Point end = ground.add(new Point(0.0, radius * LANDING_LIFT, 0.0));
        double share = fallShare(tick);
        return start.add(end.subtract(start).scale(share));
    }

    private static double clamp(double share) {
        return Double.isFinite(share) ? Math.max(0.0, Math.min(1.0, share)) : 0.0;
    }

    private static double ease(double share) {
        double clamped = clamp(share);
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
