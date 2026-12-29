package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class DxlanCubeRenderer extends EntityRenderer<DxlanCubeEntity> {
    private static final ResourceLocation TEX = new ResourceLocation(BomberMod.MOD_ID, "textures/entity/dxlan_cube.png");

    public DxlanCubeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(DxlanCubeEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        DxPropMesh mesh = DxPropMesh.get("dxlan_cube");
        if (mesh == null) {
            return;
        }
        float scale = entity.getScale();
        float t = entity.tickCount + tickDelta;
        matrices.pushPose();
        matrices.mulPose(Axis.YP.rotationDegrees(entity.getYRot() + t * 14.0F));
        matrices.mulPose(Axis.XP.rotationDegrees(t * 9.0F));
        matrices.translate(0.0D, -scale * 0.5D, 0.0D);
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, scale, -1, 1.0F);
        matrices.popPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DxlanCubeEntity entity) {
        return TEX;
    }
}
