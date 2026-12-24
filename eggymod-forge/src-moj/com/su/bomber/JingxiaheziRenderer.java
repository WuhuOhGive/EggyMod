package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class JingxiaheziRenderer extends EntityRenderer<JingxiaheziEntity> {
    /** Mesh is normalised to 1 unit on its longest axis; 1.8 matches 蛋小黑 (20 PMX units * 0.09). */
    private static final float SCALE = 1.8F;

    public JingxiaheziRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(JingxiaheziEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        DxPropMesh mesh = DxPropMesh.get("jingxiahezi");
        if (mesh == null) {
            return;
        }
        int state = entity.getState();
        int frame = -1;
        matrices.pushPose();
        if (state == JingxiaheziEntity.STATE_TRIGGERED) {
            float elapsed = (entity.getTriggeredTicks() + tickDelta) / 20.0F;
            if (elapsed >= JingxiaheziEntity.APPEAR_SECONDS) {
                matrices.popPose();
                return;
            }
            frame = (int) (elapsed * 30.0F);
            if (frame >= mesh.getFrameCount()) {
                frame = mesh.getFrameCount() - 1;
            }
            matrices.mulPose(Axis.YP.rotationDegrees(entity.getYRot()));
        } else if (state == JingxiaheziEntity.STATE_FLYING) {
            float spin = (entity.tickCount + tickDelta) * 18.0F;
            matrices.mulPose(Axis.YP.rotationDegrees(entity.getYRot() + spin));
        } else {
            matrices.mulPose(Axis.YP.rotationDegrees(entity.getYRot()));
        }
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, SCALE, frame, 1.0F);
        matrices.popPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(JingxiaheziEntity entity) {
        return new ResourceLocation(BomberMod.MOD_ID, "textures/entity/jingxiahezi_0.png");
    }
}
