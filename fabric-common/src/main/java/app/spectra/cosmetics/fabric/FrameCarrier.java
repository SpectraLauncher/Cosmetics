package app.spectra.cosmetics.fabric;

/** Implemented on the game's render state, rather than keeping a global current player. */
public interface FrameCarrier {
    CosmeticFrame spectraCosmetics$frame();
    void spectraCosmetics$frame(CosmeticFrame frame);
}
