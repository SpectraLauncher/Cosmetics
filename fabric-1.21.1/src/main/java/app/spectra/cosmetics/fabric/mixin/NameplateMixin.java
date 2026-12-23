package app.spectra.cosmetics.fabric.mixin;
import app.spectra.cosmetics.fabric.Nameplate;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
@Mixin(EntityRenderer.class)
public abstract class NameplateMixin {
    @ModifyVariable(method = "renderNameTag", at = @At("HEAD"), argsOnly = true)
    private Component spectraCosmetics$badge(Component label, Entity player, Component original,
            PoseStack matrices, MultiBufferSource buffers, int light, float partialTick) {
        return (Component) Nameplate.decorate(player, label);
    }
}
