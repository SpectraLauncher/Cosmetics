package app.spectra.cosmetics.fabric;

/** Pets walk the world, so they are drawn with it: in first person too, and when their owner is off screen. */
public final class Pets {
    private Pets() {}

    public interface Drawer {
        /**
         * Draw it like a mob standing at x, y, z (blocks) facing yaw 180: translate there,
         * scale by (-15/16, -15/16, 15/16), then translate by (0, -1.501, 0). Its bones are
         * already turned the way it faces.
         */
        void draw(Worn.Item pet, double x, double y, double z) throws Exception;
    }

    /** No further than this from the camera, as for any small mob. */
    private static final double RANGE = 64;

    public static void draw(Object game, double cameraX, double cameraY, double cameraZ, float partialTick, Drawer drawer) {
        if (Cosmetics.broken()) return;
        try {
            for (Object player : Platform.players(game)) {
                if (Platform.invisible(player) || Platform.spectator(player)) continue;
                for (Worn.Item pet : Cosmetics.wornBy(player).pets()) {
                    if (!pet.placed()) continue;
                    double[] at = pet.pose(player, partialTick);
                    double dx = at[0] - cameraX, dy = at[1] - cameraY, dz = at[2] - cameraZ;
                    if (dx * dx + dy * dy + dz * dz > RANGE * RANGE) continue;
                    drawer.draw(pet, at[0], at[1], at[2]);
                }
            }
        } catch (Throwable t) {
            Cosmetics.fail("drawing pets", t);
        }
    }
}
