package app.spectra.cosmetics.fabric.mixin;

import app.spectra.cosmetics.fabric.Cosmetics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerSkin;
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
    @Unique private static boolean spectraCosmetics$asking;

    @Inject(method = "getSkin", at = @At("HEAD"), cancellable = true)
    private void spectraCosmetics$cape(CallbackInfoReturnable<PlayerSkin> cir) {
        if (spectraCosmetics$asking) return;
        Object cape = Cosmetics.cape(this);
        if (cape == null) return;
        PlayerSkin skin;
        spectraCosmetics$asking = true;
        try { skin = ((AbstractClientPlayer) (Object) this).getSkin(); }
        finally { spectraCosmetics$asking = false; }
        ClientAsset.ResourceTexture texture = new ClientAsset.ResourceTexture((ResourceLocation) cape, (ResourceLocation) cape);
        cir.setReturnValue(new PlayerSkin(skin.body(), texture, texture, skin.model(), skin.secure()));
    }
}
