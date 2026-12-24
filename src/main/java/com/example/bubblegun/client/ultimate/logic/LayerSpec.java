package com.example.bubblegun.client.ultimate.logic;

/**
 * The tunable numbers of one layer of an expansion ultimate's look (the Ocean Gate's membrane, a portal's rings, a
 * meteor's trail): each ability keeps a table of these next to its shapes, so its look is tuned in one place.
 *
 * @param seconds   how long the layer lives or one of its cycles lasts, seconds
 * @param scale     its size against the ability's own measure (the wave's height, a portal's radius), 1 as designed
 * @param speed     how fast it turns or travels: radians per second for turning, blocks per second for travel
 * @param alpha     how opaque it is at full intensity, 0..1 (layers stay see-through: the brief forbids opaque
 *                  masses)
 * @param intensity how bright its glowing parts are (bloom strength)
 * @param color     its main colour, ARGB
 * @param radius    its reach against the ability's own measure, 1 as designed
 * @param childRate how many child pieces (drops, bubbles, sparks) it carries per block of its length or per second
 */
public record LayerSpec(float seconds, float scale, float speed, float alpha, float intensity, int color,
                        float radius, float childRate) {

    /** The most opaque any layer may be: the expansion's looks are built of see-through layers. */
    public static final float MAX_ALPHA = 0.9f;

    /** A layer with its numbers kept in range. */
    public LayerSpec {
        seconds = positive(seconds, 1.0f);
        scale = positive(scale, 1.0f);
        speed = Float.isFinite(speed) ? speed : 0.0f;
        alpha = Float.isFinite(alpha) ? Math.max(0.0f, Math.min(MAX_ALPHA, alpha)) : 0.5f;
        intensity = Float.isFinite(intensity) ? Math.max(0.0f, intensity) : 1.0f;
        radius = positive(radius, 1.0f);
        childRate = Float.isFinite(childRate) ? Math.max(0.0f, childRate) : 0.0f;
    }

    /** Its colour at {@code share} of its alpha (and the detail's brightness). */
    public int color(ExpansionDetail detail, float share) {
        return Colors.alpha(color, detail.alpha(alpha * share));
    }

    /** Another colour at this layer's alpha times {@code share} (and the detail's brightness). */
    public int tint(int argb, ExpansionDetail detail, float share) {
        return Colors.alpha(argb, detail.alpha(alpha * share));
    }

    /** How many children {@code length} of it carries (blocks or seconds), thinned by the detail. */
    public int children(double length, ExpansionDetail detail) {
        if (!(length > 0.0) || !Double.isFinite(length)) {
            return 0;
        }
        return detail.count((int) Math.ceil(length * childRate), 1);
    }

    private static float positive(float value, float fallback) {
        return Float.isFinite(value) && value > 0.0f ? value : fallback;
    }
}
