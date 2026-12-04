package com.example.bubblegun.preview;

/**
 * A 4x4 affine transform that composes like Minecraft's matrix stack: every operation is applied in the current
 * local space (post-multiplied), so a chain of translate/rotate calls reads the same as the game code it mirrors.
 */
final class Mat4 {

    /** Row-major elements. */
    private final double[] m = new double[16];

    private Mat4() {
    }

    /** The identity transform. */
    static Mat4 identity() {
        Mat4 result = new Mat4();
        result.m[0] = 1.0;
        result.m[5] = 1.0;
        result.m[10] = 1.0;
        result.m[15] = 1.0;
        return result;
    }

    /** An independent copy. */
    Mat4 copy() {
        Mat4 result = new Mat4();
        System.arraycopy(m, 0, result.m, 0, 16);
        return result;
    }

    /** Moves the local origin. */
    Mat4 translate(double x, double y, double z) {
        return multiply(new double[] {1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z, 0, 0, 0, 1});
    }

    /** Scales the local axes. */
    Mat4 scale(double x, double y, double z) {
        return multiply(new double[] {x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1});
    }

    /** Rotates around the local x axis, radians. */
    Mat4 rotateX(double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        return multiply(new double[] {1, 0, 0, 0, 0, c, -s, 0, 0, s, c, 0, 0, 0, 0, 1});
    }

    /** Rotates around the local y axis, radians. */
    Mat4 rotateY(double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        return multiply(new double[] {c, 0, s, 0, 0, 1, 0, 0, -s, 0, c, 0, 0, 0, 0, 1});
    }

    /** Rotates around the local z axis, radians. */
    Mat4 rotateZ(double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        return multiply(new double[] {c, -s, 0, 0, s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1});
    }

    /** Transforms a point. */
    double[] apply(double x, double y, double z) {
        return new double[] {
                m[0] * x + m[1] * y + m[2] * z + m[3],
                m[4] * x + m[5] * y + m[6] * z + m[7],
                m[8] * x + m[9] * y + m[10] * z + m[11],
        };
    }

    private Mat4 multiply(double[] other) {
        double[] result = new double[16];
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 4; column++) {
                double sum = 0.0;
                for (int k = 0; k < 4; k++) {
                    sum += m[row * 4 + k] * other[k * 4 + column];
                }
                result[row * 4 + column] = sum;
            }
        }
        System.arraycopy(result, 0, m, 0, 16);
        return this;
    }
}
