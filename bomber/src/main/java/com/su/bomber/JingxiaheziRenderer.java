package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

public class JingxiaheziRenderer extends EntityRenderer<JingxiaheziEntity> {
    /** Mesh is normalised to 1 unit on its longest axis; 1.8 matches 蛋小黑 (20 PMX units * 0.09). */
    private static final float SCALE = 1.8F;

    public JingxiaheziRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(JingxiaheziEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        DxPropMesh mesh = DxPropMesh.get("jingxiahezi");
        if (mesh == null) {
            return;
        }
        int state = entity.getState();
        int frame = -1;
        matrices.push();
        if (state == JingxiaheziEntity.STATE_TRIGGERED) {
            float elapsed = (entity.getTriggeredTicks() + tickDelta) / 20.0F;
            if (elapsed >= JingxiaheziEntity.APPEAR_SECONDS) {
                matrices.pop();
                return;
            }
            frame = (int) (elapsed * 30.0F);
            if (frame >= mesh.getFrameCount()) {
                frame = mesh.getFrameCount() - 1;
            }
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getYaw()));
        } else if (state == JingxiaheziEntity.STATE_FLYING) {
            float spin = (entity.age + tickDelta) * 18.0F;
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getYaw() + spin));
        } else {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getYaw()));
        }
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, SCALE, frame, 1.0F);
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(JingxiaheziEntity entity) {
        return BomberMod.id("textures/entity/jingxiahezi_0.png");
    }
}
