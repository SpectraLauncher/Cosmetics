package app.spectra.cosmetics.fabric.mixin;
import app.spectra.cosmetics.fabric.Cosmetics;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(MinecraftClient.class)
public abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void spectraCosmetics$tick(CallbackInfo ci) { Cosmetics.tick(this); }
}
