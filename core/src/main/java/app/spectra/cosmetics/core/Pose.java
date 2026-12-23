package app.spectra.cosmetics.core;

/** How the game posed the wearer this frame: pivot (pixels) and rotation (radians) of every part. */
public final class Pose {
    private final float[] values = new float[Part.values().length * 6];

    public Pose() {
        for (Part p : Part.values()) set(p, p.x, p.y, p.z, 0, 0, 0);
    }

    public void set(Part part, float x, float y, float z, float xRot, float yRot, float zRot) {
        int i = part.ordinal() * 6;
        values[i] = x;
        values[i + 1] = y;
        values[i + 2] = z;
        values[i + 3] = xRot;
        values[i + 4] = yRot;
        values[i + 5] = zRot;
    }

    float get(Part part, int index) {
        return values[part.ordinal() * 6 + index];
    }
}
