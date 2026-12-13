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

    /**
     * The point of the placed thing's own space that ends up at {@code placed}: the inverse of {@link #apply}.
     * Anchors read out of a matrix stack (which carries everything beneath the drawing, such as the inverse camera
     * rotation of the game's hand pass) are brought back into the space the drawing placed things in with it.
     */
    public Vec3 inverseApply(Vec3 placed) {
        Rotation inverse = new Rotation(-rotation.x(), -rotation.y(), -rotation.z(), rotation.w());
        float factor = scale != 0.0f && Float.isFinite(scale) ? 1.0f / scale : 0.0f;
        return inverse.rotate(placed.subtract(translation)).scale(factor);
    }

    /** This placement applied after {@code inner}: a point is placed by {@code inner} first. */
    public Placement then(Placement inner) {
        return new Placement(apply(inner.translation()), rotation.then(inner.rotation()), scale * inner.scale());
    }
}
