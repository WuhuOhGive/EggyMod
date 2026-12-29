package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

public class DxlanCubeRenderer extends EntityRenderer<DxlanCubeEntity> {
    private static final Identifier TEX = BomberMod.id("textures/entity/dxlan_cube.png");

    public DxlanCubeRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(DxlanCubeEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        DxPropMesh mesh = DxPropMesh.get("dxlan_cube");
        if (mesh == null) {
            return;
        }
        float scale = entity.getScale();
        float t = entity.age + tickDelta;
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getYaw() + t * 14.0F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t * 9.0F));
        matrices.translate(0.0D, -scale * 0.5D, 0.0D);
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, scale, -1, 1.0F);
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(DxlanCubeEntity entity) {
        return TEX;
    }
}
