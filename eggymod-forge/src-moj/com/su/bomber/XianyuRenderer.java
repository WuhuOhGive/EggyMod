package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class XianyuRenderer extends EntityRenderer<XianyuEntity> {
    private static final float SCALE = 1.25F;

    public XianyuRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(XianyuEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        DxPropMesh mesh = DxPropMesh.get("xianyu");
        if (mesh == null) {
            return;
        }
        matrices.pushPose();
        matrices.translate(0.0D, 0.3D, 0.0D);
        float spin = (entity.tickCount + tickDelta) * 42.0F;
        matrices.mulPose(Axis.YP.rotationDegrees(spin));
        matrices.mulPose(Axis.ZP.rotationDegrees(12.0F));
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, SCALE, -1, 1.0F);
        matrices.popPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(XianyuEntity entity) {
        return new ResourceLocation(BomberMod.MOD_ID, "textures/entity/xianyu.png");
    }
}
