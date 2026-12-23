package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.CosmeticLayer;
import net.minecraft.client.render.CameraView;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pets are drawn once the world's entities are. */
@Mixin(WorldRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderEntities", at = @At("TAIL"))
    private void spectraCosmetics$pets(Entity camera, CameraView view, float partialTick, CallbackInfo ci) {
        CosmeticLayer.drawPets(partialTick);
    }
}
