package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

public class XianyuRenderer extends EntityRenderer<XianyuEntity> {
    private static final float SCALE = 1.25F;

    public XianyuRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(XianyuEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        DxPropMesh mesh = DxPropMesh.get("xianyu");
        if (mesh == null) {
            return;
        }
        matrices.push();
        matrices.translate(0.0D, 0.3D, 0.0D);
        float spin = (entity.age + tickDelta) * 42.0F;
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spin));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(12.0F));
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, SCALE, -1, 1.0F);
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(XianyuEntity entity) {
        return BomberMod.id("textures/entity/xianyu.png");
    }
}
