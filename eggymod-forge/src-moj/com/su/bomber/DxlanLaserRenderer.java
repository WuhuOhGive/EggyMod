package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class DxlanLaserRenderer extends EntityRenderer<DxlanLaserEntity> {
    private static final ResourceLocation TEX = new ResourceLocation(BomberMod.MOD_ID, "textures/entity/dxlan_laser_core.png");
    private static final float LENGTH = (float) DxlanLaserEntity.RANGE;

    public DxlanLaserRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(DxlanLaserEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        DxPropMesh mesh = DxPropMesh.get("dxlan_laser");
        if (mesh == null) {
            return;
        }
        int frames = Math.max(1, mesh.getFrameCount());
        float elapsed = (entity.tickCount + tickDelta) / 20.0F;
        int frame = Mth.clamp((int) (elapsed * 30.0F), 0, frames - 1);
        matrices.pushPose();
        matrices.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
        matrices.mulPose(Axis.XP.rotationDegrees(90.0F + entity.getXRot()));
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, LENGTH, frame, 1.0F);
        matrices.popPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DxlanLaserEntity entity) {
        return TEX;
    }
}
