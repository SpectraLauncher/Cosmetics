package app.spectra.cosmetics.fabric;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.resources.ResourceLocation;
import java.util.HashMap;
import java.util.Map;

/** Explicit unlit alpha overlay: stable colour even when custom geometry is queued. */
final class RenderApi {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
                    .withLocation(ResourceLocation.fromNamespaceAndPath("spectra_cosmetics", "pipeline/emissive"))
                    .withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
                    .withCull(false).withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).build());
    private static final Map<ResourceLocation, RenderType> EMISSIVE = new HashMap<>();
    static RenderType cutout(Platform.Texture texture, boolean translucent) { return translucent ? RenderType.entityTranslucent(texture.id()) : RenderType.entityCutoutNoCull(texture.id()); }
    /** Culls back faces: an inside-out outline hull shows only its rim. */
    static RenderType outline(Platform.Texture texture) { return RenderType.entityCutout(texture.id()); }
    static RenderType emissive(Platform.Texture texture) {
        return EMISSIVE.computeIfAbsent(texture.id(), id -> RenderType.create("spectra_emissive", 256, false, true, PIPELINE,
                        RenderType.CompositeState.builder().setTextureState(new RenderStateShard.TextureStateShard(id, net.minecraft.util.TriState.FALSE, false)).createCompositeState(false)));
    }
}
