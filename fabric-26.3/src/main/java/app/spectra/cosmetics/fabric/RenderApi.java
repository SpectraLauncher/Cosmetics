package app.spectra.cosmetics.fabric;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import java.util.HashMap;
import java.util.Map;

/** Explicit unlit alpha overlay: stable colour even when custom geometry is queued. */
final class RenderApi {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("spectra_cosmetics", "pipeline/emissive"))
                    .withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
                    .withCull(false).withColorTargetState(new com.mojang.renderpearl.api.pipeline.ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withDepthStencilState(RenderPipelines.EYES.getDepthStencilState()).build());
    private static final Map<Identifier, RenderType> EMISSIVE = new HashMap<>();
    static RenderType cutout(Platform.Texture texture, boolean translucent) { return translucent ? RenderTypes.entityTranslucent(texture.id()) : RenderTypes.entityCutout(texture.id()); }
    /** Culls back faces: an inside-out outline hull shows only its rim. */
    static RenderType outline(Platform.Texture texture) { return RenderTypes.entityCutout(texture.id()); }
    static RenderType emissive(Platform.Texture texture) {
        return EMISSIVE.computeIfAbsent(texture.id(), id -> RenderType.create("spectra_emissive", RenderSetup.builder(PIPELINE).withTexture("Sampler0", id).createRenderSetup()));
    }
}
