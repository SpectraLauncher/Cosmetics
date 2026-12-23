package app.spectra.cosmetics.fabric.mixin;
import app.spectra.cosmetics.fabric.CosmeticLayer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerRendererMixin extends LivingEntityRenderer<AbstractClientPlayerEntity> {
    private PlayerRendererMixin() { super(null, null, 0); }
    @Inject(method = "<init>(Lnet/minecraft/client/render/entity/EntityRenderDispatcher;Z)V", at = @At("TAIL"))
    private void spectraCosmetics$addLayer(EntityRenderDispatcher dispatcher, boolean slim, CallbackInfo ci) {
        addFeature(new CosmeticLayer((PlayerEntityRenderer) (Object) this));
    }
    @Inject(method = "setModelPose", at = @At("TAIL"))
    private void spectraCosmetics$visibility(AbstractClientPlayerEntity player, CallbackInfo ci) {
        if (app.spectra.cosmetics.fabric.PlayerVisibility.hidesHead(player)) {
            PlayerEntityRenderer renderer = (PlayerEntityRenderer) (Object) this;
            renderer.getModel().head.visible = false;
            renderer.getModel().hat.visible = false;
        }
    }
}
