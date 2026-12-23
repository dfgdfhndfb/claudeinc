package com.example.bubblegun.ranger.core;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * The way the Leviathan Tide's sea dragon has come, and where its body lies along it: only its head is an entity,
 * and every body segment is worked out from the head's recorded path, so the body follows the head's turns. The
 * server records the positions it moves the head to; clients record the positions they draw it at; both get the
 * same body from {@link #segments}. Pure maths, bounded ({@link #MAX_POINTS}).
 */
public final class LeviathanPath {

    /** How many body segments the dragon has behind its head. */
    public static final int SEGMENTS = 14;
    /** Distance between two segments at size 1, blocks. */
    public static final double SPACING = 0.9;
    /** Positions closer than this to the last recorded one are not recorded, blocks. */
    public static final double MIN_STEP = 0.02;
    /** The most positions kept: enough for the longest body at the largest size and the smallest step. */
    public static final int MAX_POINTS = 512;
    /** The largest share of its direction the dragon may turn in one tick when it steers, degrees. */
    public static final double MAX_TURN_DEGREES = 12.0;

    private final Deque<Point> points = new ArrayDeque<>();
    private double length;

    /** Records where the head is now; ignored if it has not moved, or is not finite. */
    public void record(@Nullable Point head) {
        if (head == null || !head.finite()) {
            return;
        }
        Point last = points.peekLast();
        if (last != null) {
            double step = last.distanceTo(head);
            if (step < MIN_STEP) {
                return;
            }
            length += step;
        }
        points.addLast(head);
        while (points.size() > MAX_POINTS) {
            Point dropped = points.pollFirst();
            Point next = points.peekFirst();
            if (dropped != null && next != null) {
                length -= dropped.distanceTo(next);
            }
        }
    }

    /** Forgets the path (the dragon left the client's sight, say). */
    public void clear() {
        points.clear();
        length = 0.0;
    }

    /** How many positions are recorded. */
    public int size() {
        return points.size();
    }

    /** The path's length, blocks. */
    public double length() {
        return Math.max(0.0, length);
    }

    /** Where the head was last recorded, or null if nothing was. */
    @Nullable
    public Point head() {
        return points.peekLast();
    }

    /**
     * Where the body's segments lie: {@code count} points along the path behind the head, {@code spacing} blocks
     * apart along it (the first one {@code spacing} behind the head). Where the path is shorter than the body, the
     * remaining segments gather at its oldest point, where the dragon formed.
     *
     * @return the segments, nearest the head first; empty if nothing was recorded
     */
    public List<Point> segments(int count, double spacing) {
        List<Point> segments = new ArrayList<>(Math.max(0, count));
        if (points.isEmpty() || count <= 0) {
            return segments;
        }
        double gap = Double.isFinite(spacing) && spacing > 0.0 ? spacing : SPACING;
        Iterator<Point> backwards = points.descendingIterator();
        Point newer = backwards.next();
        Point older = backwards.hasNext() ? backwards.next() : null;
        double wanted = gap;
        double walked = 0.0;
        while (segments.size() < count) {
            if (older == null) {
                segments.add(newer);
                continue;
            }
            double piece = newer.distanceTo(older);
            if (walked + piece >= wanted) {
                double share = piece > 1.0e-9 ? (wanted - walked) / piece : 0.0;
                segments.add(newer.add(older.subtract(newer).scale(share)));
                wanted += gap;
                continue;
            }
            walked += piece;
            newer = older;
            older = backwards.hasNext() ? backwards.next() : null;
        }
        return segments;
    }

    /**
     * A direction turned towards another by at most {@code maxDegrees}, keeping its length: how the dragon steers
     * after the shooter's aim, never sharply.
     */
    public static Point steer(Point velocity, Point wanted, double maxDegrees) {
        double speed = velocity.length();
        if (!(speed > 1.0e-9) || !(wanted.length() > 1.0e-9) || !velocity.finite() || !wanted.finite()) {
            return velocity;
        }
        Point direction = velocity.scale(1.0 / speed);
        Point target = wanted.normalized(direction);
        double cos = Math.max(-1.0, Math.min(1.0, dot(direction, target)));
        double angle = Math.acos(cos);
        double max = Math.toRadians(Math.max(0.0, Math.min(MAX_TURN_DEGREES, maxDegrees)));
        if (angle <= max) {
            return target.scale(speed);
        }
        Point across = target.subtract(direction.scale(cos));
        if (!(across.length() > 1.0e-9)) {
            return velocity;
        }
        Point turned = direction.scale(Math.cos(max)).add(across.normalized(direction).scale(Math.sin(max)));
        return turned.scale(speed);
    }

    /**
     * Whether a point lies in a cone: within {@code reach} of its apex along its axis and within
     * {@code halfAngleDegrees} of the axis (the dragon's breath).
     */
    public static boolean inCone(Point apex, Point axis, double reach, double halfAngleDegrees, Point point) {
        Point to = point.subtract(apex);
        double distance = to.length();
        if (distance < 1.0e-9) {
            return true;
        }
        Point direction = axis.normalized(null);
        if (direction == null || distance > reach) {
            return false;
        }
        double cos = dot(direction, to.scale(1.0 / distance));
        return cos >= Math.cos(Math.toRadians(Math.max(0.0, Math.min(89.0, halfAngleDegrees))));
    }

    private static double dot(Point a, Point b) {
        return a.x() * b.x() + a.y() * b.y() + a.z() * b.z();
    }
}
