package app.spectra.cosmetics.fabric.mixin;
import app.spectra.cosmetics.fabric.LegacyBadge;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class NameplateMixin {
    @Inject(method = "renderLabelIfPresent", at = @At("HEAD"))
    private void spectraCosmetics$badge(Entity player, String name, double x, double y, double z, int distance, CallbackInfo ci) {
        LegacyBadge.draw(player, name, x, y, z, distance);
    }
}
