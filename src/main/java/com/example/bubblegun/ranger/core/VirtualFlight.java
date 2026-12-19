package com.example.bubblegun.ranger.core;

/**
 * A special attack's projectile as the server flies it: no entity, just a point moving each tick, optionally
 * falling and turning towards a point at a limited rate (never jumping). The server tests each tick's segment
 * against the world; clients draw the same flight from where and how it started.
 */
public final class VirtualFlight {

    private SpecialGeometry.Point position;
    private SpecialGeometry.Point velocity;
    private final double gravity;
    private double travelled;

    /**
     * A flight.
     *
     * @param start    where it starts
     * @param velocity blocks a tick
     * @param gravity  blocks a tick squared it falls (0 for none)
     */
    public VirtualFlight(SpecialGeometry.Point start, SpecialGeometry.Point velocity, double gravity) {
        if (!start.finite() || !velocity.finite()) {
            throw new IllegalArgumentException("a flight needs a finite start and velocity");
        }
        this.position = start;
        this.velocity = velocity;
        this.gravity = Double.isFinite(gravity) ? Math.max(0.0, gravity) : 0.0;
    }

    /** Where it is. */
    public SpecialGeometry.Point position() {
        return position;
    }

    /** How fast and which way it moves, blocks a tick. */
    public SpecialGeometry.Point velocity() {
        return velocity;
    }

    /** How far it has flown, blocks. */
    public double travelled() {
        return travelled;
    }

    /**
     * Turns it towards a point by at most {@code maxRadians}, keeping its speed. A target behind it is turned to
     * as fast as allowed, never in one jump.
     */
    public void steer(SpecialGeometry.Point target, double maxRadians) {
        double speed = velocity.length();
        if (!(speed > 1.0e-9) || !(maxRadians > 0.0) || !target.finite()) {
            return;
        }
        SpecialGeometry.Point heading = velocity.scale(1.0 / speed);
        SpecialGeometry.Point wanted = target.subtract(position).normalized(heading);
        double cos = Math.max(-1.0, Math.min(1.0, heading.x() * wanted.x() + heading.y() * wanted.y()
                + heading.z() * wanted.z()));
        double angle = Math.acos(cos);
        if (angle <= maxRadians) {
            velocity = wanted.scale(speed);
            return;
        }
        // Turn the heading by maxRadians round the axis from it towards the target (any square axis if the
        // target is straight behind), by Rodrigues' rotation.
        SpecialGeometry.Point axis = cross(heading, wanted);
        if (axis.length() < 1.0e-9) {
            SpecialGeometry.Point side = Math.abs(heading.y()) < 0.9 ? new SpecialGeometry.Point(0.0, 1.0, 0.0)
                    : new SpecialGeometry.Point(1.0, 0.0, 0.0);
            axis = cross(heading, side);
        }
        axis = axis.normalized(new SpecialGeometry.Point(0.0, 1.0, 0.0));
        double cosTurn = Math.cos(maxRadians);
        double sinTurn = Math.sin(maxRadians);
        SpecialGeometry.Point turned = heading.scale(cosTurn).add(cross(axis, heading).scale(sinTurn));
        velocity = turned.normalized(heading).scale(speed);
    }

    private static SpecialGeometry.Point cross(SpecialGeometry.Point a, SpecialGeometry.Point b) {
        return new SpecialGeometry.Point(a.y() * b.z() - a.z() * b.y(), a.z() * b.x() - a.x() * b.z(),
                a.x() * b.y() - a.y() * b.x());
    }

    /** Moves it one tick; returns where it was before (the tick's segment runs from there to {@link #position}). */
    public SpecialGeometry.Point advance() {
        SpecialGeometry.Point from = position;
        velocity = velocity.add(new SpecialGeometry.Point(0.0, -gravity, 0.0));
        position = position.add(velocity);
        travelled += velocity.length();
        return from;
    }
}
