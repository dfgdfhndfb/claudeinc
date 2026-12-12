package com.example.bubblegun.client.geo;

/**
 * A bone drawn as a perfect sphere (a soap bubble) instead of its cubes: a camera-facing disc shaded as a sphere,
 * with a thin shimmering film and liquid swirling inside. In Blockbench the bone's cubes give its size: the
 * sphere's radius is the furthest their faces reach from the bone's pivot along any axis.
 *
 * @param radius the sphere's radius, model pixels
 * @param tint   the liquid's colour and how dense it is (alpha), 0xAARRGGBB
 * @param film   the film's thickness, nanometres (picks its colours; 250..600 looks like soap)
 */
public record GeoSphere(float radius, int tint, float film) {

    /** @throws IllegalArgumentException if the radius or film is not a number above 0 */
    public GeoSphere {
        if (!(radius > 0.0f) || !Float.isFinite(radius)) {
            throw new IllegalArgumentException("a sphere needs a radius above 0, not " + radius);
        }
        if (!(film > 0.0f) || !Float.isFinite(film)) {
            throw new IllegalArgumentException("a sphere's film needs a thickness above 0, not " + film);
        }
    }
}
