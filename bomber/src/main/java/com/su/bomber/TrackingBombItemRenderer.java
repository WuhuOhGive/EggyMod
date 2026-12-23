package com.su.bomber;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;

/**
 * Same baked 3D mesh as the plain bomb, scaled by the fixed {@link TrackingBombEntity#RENDER_SCALE}
 * in every view. As in {@link BombItemRenderer}, vanilla has already applied the json display
 * transform and {@code translate(-0.5,-0.5,-0.5)}; undo the centring first, never apply display again.
 */
@Environment(EnvType.CLIENT)
public final class TrackingBombItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }

        matrices.push();
        matrices.translate(0.5F, 0.5F, 0.5F);
        float scale = TrackingBombEntity.RENDER_SCALE;
        matrices.scale(scale, scale, scale);
        mesh.render(matrices, vertexConsumers, light, overlay, 1.0F, 1.0F);
        matrices.pop();
    }
}
