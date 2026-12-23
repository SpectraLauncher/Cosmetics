package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.CosmeticLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pets are drawn once the world's entities are, before their buffers are flushed. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderEntities", at = @At("TAIL"))
    private void spectraCosmetics$pets(PoseStack stack, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, net.minecraft.client.Camera camera,
                                       net.minecraft.client.DeltaTracker delta, java.util.List<net.minecraft.world.entity.Entity> entities, CallbackInfo ci) {
        CosmeticLayer.drawPets(stack, buffers, delta.getGameTimeDeltaPartialTick(false));
    }
}
