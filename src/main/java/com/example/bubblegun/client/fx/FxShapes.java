package com.example.bubblegun.client.fx;

/**
 * Random points and directions for emitters. Every method writes into arrays the caller owns, so emitting allocates
 * nothing.
 */
final class FxShapes {

    private static final float TURN = (float) (Math.PI * 2.0);

    private FxShapes() {
    }

    /** A random direction, evenly over the sphere, into {@code out[0..2]}. */
    static void randomUnit(FxRandom random, float[] out) {
        float z = random.signed();
        float around = random.next() * TURN;
        float ring = (float) Math.sqrt(Math.max(0.0f, 1.0f - z * z));
        out[0] = (float) Math.cos(around) * ring;
        out[1] = z;
        out[2] = (float) Math.sin(around) * ring;
    }

    /**
     * Two unit vectors at right angles to {@code axis} (unit length) and to each other, into {@code u} and
     * {@code v}.
     */
    static void basis(float[] axis, float[] u, float[] v) {
        float hx = Math.abs(axis[1]) < 0.99f ? 0.0f : 1.0f;
        float hy = Math.abs(axis[1]) < 0.99f ? 1.0f : 0.0f;
        // u = helper x axis
        float ux = hy * axis[2];
        float uy = -hx * axis[2];
        float uz = hx * axis[1] - hy * axis[0];
        float length = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        u[0] = ux / length;
        u[1] = uy / length;
        u[2] = uz / length;
        v[0] = axis[1] * u[2] - axis[2] * u[1];
        v[1] = axis[2] * u[0] - axis[0] * u[2];
        v[2] = axis[0] * u[1] - axis[1] * u[0];
    }

    /**
     * A random direction within {@code halfAngle} radians of {@code axis} (unit length), evenly over that cap, into
     * {@code out}. {@code u} and {@code v} are scratch space.
     */
    static void cone(float[] axis, float halfAngle, FxRandom random, float[] u, float[] v, float[] out) {
        if (halfAngle <= 0.0f) {
            System.arraycopy(axis, 0, out, 0, 3);
            return;
        }
        basis(axis, u, v);
        float cosine = 1.0f - random.next() * (1.0f - (float) Math.cos(Math.min(halfAngle, Math.PI)));
        float sine = (float) Math.sqrt(Math.max(0.0f, 1.0f - cosine * cosine));
        float around = random.next() * TURN;
        float cu = (float) Math.cos(around) * sine;
        float cv = (float) Math.sin(around) * sine;
        for (int index = 0; index < 3; index++) {
            out[index] = u[index] * cu + v[index] * cv + axis[index] * cosine;
        }
    }

    /**
     * A random point of a creature-sized box's surface, centred on 0 ({@code halfWidth} each way across,
     * {@code height} tall), into {@code offset}, and the way out of the box there into {@code outward}. Faces are
     * picked by their area, so points are even over the surface.
     */
    static void boxSurface(float halfWidth, float height, FxRandom random, float[] offset, float[] outward) {
        float halfHeight = height * 0.5f;
        float sideArea = 4.0f * (2.0f * halfWidth) * height;
        float capArea = 2.0f * (2.0f * halfWidth) * (2.0f * halfWidth);
        float total = sideArea + capArea;
        offset[0] = random.signed() * halfWidth;
        offset[1] = random.signed() * halfHeight;
        offset[2] = random.signed() * halfWidth;
        outward[0] = 0.0f;
        outward[1] = 0.0f;
        outward[2] = 0.0f;
        float pick = total > 0.0f ? random.next() * total : 0.0f;
        if (pick < capArea) {
            float sign = pick < capArea * 0.5f ? 1.0f : -1.0f;
            offset[1] = halfHeight * sign;
            outward[1] = sign;
        } else {
            float side = (pick - capArea) / Math.max(sideArea, 1.0e-6f);
            int face = Math.min(3, (int) (side * 4.0f));
            int axis = face < 2 ? 0 : 2;
            float sign = face % 2 == 0 ? 1.0f : -1.0f;
            offset[axis] = halfWidth * sign;
            outward[axis] = sign;
        }
    }
}
