package com.example.bubblegun.client.ranger.logic;

/**
 * The view's zoom while aiming: a magnification turned into a field of view the way a lens does it (through the
 * tangent of half the angle), so 2x shows exactly half the width whatever the player's field of view setting.
 */
public final class ZoomMath {

    /** The narrowest and widest field of view ever returned, degrees. */
    public static final double MIN_FOV = 1.0;
    public static final double MAX_FOV = 170.0;

    private ZoomMath() {
    }

    /**
     * The field of view magnified {@code magnification} times, {@code amount} of the way (0 none, 1 all).
     *
     * @param fov           the field of view the game worked out, degrees
     * @param magnification how many times bigger things look at full zoom (1 or less: none)
     * @param amount        how far zoomed in, 0..1
     * @return the zoomed field of view, degrees, within {@link #MIN_FOV}..{@link #MAX_FOV}; the given one if
     *         anything is not a number
     */
    public static double zoomed(double fov, float magnification, float amount) {
        if (!Double.isFinite(fov) || !Float.isFinite(magnification) || !Float.isFinite(amount)) {
            return fov;
        }
        double share = Math.max(0.0, Math.min(1.0, amount));
        double power = 1.0 + (Math.max(1.0, magnification) - 1.0) * share;
        if (power <= 1.0) {
            return fov;
        }
        double half = Math.toRadians(Math.max(MIN_FOV, Math.min(MAX_FOV, fov))) / 2.0;
        double zoomed = Math.toDegrees(2.0 * Math.atan(Math.tan(half) / power));
        return Math.max(MIN_FOV, Math.min(MAX_FOV, zoomed));
    }

    /**
     * How much slower the mouse should turn the view at this magnification, so a flick moves the crosshair the
     * same distance on screen as without zoom: the inverse of the magnification (1 at none).
     */
    public static float sensitivity(float magnification, float amount) {
        if (!Float.isFinite(magnification) || !Float.isFinite(amount)) {
            return 1.0f;
        }
        float share = Math.max(0.0f, Math.min(1.0f, amount));
        float power = 1.0f + (Math.max(1.0f, magnification) - 1.0f) * share;
        return 1.0f / power;
    }
}
