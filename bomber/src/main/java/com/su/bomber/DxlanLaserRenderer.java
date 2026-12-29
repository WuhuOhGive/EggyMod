package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public class DxlanLaserRenderer extends EntityRenderer<DxlanLaserEntity> {
    private static final Identifier TEX = BomberMod.id("textures/entity/dxlan_laser_core.png");
    /** Length of the beam in blocks (mesh is 1 unit long along +Y). */
    private static final float LENGTH = (float) DxlanLaserEntity.RANGE;

    public DxlanLaserRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(DxlanLaserEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        DxPropMesh mesh = DxPropMesh.get("dxlan_laser");
        if (mesh == null) {
            return;
        }
        int frames = Math.max(1, mesh.getFrameCount());
        float elapsed = (entity.age + tickDelta) / 20.0F;
        int frame = MathHelper.clamp((int) (elapsed * 30.0F), 0, frames - 1);
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-entity.getYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F + entity.getPitch()));
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, LENGTH, frame, 1.0F);
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(DxlanLaserEntity entity) {
        return TEX;
    }
}
