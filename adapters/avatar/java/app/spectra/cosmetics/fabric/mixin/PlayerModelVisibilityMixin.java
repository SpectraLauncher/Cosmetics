package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.FrameCarrier;
import app.spectra.cosmetics.fabric.PlayerVisibility;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerModelVisibilityMixin {
    @Unique private boolean spectraCosmetics$hidden;
    @Unique private boolean spectraCosmetics$previousHead;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void spectraCosmetics$visibility(AvatarRenderState state, CallbackInfo ci) {
        if (PlayerVisibility.hidesHead(((FrameCarrier) state).spectraCosmetics$frame())) {
            PlayerModel model = (PlayerModel) (Object) this;
            spectraCosmetics$previousHead = model.head.visible;
            spectraCosmetics$hidden = true;
            model.head.visible = false;
        }
    }
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("HEAD"))
    private void spectraCosmetics$restoreHead(CallbackInfo ci) {
        if (spectraCosmetics$hidden) {
            ((PlayerModel) (Object) this).head.visible = spectraCosmetics$previousHead;
            spectraCosmetics$hidden = false;
        }
    }
}
