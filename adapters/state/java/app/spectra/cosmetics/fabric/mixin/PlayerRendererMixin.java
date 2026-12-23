package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.CosmeticLayer;
import app.spectra.cosmetics.fabric.CosmeticFrame;
import app.spectra.cosmetics.fabric.FrameCarrier;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin extends LivingEntityRenderer<AbstractClientPlayer, PlayerRenderState, PlayerModel> {
    private PlayerRendererMixin() { super(null, null, 0); }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void spectraCosmetics$addLayer(CallbackInfo ci) { addLayer(new CosmeticLayer(this)); }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;F)V", at = @At("TAIL"))
    private void spectraCosmetics$extract(@Coerce Object entity, PlayerRenderState state, float partialTick, CallbackInfo ci) {
        // AvatarRenderer also renders mannequins; they must never inherit the previous player's cosmetics.
        CosmeticFrame frame = CosmeticFrame.EMPTY;
        if (entity instanceof AbstractClientPlayer player && state.distanceToCameraSq <= 64 * 64) {
            try { frame = CosmeticFrame.capture(player, partialTick, state.walkAnimationPos, state.walkAnimationSpeed); }
            catch (Throwable t) { app.spectra.cosmetics.fabric.Cosmetics.fail("extracting a render state", t); }
        }
        ((FrameCarrier) state).spectraCosmetics$frame(frame);
    }
}
