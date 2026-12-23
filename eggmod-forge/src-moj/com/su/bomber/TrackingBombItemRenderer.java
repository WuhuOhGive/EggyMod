package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class TrackingBombItemRenderer extends BlockEntityWithoutLevelRenderer {

    public TrackingBombItemRenderer() {
        super(null, null);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext mode, PoseStack matrices,
                             MultiBufferSource vertexConsumers, int light, int overlay) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }

        matrices.pushPose();
        matrices.translate(0.5F, 0.5F, 0.5F);
        float scale = TrackingBombEntity.RENDER_SCALE;
        matrices.scale(scale, scale, scale);
        mesh.render(matrices, vertexConsumers, light, overlay, 1.0F, 1.0F);
        matrices.popPose();
    }
}
