package app.spectra.cosmetics.core;

/** Just enough of a 3x4 affine matrix, so the core needs no math library (old games ship none). */
final class Mat4 {
    /** Row major: 3 rows of 4. */
    final float[] m = new float[12];

    Mat4 identity() {
        for (int i = 0; i < 12; i++) m[i] = i % 5 == 0 ? 1 : 0;
        return this;
    }

    Mat4 set(Mat4 o) {
        System.arraycopy(o.m, 0, m, 0, 12);
        return this;
    }

    Mat4 translate(float x, float y, float z) {
        for (int r = 0; r < 12; r += 4) m[r + 3] += m[r] * x + m[r + 1] * y + m[r + 2] * z;
        return this;
    }

    Mat4 scale(float x, float y, float z) {
        for (int r = 0; r < 12; r += 4) {
            m[r] *= x;
            m[r + 1] *= y;
            m[r + 2] *= z;
        }
        return this;
    }

    /** Radians, applied the way the game does: z, then y, then x. */
    Mat4 rotateZYX(float x, float y, float z) {
        if (z != 0) rotate(0, 1, z);
        if (y != 0) rotate(2, 0, y);
        if (x != 0) rotate(1, 2, x);
        return this;
    }

    private void rotate(int a, int b, float angle) {
        float s = (float) Math.sin(angle), c = (float) Math.cos(angle);
        for (int r = 0; r < 12; r += 4) {
            float p = m[r + a], q = m[r + b];
            m[r + a] = p * c + q * s;
            m[r + b] = q * c - p * s;
        }
    }

    float x(float x, float y, float z) {
        return m[0] * x + m[1] * y + m[2] * z + m[3];
    }

    float y(float x, float y, float z) {
        return m[4] * x + m[5] * y + m[6] * z + m[7];
    }

    float z(float x, float y, float z) {
        return m[8] * x + m[9] * y + m[10] * z + m[11];
    }
}
