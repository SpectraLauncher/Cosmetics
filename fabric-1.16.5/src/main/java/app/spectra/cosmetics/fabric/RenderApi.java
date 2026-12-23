package app.spectra.cosmetics.fabric;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import java.util.HashMap;
import java.util.Map;

/** 1.18 has no entityTranslucentEmissive factory. Use the unlit eyes shader with alpha blending. */
final class RenderApi extends RenderType {
    private static final Map<ResourceLocation, RenderType> EMISSIVE = new HashMap<>();
    private RenderApi() { super("spectra_unused", DefaultVertexFormat.NEW_ENTITY, 7, 256, false, true, () -> {}, () -> {}); }
    static RenderType emissive(Platform.Texture texture) {
        return EMISSIVE.computeIfAbsent(texture.id(), id -> create("spectra_emissive",
                DefaultVertexFormat.NEW_ENTITY, 7, 256, false, true,
                CompositeState.builder()
                        .setTextureState(new TextureStateShard(id, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false)));
    }
}
