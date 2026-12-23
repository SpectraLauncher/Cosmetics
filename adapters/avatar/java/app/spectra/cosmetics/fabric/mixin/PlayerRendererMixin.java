package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.CosmeticLayer;
import app.spectra.cosmetics.fabric.CosmeticFrame;
import app.spectra.cosmetics.fabric.FrameCarrier;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class PlayerRendererMixin extends LivingEntityRenderer<AbstractClientPlayer, AvatarRenderState, PlayerModel> {
    private PlayerRendererMixin() { super(null, null, 0); }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void spectraCosmetics$addLayer(CallbackInfo ci) { addLayer(new CosmeticLayer(this)); }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void spectraCosmetics$extract(@Coerce Object entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        // AvatarRenderer also renders mannequins; they must never inherit the previous player's cosmetics.
        CosmeticFrame frame = CosmeticFrame.EMPTY;
        if (entity instanceof AbstractClientPlayer player && state.distanceToCameraSq <= 64 * 64) {
            try { frame = CosmeticFrame.capture(player, partialTick, state.walkAnimationPos, state.walkAnimationSpeed); }
            catch (Throwable t) { app.spectra.cosmetics.fabric.Cosmetics.fail("extracting a render state", t); }
        }
        ((FrameCarrier) state).spectraCosmetics$frame(frame);
    }
}
