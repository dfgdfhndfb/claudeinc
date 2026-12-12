package com.example.bubblegun.client.ranger.logic;

/**
 * Where something is drawn: a point {@code p} of its own space is drawn at {@code translation + rotation(scale * p)}.
 * The renderer applies it to its matrices as translate, rotate, scale.
 *
 * @param translation where its origin goes
 * @param rotation    how it is turned about its origin
 * @param scale       how much bigger it is drawn (above 0)
 */
public record Placement(Vec3 translation, Rotation rotation, float scale) {

    /** Drawn where it is, as it is. */
    public static final Placement IDENTITY = new Placement(Vec3.ZERO, Rotation.IDENTITY, 1.0f);

    /** Where a point of the placed thing's own space ends up. */
    public Vec3 apply(Vec3 point) {
        return translation.add(rotation.rotate(point.scale(scale)));
    }
}
