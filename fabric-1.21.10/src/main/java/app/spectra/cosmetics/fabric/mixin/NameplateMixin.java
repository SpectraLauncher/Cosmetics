package app.spectra.cosmetics.fabric.mixin;
import app.spectra.cosmetics.fabric.Nameplate;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(EntityRenderer.class)
public abstract class NameplateMixin {
    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void spectraCosmetics$badge(Entity player, CallbackInfoReturnable<Component> result) {
        result.setReturnValue((Component) Nameplate.decorate(player, result.getReturnValue()));
    }
}
