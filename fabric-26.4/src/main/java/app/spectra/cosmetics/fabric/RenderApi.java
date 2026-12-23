package app.spectra.cosmetics.fabric;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import java.util.HashMap;
import java.util.Map;

/** Explicit unlit alpha overlay: stable colour even when custom geometry is queued. */
final class RenderApi {
    /** The game's glowing-eyes pass, unculled and outside the transparency sorting, as before 26.4. */
    private static final EntityRenderPipelineVariant VARIANT = new EntityRenderPipelineVariant("spectra_emissive",
            EntityRenderPipelineVariant.EYES.nonOitColorTargetState(), EntityRenderPipelineVariant.EYES.nonOitDepthStencilState(),
            EntityRenderPipelineVariant.Lighting.NONE, false, false, false, false, false, true, false, false, false);
    private static final RenderPipeline PIPELINE = RenderPipelines.entity(new RenderPipelines.EntityParameters(VARIANT, null));
    private static final Map<Identifier, RenderType> EMISSIVE = new HashMap<>();
    static RenderType cutout(Platform.Texture texture, boolean translucent) { return translucent ? RenderTypes.entityTranslucent(texture.id()) : RenderTypes.entityCutout(texture.id()); }
    /** Culls back faces: an inside-out outline hull shows only its rim. */
    static RenderType outline(Platform.Texture texture) { return RenderTypes.entityCutout(texture.id()); }
    static RenderType emissive(Platform.Texture texture) {
        return EMISSIVE.computeIfAbsent(texture.id(), id -> RenderType.create("spectra_emissive", RenderSetup.nonOitBuilder(PIPELINE).withTexture("Sampler0", id).createRenderSetup()));
    }
}
