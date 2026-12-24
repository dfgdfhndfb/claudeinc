package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ApocalypseTimeline;

/**
 * The camera's way through a Bubble Apocalypse cutscene, as shots that flow into each other:
 *
 * <ol>
 *   <li>over the caster's shoulder, pushing in slowly while they gather power;</li>
 *   <li>low on the ground towards the target, looking up at the meteor forming, to show how huge it is;</li>
 *   <li>off to the side of its path, tracking it as it falls;</li>
 *   <li>pulling back to a wide shot of the landing point just before it lands;</li>
 *   <li>orbiting the blast while the cascade flies out, then rising over the field of bursts;</li>
 *   <li>and back to the caster's own eyes.</li>
 * </ol>
 *
 * <p>Pure: it is worked out from the cast's numbers and the same {@link ApocalypseTimeline} the server runs, so it
 * matches the meteor and the blast on every client.
 *
 * @param eye      the caster's eyes when the cast began
 * @param target   where the meteor lands
 * @param start    where the meteor forms
 * @param timeline the cast's timings
 */
public record CutscenePath(Point eye, Point target, Point start, ApocalypseTimeline timeline) {

    /** How long the camera stays on the blast and the cascade after the landing, ticks. */
    public static final int AFTERMATH = 110;
    /** How long it takes to glide back to the caster's eyes, ticks. */
    public static final int RETURN = 24;

    /** Where the camera is and what it looks at. */
    public record Pose(Point position, Point lookAt) {

        /** The view's yaw, degrees, the game's way (0 looks south, +z; 90 west, -x). */
        public float yaw() {
            double dx = lookAt.x() - position.x();
            double dz = lookAt.z() - position.z();
            return (float) Math.toDegrees(Math.atan2(-dx, dz));
        }

        /** The view's pitch, degrees, the game's way (positive looks down). */
        public float pitch() {
            double dx = lookAt.x() - position.x();
            double dy = lookAt.y() - position.y();
            double dz = lookAt.z() - position.z();
            double flat = Math.sqrt(dx * dx + dz * dz);
            return (float) -Math.toDegrees(Math.atan2(dy, Math.max(1.0e-6, flat)));
        }
    }

    /** How long the whole cutscene runs, ticks, the glide back included. */
    public int length() {
        return timeline.impactTick() + AFTERMATH + RETURN;
    }

    /** How far the glide back to the caster's eyes has gone at {@code ticks}: 0 before it, 1 at the end. */
    public double returnShare(double ticks) {
        double begin = timeline.impactTick() + AFTERMATH;
        return smooth((ticks - begin) / RETURN);
    }

    /** The camera at {@code ticks} since the cast (the glide back is left to the caller, see {@link #returnShare}). */
    public Pose at(double ticks) {
        Point forward = forward();
        Point side = new Point(-forward.z(), 0.0, forward.x());
        Point up = new Point(0.0, 1.0, 0.0);
        int prepare = timeline.prepareTicks();
        int fall = timeline.fallTick();
        int impact = timeline.impactTick();
        int approach = timeline.approachTick();
        Pose shot;
        if (ticks < prepare) {
            double share = smooth(ticks / prepare);
            Point from = eye.add(forward.scale(-3.4)).add(up.scale(0.4)).add(side.scale(1.3));
            Point to = eye.add(forward.scale(-2.5)).add(up.scale(0.15)).add(side.scale(0.95));
            Point lookFrom = eye.add(forward.scale(2.0)).add(up.scale(-0.3));
            Point lookTo = target.add(up.scale(timeline.height() * 0.5));
            shot = new Pose(lerp(from, to, share), lerp(lookFrom, lookTo, share * share));
        } else if (ticks < fall) {
            double share = smooth((ticks - prepare) / (double) timeline.formTicks());
            Point from = eye.add(forward.scale(-2.5)).add(up.scale(0.15)).add(side.scale(0.95));
            Point to = under(side);
            // The view finds the forming meteor quickly, then the camera settles under it.
            double look = smooth(Math.min(1.0, (ticks - prepare) / (timeline.formTicks() * 0.4)));
            shot = new Pose(lerp(from, to, share), lerp(target.add(up.scale(timeline.height() * 0.5)), start,
                    look));
        } else if (ticks < approach) {
            double share = (ticks - fall) / Math.max(1.0, approach - fall);
            Point middle = lerp(eye, target, 0.45);
            Point from = under(side);
            Point to = middle.add(side.scale(16.0)).add(up.scale(4.0));
            Point meteor = timeline.meteorAt(start, target, ticks - fall);
            shot = new Pose(lerp(from, to, smooth(share)), meteor);
        } else if (ticks < impact) {
            double share = smooth((ticks - approach) / Math.max(1.0, impact - approach));
            Point middle = lerp(eye, target, 0.45);
            Point from = middle.add(side.scale(16.0)).add(up.scale(4.0));
            Point to = wide(forward, side);
            Point meteor = timeline.meteorAt(start, target, ticks - fall);
            shot = new Pose(lerp(from, to, share), lerp(meteor, target.add(up.scale(2.0)), share));
        } else {
            double since = ticks - impact;
            double share = Math.min(1.0, since / AFTERMATH);
            Point wide = wide(forward, side);
            double startRadius = Math.hypot(wide.x() - target.x(), wide.z() - target.z());
            double angle = Math.atan2(wide.z() - target.z(), wide.x() - target.x()) + share * 1.1;
            double radius = startRadius + 6.0 * smooth(share);
            double height = (wide.y() - target.y()) + 11.0 * smooth(Math.max(0.0, share - 0.4) / 0.6);
            Point orbit = new Point(target.x() + Math.cos(angle) * radius, target.y() + height,
                    target.z() + Math.sin(angle) * radius);
            shot = new Pose(orbit, target.add(up.scale(2.0 + share)));
        }
        return shot;
    }

    /** Low on the ground between the caster and the target, off to one side: the meteor looms overhead. */
    private Point under(Point side) {
        return lerp(eye, target, 0.5).add(side.scale(6.0)).add(new Point(0.0, -0.4, 0.0));
    }

    /** The wide shot of the landing point the camera pulls back to. */
    private Point wide(Point forward, Point side) {
        return target.add(forward.scale(-22.0)).add(side.scale(11.0)).add(new Point(0.0, 7.0, 0.0));
    }

    /** The horizontal way from the caster to the target. */
    public Point forward() {
        Point flat = new Point(target.x() - eye.x(), 0.0, target.z() - eye.z());
        return flat.normalized(new Point(0.0, 0.0, 1.0));
    }

    /** Blends two poses: {@code share} 0 is the first, 1 the second. */
    public static Pose blend(Pose from, Pose to, double share) {
        double t = Math.max(0.0, Math.min(1.0, share));
        return new Pose(lerp(from.position(), to.position(), t), lerp(from.lookAt(), to.lookAt(), t));
    }

    private static Point lerp(Point from, Point to, double share) {
        return new Point(from.x() + (to.x() - from.x()) * share, from.y() + (to.y() - from.y()) * share,
                from.z() + (to.z() - from.z()) * share);
    }

    private static double smooth(double share) {
        double clamped = Math.max(0.0, Math.min(1.0, share));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
