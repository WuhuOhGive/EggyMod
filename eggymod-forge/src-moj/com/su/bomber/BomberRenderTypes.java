package com.su.bomber;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Builds the one custom RenderType the bomber package needs, from inside a RenderStateShard
 * subclass where the vanilla shard constants and nested shard types are accessible.
 */
final class BomberRenderTypes extends RenderStateShard {

    private BomberRenderTypes() {
        super("bomber_unused", null, null);
    }

    /**
     * Same phases as vanilla's {@code getEntityCutoutNoCull} (cutout alpha test, no culling,
     * lightmap + overlay), except the texture is bound with bilinear filtering (blur=true).
     */
    static RenderType.CompositeState bombState(ResourceLocation texture) {
        return RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                .setTextureState(new TextureStateShard(texture, true, false))
                .setTransparencyState(NO_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(OVERLAY)
                .createCompositeState(true);
    }

    /**
     * Alpha-blended variant for the 蛋小蓝 skill props: textures carry semi-transparent pixels
     * and per-frame opacity tracks, so the cutout alpha test would drop/lose that transparency.
     * Same phases as vanilla {@code entityTranslucent} (no culling, bilinear texture, lightmap +
     * overlay).
     */
    static RenderType.CompositeState propStateTranslucent(ResourceLocation texture) {
        return RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                .setTextureState(new TextureStateShard(texture, true, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(OVERLAY)
                .createCompositeState(true);
    }
}
