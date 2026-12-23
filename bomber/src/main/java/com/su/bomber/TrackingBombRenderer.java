package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

public class TrackingBombRenderer extends EntityRenderer<TrackingBombEntity> {
    public TrackingBombRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(TrackingBombEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }

        // Fixed render scale (constant on the entity).
        float scale = entity.getScale();

        matrices.push();
        // The mesh is centred on its own origin while the entity origin is the bottom of its
        // 0.5-high hitbox. Lift it to the box centre in flight, or to sphere radius (resting on
        // the ground) while it sits waiting for a target, so it never sinks half into the floor.
        double lift = entity.isOnGround() ? TrackingBombEntity.SPHERE_RADIUS * scale : 0.25D;
        matrices.translate(0.0D, lift, 0.0D);
        // Faster spin than the big bomb: reads as a homing projectile.
        float spin = (entity.age + tickDelta) * 42.0F;
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((entity.getId() * 53 % 360) + spin * 0.5F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(spin));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spin * 0.7F));

        mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, scale, 1.0F);
        matrices.pop();

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(TrackingBombEntity entity) {
        return BombMesh.TEXTURE;
    }
}
