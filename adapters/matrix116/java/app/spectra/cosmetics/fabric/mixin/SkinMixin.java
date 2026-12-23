package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.Cosmetics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A Spectra cape is the player's own cape: the game sways it and makes it the elytra.
 * Asked first and late in the order, it stands in for a Mojang cape or another mod's.
 */
@Mixin(value = AbstractClientPlayer.class, priority = 2000)
public abstract class SkinMixin {
    @Inject(method = {"getCloakTextureLocation", "getElytraTextureLocation"}, at = @At("HEAD"), cancellable = true)
    private void spectraCosmetics$cape(CallbackInfoReturnable<ResourceLocation> cir) {
        Object cape = Cosmetics.cape(this);
        if (cape != null) cir.setReturnValue((ResourceLocation) cape);
    }
}
