package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public class GravityBombRenderer extends EntityRenderer<GravityBombEntity> {
    private static final Identifier TEX = BomberMod.id("textures/entity/dxlan_grav_core.png");
    /** Ticks the appear clip lasts (0.3 s). */
    public static final float APPEAR_TICKS = 6.0F;
    private static final float SCALE = 2.6F;

    public GravityBombRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(GravityBombEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        String name;
        int frame;
        if (entity.getState() == GravityBombEntity.STATE_EXPLODING) {
            name = "dxlan_grav_exit";
            DxPropMesh mesh = DxPropMesh.get(name);
            if (mesh == null) {
                return;
            }
            float elapsed = (entity.age - entity.getStateAt() + tickDelta) / 20.0F;
            frame = MathHelper.clamp((int) (elapsed * 30.0F), 0, Math.max(0, mesh.getFrameCount() - 1));
            draw(entity, tickDelta, matrices, vertexConsumers, light, mesh, frame);
            super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
            return;
        }
        float age = entity.age + tickDelta;
        if (age < APPEAR_TICKS) {
            name = "dxlan_grav_appear";
            DxPropMesh mesh = DxPropMesh.get(name);
            if (mesh == null) {
                return;
            }
            frame = MathHelper.clamp((int) (age * 10.0F / APPEAR_TICKS), 0, Math.max(0, mesh.getFrameCount() - 1));
            draw(entity, tickDelta, matrices, vertexConsumers, light, mesh, frame);
        } else {
            name = "dxlan_grav_idle";
            DxPropMesh mesh = DxPropMesh.get(name);
            if (mesh == null) {
                return;
            }
            int frames = Math.max(1, mesh.getFrameCount());
            int f = (int) ((age - APPEAR_TICKS) * 1.5F);
            frame = ((f % frames) + frames) % frames;
            draw(entity, tickDelta, matrices, vertexConsumers, light, mesh, frame);
        }
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private void draw(GravityBombEntity entity, float tickDelta, MatrixStack matrices,
                      VertexConsumerProvider vertexConsumers, int light, DxPropMesh mesh, int frame) {
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getYaw()));
        matrices.translate(0.0D, -SCALE * 0.5D, 0.0D);
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, SCALE, frame, 1.0F);
        matrices.pop();
    }

    @Override
    public Identifier getTexture(GravityBombEntity entity) {
        return TEX;
    }
}
