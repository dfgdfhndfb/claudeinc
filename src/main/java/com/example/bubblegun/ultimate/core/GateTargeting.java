package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;

import java.util.List;

/**
 * Whom Gate of a Thousand Bubbles' shots go after, and how far they may go: the server lists the foes within the
 * seek range of the target point (best first: those after the caster, then monsters, each nearest first), marks
 * which ones a portal can see, and these rules pick. Shots never aim at a foe out of sight (they bombard the area
 * instead), never leave the allowed region (they fade), and a shot whose foe is gone takes another or fades.
 */
public final class GateTargeting {

    /** A shot may stray this much farther from the area's centre than where it started, blocks. */
    public static final double BOUNDS_SLACK = 4.0;
    /** Aim leads a moving foe by this share of the way it will move while the shot flies (not perfectly). */
    public static final double LEAD_SHARE = 0.6;
    /** Aim never leads by more than this many ticks of the foe's movement. */
    public static final double MAX_LEAD_TICKS = 20.0;

    private GateTargeting() {
    }

    /**
     * A foe the cast could shoot at.
     *
     * @param id       its entity id
     * @param distance how far it is from the area's centre, blocks
     * @param visible  whether the portal (or shot) choosing can see it
     * @param assigned how many shots of the current pattern went after it already
     */
    public record Candidate(int id, double distance, boolean visible, int assigned) {
    }

    /**
     * Picks a foe for one shot.
     *
     * @param candidates the foes, best first
     * @param preferred  the pattern's chosen foe (single target, spiral), or −1
     * @param spread     whether the pattern spreads its shots (barrage, rain, judgment): the visible foe with the
     *                   fewest shots so far, the nearest to the centre among equals
     * @return the index of the foe in {@code candidates}, or −1 if no foe is in sight
     */
    public static int pick(List<Candidate> candidates, int preferred, boolean spread) {
        int best = -1;
        for (int index = 0; index < candidates.size(); index++) {
            Candidate candidate = candidates.get(index);
            if (!candidate.visible()) {
                continue;
            }
            if (!spread) {
                if (candidate.id() == preferred) {
                    return index;
                }
                if (best < 0) {
                    best = index;
                }
                continue;
            }
            if (best < 0 || better(candidate, candidates.get(best))) {
                best = index;
            }
        }
        return best;
    }

    private static boolean better(Candidate candidate, Candidate current) {
        if (candidate.assigned() != current.assigned()) {
            return candidate.assigned() < current.assigned();
        }
        return candidate.distance() < current.distance();
    }

    /**
     * The foe a single-target pattern goes after: the one it already has, while it is still a candidate; else the
     * best one in sight; else the best one at all; −1 if there are none.
     */
    public static int primary(List<Candidate> candidates, int current) {
        int fallback = -1;
        for (Candidate candidate : candidates) {
            if (candidate.id() == current && current >= 0) {
                return current;
            }
        }
        for (Candidate candidate : candidates) {
            if (candidate.visible()) {
                return candidate.id();
            }
            if (fallback < 0) {
                fallback = candidate.id();
            }
        }
        return fallback;
    }

    /**
     * Whether a shot has left the region it may fly in: farther from the area's centre than the seek range, and
     * farther than it started (plus {@link #BOUNDS_SLACK}) — shots from the caster's portals may start outside the
     * seek range, but they never fly away from the area.
     *
     * @param fromCentre      how far the shot is from the area's centre now, blocks
     * @param startFromCentre how far it was when it was loosed, blocks
     * @param seekRange       the cast's seek range, blocks
     */
    public static boolean outOfBounds(double fromCentre, double startFromCentre, double seekRange) {
        if (!Double.isFinite(fromCentre)) {
            return true;
        }
        return fromCentre > Math.max(seekRange, startFromCentre + BOUNDS_SLACK);
    }

    /**
     * The velocity that carries a shot from one point to another at about {@code speed}, lifted against its
     * gravity so it still arrives (ranger projectiles take their gravity each tick before they move).
     *
     * @param gravity  blocks per tick squared (0: a straight line)
     * @param maxTicks the longest it may fly, ticks; a longer flight is aimed as if it took this long
     * @return the velocity, blocks per tick; zero if the points coincide or the speed is not positive
     */
    public static Point launchVelocity(Point from, Point to, double speed, double gravity, int maxTicks) {
        Point delta = to.subtract(from);
        double distance = delta.length();
        if (!(speed > 0.0) || !(distance > 1.0e-9) || !Double.isFinite(distance)) {
            return Point.ZERO;
        }
        double ticks = Math.max(1.0, Math.min(Math.max(1, maxTicks), distance / speed));
        Point straight = delta.scale(1.0 / ticks);
        double lift = gravity > 0.0 && Double.isFinite(gravity) ? gravity * (ticks + 1.0) * 0.5 : 0.0;
        return straight.add(new Point(0.0, lift, 0.0));
    }

    /**
     * Where to aim at a moving foe: ahead of it by part of the way it will move while the shot flies to it, so a
     * running foe can still be missed.
     *
     * @param at       the foe's middle
     * @param velocity its velocity, blocks per tick
     * @param distance how far the shot has to fly, blocks
     * @param speed    the shot's speed, blocks per tick
     */
    public static Point lead(Point at, Point velocity, double distance, double speed) {
        if (!(speed > 0.0) || !Double.isFinite(distance) || !velocity.finite()) {
            return at;
        }
        double ticks = Math.min(MAX_LEAD_TICKS, Math.max(0.0, distance) / speed);
        return at.add(velocity.scale(ticks * LEAD_SHARE));
    }
}
