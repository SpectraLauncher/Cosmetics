package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.CosmeticLayer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin extends LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private PlayerRendererMixin() {
        super(null, null, 0);
    }

    @Inject(method = "<init>(Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;Z)V", at = @At("TAIL"))
    private void spectraCosmetics$addLayer(EntityRenderDispatcher context, boolean slim, CallbackInfo ci) {
        addLayer(new CosmeticLayer(this));
    }
    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void spectraCosmetics$visibility(AbstractClientPlayer player, CallbackInfo ci) {
        if (app.spectra.cosmetics.fabric.PlayerVisibility.hidesHead(player)) {
            getModel().head.visible = false;
            getModel().hat.visible = false;
        }
    }
}
