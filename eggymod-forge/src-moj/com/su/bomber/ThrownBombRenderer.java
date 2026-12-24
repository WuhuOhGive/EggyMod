package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class ThrownBombRenderer extends EntityRenderer<ThrownBombEntity> {
    private static final double SPHERE_RADIUS = 0.3409D;
    private static final double BOX_HALF_HEIGHT = 0.4D;
    public static final float RENDER_SCALE = 2.0F;

    public ThrownBombRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ThrownBombEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }

        float scale = RENDER_SCALE;

        matrices.pushPose();
        if (entity.isSettled()) {
            double restDrop = SPHERE_RADIUS * scale - BOX_HALF_HEIGHT;
            matrices.translate(0.0D, restDrop, 0.0D);
            matrices.mulPose(Axis.YP.rotationDegrees(entity.getRestYaw()));
            matrices.mulPose(Axis.XP.rotationDegrees(88.0F));
        } else {
            float spin = (entity.tickCount + tickDelta) * 26.0F;
            matrices.mulPose(Axis.YP.rotationDegrees((entity.getId() * 37 % 360) + spin * 0.35F));
            matrices.mulPose(Axis.XP.rotationDegrees(spin));
            matrices.mulPose(Axis.ZP.rotationDegrees(spin * 0.4F));
        }

        int packedLight = light;
        int fuse = entity.getFuse();
        if (fuse <= 20 && (fuse / 2) % 2 == 0) {
            packedLight = LightTexture.FULL_BRIGHT;
        }

        mesh.render(matrices, vertexConsumers, packedLight, OverlayTexture.NO_OVERLAY, scale, 1.0F);
        matrices.popPose();

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownBombEntity entity) {
        return BombMesh.TEXTURE;
    }
}
