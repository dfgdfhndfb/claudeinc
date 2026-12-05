package com.example.bubblegun.client.warrior;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.Vec3d;

/**
 * A chain as a row of points joined by links of a set length, both ends pinned (to the hand and to the blade),
 * moved by Verlet integration: each point keeps its momentum and falls, then the links pull the points back to
 * their lengths. The chain sags, swings, trails behind a fast blade and bunches up when the blade comes back.
 * Time steps are in seconds; positions are in world blocks.
 */
@Environment(EnvType.CLIENT)
public final class ChainRope {

    private static final double GRAVITY = 14.0;
    private static final double DAMPING = 0.985;
    private static final int ITERATIONS = 12;
    private static final double MAX_STEP = 1.0 / 30.0;
    private static final double MIN_LINK = 0.12;
    /** The chain is this much longer than the straight distance, so it sags a little when stretched. */
    private static final double SLACK = 1.04;

    private final Vec3d[] points;
    private final Vec3d[] previous;
    private double linkLength;

    /** A chain of {@code links} links lying straight from {@code from} to {@code to}. */
    public ChainRope(int links, Vec3d from, Vec3d to) {
        if (links < 1) {
            throw new IllegalArgumentException("a chain needs a link, got " + links);
        }
        points = new Vec3d[links + 1];
        previous = new Vec3d[links + 1];
        for (int i = 0; i <= links; i++) {
            points[i] = from.lerp(to, i / (double) links);
            previous[i] = points[i];
        }
        linkLength = Math.max(MIN_LINK, from.distanceTo(to) * SLACK / links);
    }

    /**
     * Moves the chain on by {@code seconds} with its ends at {@code from} and {@code to}. The links never get
     * shorter than needed to reach (a chain pays out), but they take up the slack only slowly, so a chain whose
     * blade comes back hangs loose for a moment.
     */
    public void step(double seconds, Vec3d from, Vec3d to) {
        int links = points.length - 1;
        double needed = Math.max(MIN_LINK, from.distanceTo(to) * SLACK / links);
        linkLength = needed > linkLength ? needed : linkLength + (needed - linkLength) * 0.15;
        double remaining = Math.min(seconds, 0.1);
        while (remaining > 1.0e-6) {
            double dt = Math.min(MAX_STEP, remaining);
            integrate(dt);
            pin(from, to);
            for (int i = 0; i < ITERATIONS; i++) {
                constrain();
                pin(from, to);
            }
            remaining -= dt;
        }
    }

    private void integrate(double dt) {
        for (int i = 1; i < points.length - 1; i++) {
            Vec3d current = points[i];
            Vec3d velocity = current.subtract(previous[i]).multiply(DAMPING);
            previous[i] = current;
            points[i] = current.add(velocity).add(0.0, -GRAVITY * dt * dt, 0.0);
        }
    }

    private void pin(Vec3d from, Vec3d to) {
        points[0] = from;
        previous[0] = from;
        points[points.length - 1] = to;
        previous[points.length - 1] = to;
    }

    /** Pulls every pair of neighbours back towards one link length apart. */
    private void constrain() {
        for (int i = 0; i < points.length - 1; i++) {
            Vec3d a = points[i];
            Vec3d b = points[i + 1];
            Vec3d between = b.subtract(a);
            double distance = between.length();
            if (distance < 1.0e-9) {
                continue;
            }
            Vec3d correction = between.multiply((distance - linkLength) / distance * 0.5);
            points[i] = a.add(correction);
            points[i + 1] = b.subtract(correction);
        }
    }

    /** The joints, from the hand to the blade (do not change them). */
    public Vec3d[] points() {
        return points;
    }
}
