package app.spectra.cosmetics.fabric;

public final class PlayerVisibility {
    private PlayerVisibility() {}
    public static boolean hidesHead(Object player) {
        if (Cosmetics.broken()) return false;
        for (Worn.Item item : Cosmetics.wornBy(player).items()) if (item.cosmetic().model().hidesHead()) return true;
        return false;
    }
    public static boolean hidesHead(CosmeticFrame frame) {
        for (CosmeticFrame.Item item : frame.items()) if (item.cosmetic().model().hidesHead()) return true;
        return false;
    }
}
