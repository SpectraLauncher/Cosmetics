package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.CosmeticFrame;
import app.spectra.cosmetics.fabric.FrameCarrier;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PlayerRenderState.class)
public abstract class PlayerRenderStateMixin implements FrameCarrier {
    @Unique private CosmeticFrame spectraCosmetics$frame = CosmeticFrame.EMPTY;
    public CosmeticFrame spectraCosmetics$frame() { return spectraCosmetics$frame; }
    public void spectraCosmetics$frame(CosmeticFrame frame) { spectraCosmetics$frame = frame; }
}
