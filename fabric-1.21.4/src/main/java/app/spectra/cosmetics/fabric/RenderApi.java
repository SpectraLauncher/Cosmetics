package app.spectra.cosmetics.fabric;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import java.util.HashMap;
import java.util.Map;

/** Full colour glow: ignore both world light and directional/overlay shading. */
final class RenderApi extends RenderType {
    private static final Map<ResourceLocation, RenderType> EMISSIVE = new HashMap<>();
    private RenderApi() { super("spectra_unused", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, () -> {}, () -> {}); }
    static RenderType cutout(Platform.Texture texture, boolean translucent) { return translucent ? RenderType.entityTranslucent(texture.id()) : RenderType.entityCutoutNoCull(texture.id()); }
    /** Culls back faces: an inside-out outline hull shows only its rim. */
    static RenderType outline(Platform.Texture texture) { return RenderType.entityCutout(texture.id()); }
    static RenderType emissive(Platform.Texture texture) {
        return EMISSIVE.computeIfAbsent(texture.id(), id -> create("spectra_emissive",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
                CompositeState.builder().setShaderState(RENDERTYPE_EYES_SHADER)
                        .setTextureState(new TextureStateShard(id, net.minecraft.util.TriState.FALSE, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false)));
    }
}
