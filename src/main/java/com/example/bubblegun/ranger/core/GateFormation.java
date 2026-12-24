package com.example.bubblegun.ranger.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Where Gate of Bubbles opens its portals, in what order, what each one looses and at what: one formation per
 * {@link GateMode}. Steady for its seed, so the server's volley and every client's picture of it agree.
 */
public final class GateFormation {

    /** Ticks between two portals opening (Judgment opens them all at once). */
    public static final int OPEN_GAP = 2;
    /** Ticks between the last portal opening and the first shot. */
    public static final int HOLD = 8;

    /**
     * One portal.
     *
     * @param centre    where it opens
     * @param facing    the way it fires
     * @param aim       the point its projectile flies at
     * @param form      what it looses
     * @param openTick  ticks from the attack's start when it opens
     * @param fireTick  ticks from the attack's start when it fires
     */
    public record Portal(SpecialGeometry.Point centre, SpecialGeometry.Point facing, SpecialGeometry.Point aim,
                         GateForm form, int openTick, int fireTick) {
    }

    private GateFormation() {
    }

    /** How many portals a mode opens. */
    public static int count(GateMode mode) {
        return switch (mode) {
            case SINGLE, BARRAGE -> 8;
            case SPIRAL -> 10;
            case RAIN -> 12;
            case JUDGMENT -> 16;
        };
    }

    /**
     * The portals of a volley.
     *
     * @param mode   how it fires
     * @param eye    the shooter's eyes
     * @param yaw    their view, degrees
     * @param pitch  their view, degrees
     * @param target what they aimed at (a creature or the point their view met)
     * @param seed   the attack's seed
     */
    public static List<Portal> plan(GateMode mode, SpecialGeometry.Point eye, float yaw, float pitch,
                                    SpecialGeometry.Point target, long seed) {
        SpecialGeometry.Frame frame = SpecialGeometry.Frame.of(yaw, pitch);
        int count = count(mode);
        List<Portal> portals = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            SpecialGeometry.Point centre = centre(mode, frame, eye, target, index, count, seed);
            SpecialGeometry.Point aim = aim(mode, target, index, seed);
            SpecialGeometry.Point facing = aim.subtract(centre).normalized(frame.forward());
            int open = mode == GateMode.JUDGMENT ? 0 : index * OPEN_GAP;
            int lastOpen = mode == GateMode.JUDGMENT ? 0 : (count - 1) * OPEN_GAP;
            int fire = lastOpen + HOLD + fireOrder(mode, index, count) * gap(mode);
            GateForm form = GateForm.byIndex((int) Math.floor(SpecialGeometry.noise(seed, 1000 + index)
                    * GateForm.count()));
            portals.add(new Portal(centre, facing, aim, form, open, fire));
        }
        return portals;
    }

    /** The tick of the volley's last shot. */
    public static int lastShot(List<Portal> portals) {
        int last = 0;
        for (Portal portal : portals) {
            last = Math.max(last, portal.fireTick());
        }
        return last;
    }

    private static SpecialGeometry.Point centre(GateMode mode, SpecialGeometry.Frame frame,
                                                SpecialGeometry.Point eye, SpecialGeometry.Point target, int index,
                                                int count, long seed) {
        return switch (mode) {
            case SINGLE, BARRAGE -> {
                // A fan of portals arching behind the shoulders, from the right over the head to the left.
                double angle = Math.PI * (0.08 + 0.84 * index / Math.max(1, count - 1));
                yield frame.at(eye, -1.4, Math.cos(angle) * 2.6, Math.sin(angle) * 2.0 + 0.4);
            }
            case SPIRAL -> {
                double angle = index * Math.toRadians(137.5);
                double radius = 0.9 + 0.32 * index;
                yield frame.at(eye, -1.2 - 0.05 * index, Math.cos(angle) * radius, Math.sin(angle) * radius + 0.6);
            }
            case RAIN -> {
                SpecialGeometry.Point spot = SpecialGeometry.inDisc(target, 4.5, seed, index);
                yield new SpecialGeometry.Point(spot.x(), target.y() + 11.0 + SpecialGeometry.noise(seed, 50 + index)
                        * 2.0, spot.z());
            }
            case JUDGMENT -> {
                // Two rings behind the shooter: eight close, eight wide and higher.
                boolean outer = index >= count / 2;
                int place = outer ? index - count / 2 : index;
                int ring = Math.max(1, count / 2);
                double angle = Math.PI * 2.0 * place / ring + (outer ? Math.PI / ring : 0.0);
                double radius = outer ? 3.4 : 2.1;
                yield frame.at(eye, outer ? -2.2 : -1.3, Math.cos(angle) * radius,
                        Math.sin(angle) * radius * 0.8 + (outer ? 1.2 : 0.6));
            }
        };
    }

    private static SpecialGeometry.Point aim(GateMode mode, SpecialGeometry.Point target, int index, long seed) {
        return switch (mode) {
            case SINGLE -> target;
            case BARRAGE -> SpecialGeometry.inDisc(target, 5.0, seed, 100 + index);
            case SPIRAL -> SpecialGeometry.inDisc(target, 1.2, seed, 200 + index);
            case RAIN -> SpecialGeometry.inDisc(target, 4.0, seed, 300 + index);
            case JUDGMENT -> SpecialGeometry.inDisc(target, 2.5, seed, 400 + index);
        };
    }

    /** The place of a portal in the firing order. */
    private static int fireOrder(GateMode mode, int index, int count) {
        return switch (mode) {
            case JUDGMENT -> 0;
            case RAIN -> (index * 5) % count;
            default -> index;
        };
    }

    /** Ticks between shots. */
    private static int gap(GateMode mode) {
        return switch (mode) {
            case SINGLE -> 3;
            case BARRAGE, SPIRAL, RAIN -> 2;
            case JUDGMENT -> 0;
        };
    }
}
