package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.CosmeticLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pets are drawn once the world's entities are, before their buffers are flushed. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void spectraCosmetics$pets(float partialTick, long time, boolean outline, Camera camera, GameRenderer renderer,
                                       LightTexture light, org.joml.Matrix4f frustum, org.joml.Matrix4f projection, CallbackInfo ci) {
        CosmeticLayer.drawPets(new PoseStack(), partialTick);
    }
}
