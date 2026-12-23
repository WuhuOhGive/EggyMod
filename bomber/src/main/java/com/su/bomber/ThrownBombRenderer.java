package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

public class ThrownBombRenderer extends EntityRenderer<ThrownBombEntity> {
    /** Radius of the bomb sphere as a fraction of the 1-block-tall baked mesh. */
    private static final double SPHERE_RADIUS = 0.3409D;
    /** Half height of the entity's 0.8 x 0.8 bounding box. */
    private static final double BOX_HALF_HEIGHT = 0.4D;
    /** Fixed render size of the thrown ultimate bomb (no longer configurable). */
    public static final float RENDER_SCALE = 2.0F;

    public ThrownBombRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(ThrownBombEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }

        float scale = RENDER_SCALE;

        matrices.push();
        if (entity.isSettled()) {
            // Lying on its side: drop it so the body rests on the ground instead of floating.
            // The sphere radius scales with the render size while the hitbox stays 0.8 wide.
            double restDrop = SPHERE_RADIUS * scale - BOX_HALF_HEIGHT;
            matrices.translate(0.0D, restDrop, 0.0D);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getRestYaw()));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(88.0F));
        } else {
            float spin = (entity.age + tickDelta) * 26.0F;
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((entity.getId() * 37 % 360) + spin * 0.35F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(spin));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spin * 0.4F));
        }

        int packedLight = light;
        int fuse = entity.getFuse();
        if (fuse <= 20 && (fuse / 2) % 2 == 0) {
            packedLight = LightmapTextureManager.MAX_LIGHT_COORDINATE;
        }

        mesh.render(matrices, vertexConsumers, packedLight, OverlayTexture.DEFAULT_UV, scale, 1.0F);
        matrices.pop();

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(ThrownBombEntity entity) {
        return BombMesh.TEXTURE;
    }
}
