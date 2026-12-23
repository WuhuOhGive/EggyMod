package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class TrackingBombRenderer extends EntityRenderer<TrackingBombEntity> {
    public TrackingBombRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(TrackingBombEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }

        float scale = entity.getScale();

        matrices.pushPose();
        double lift = entity.onGround() ? TrackingBombEntity.SPHERE_RADIUS * scale : 0.25D;
        matrices.translate(0.0D, lift, 0.0D);
        float spin = (entity.tickCount + tickDelta) * 42.0F;
        matrices.mulPose(Axis.YP.rotationDegrees((entity.getId() * 53 % 360) + spin * 0.5F));
        matrices.mulPose(Axis.XP.rotationDegrees(spin));
        matrices.mulPose(Axis.ZP.rotationDegrees(spin * 0.7F));

        mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, scale, 1.0F);
        matrices.popPose();

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(TrackingBombEntity entity) {
        return BombMesh.TEXTURE;
    }
}
