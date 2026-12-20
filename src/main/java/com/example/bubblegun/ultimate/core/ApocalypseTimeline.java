package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;

/**
 * When the parts of a Bubble Apocalypse happen and where its meteor is at every moment. The server and every client
 * work the meteor out with the same numbers, so the cutscene's camera, the falling meteor and the blast line up
 * without the meteor's position being sent each tick.
 *
 * <p>Ticks count from the cast. The caster gathers power for {@link #prepareTicks}, the meteor forms high above the
 * target for {@link #formTicks} and falls for {@link #fallTicks}, ever faster, landing at {@link #impactTick()}.
 *
 * @param prepareTicks how long the caster gathers power, ticks (at least 1)
 * @param formTicks    how long the meteor takes to form, ticks (at least 1)
 * @param fallTicks    how long it falls, ticks (at least 1)
 * @param height       how high above the target it forms, blocks
 * @param radius       its radius, blocks
 */
public record ApocalypseTimeline(int prepareTicks, int formTicks, int fallTicks, double height, double radius) {

    /** How long before landing the ground starts to glow and the first pressure waves run out, ticks. */
    public static final int APPROACH_LEAD = 16;
    /** The meteor comes in at a slant: it forms this share of its height off to the side, away from the caster. */
    public static final double SLANT = 0.32;
    /** At the moment of impact its centre is this share of its radius above the ground (it squashes on landing). */
    public static final double LANDING_LIFT = 0.35;
    /**
     * How fast it is still speeding up as it lands, against its average speed (the fall curve's end slope; above
     * 2 it never slows down).
     */
    private static final double END_SLOPE = 2.4;

    /** A timeline with every value kept sensible. */
    public ApocalypseTimeline {
        prepareTicks = Math.max(1, prepareTicks);
        formTicks = Math.max(1, formTicks);
        fallTicks = Math.max(1, fallTicks);
        height = Double.isFinite(height) ? Math.max(8.0, height) : 45.0;
        radius = Double.isFinite(radius) ? Math.max(1.0, radius) : 8.0;
    }

    /** The tick the meteor starts to form. */
    public int formTick() {
        return prepareTicks;
    }

    /** The tick it starts to fall. */
    public int fallTick() {
        return prepareTicks + formTicks;
    }

    /** The tick the ground starts to react to it. */
    public int approachTick() {
        return Math.max(fallTick(), impactTick() - APPROACH_LEAD);
    }

    /** The tick it lands. */
    public int impactTick() {
        return prepareTicks + formTicks + fallTicks;
    }

    /**
     * Where the meteor forms.
     *
     * @param target the point it will land on
     * @param awayX  the horizontal direction away from the caster (need not be normalised; zero means straight up)
     * @param awayZ  the horizontal direction away from the caster
     */
    public Point start(Point target, double awayX, double awayZ) {
        double length = Math.sqrt(awayX * awayX + awayZ * awayZ);
        double sideX = length > 1.0e-6 ? awayX / length : 0.0;
        double sideZ = length > 1.0e-6 ? awayZ / length : 0.0;
        return new Point(target.x() + sideX * height * SLANT, target.y() + height, target.z() + sideZ * height * SLANT);
    }

    /** Where its centre ends up as it lands. */
    public Point landing(Point target) {
        return new Point(target.x(), target.y() + radius * LANDING_LIFT, target.z());
    }

    /**
     * How far along its fall it is at {@code ticks} since it started falling (fractions of a tick allowed): 0 at
     * the start, 1 on landing, speeding up all the way.
     */
    public double fallShare(double ticks) {
        double share = Math.max(0.0, Math.min(1.0, ticks / fallTicks));
        // s(u) = u^2 (a + b u) with s(1) = 1 and s'(1) = END_SLOPE, s'(0) = 0: still from rest, faster and faster.
        double b = END_SLOPE - 2.0;
        double a = 1.0 - b;
        return share * share * (a + b * share);
    }

    /** Where the meteor's centre is {@code ticks} after it started falling. */
    public Point meteorAt(Point start, Point target, double ticks) {
        Point end = landing(target);
        double share = fallShare(ticks);
        return new Point(start.x() + (end.x() - start.x()) * share, start.y() + (end.y() - start.y()) * share,
                start.z() + (end.z() - start.z()) * share);
    }

    /** How far the meteor has formed {@code ticks} after it started to (0 to 1, eased). */
    public double formShare(double ticks) {
        double share = Math.max(0.0, Math.min(1.0, ticks / formTicks));
        return share * share * (3.0 - 2.0 * share);
    }
}
