package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.CosmeticLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pets are submitted with the world's entities. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void spectraCosmetics$pets(PoseStack stack, @Coerce Object state, net.minecraft.client.renderer.SubmitNodeCollector queue, CallbackInfo ci) {
        CosmeticLayer.drawPets(stack, queue);
    }
}
