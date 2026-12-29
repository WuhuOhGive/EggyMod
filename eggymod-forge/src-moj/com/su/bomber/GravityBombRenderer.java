package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class GravityBombRenderer extends EntityRenderer<GravityBombEntity> {
    private static final ResourceLocation TEX = new ResourceLocation(BomberMod.MOD_ID, "textures/entity/dxlan_grav_core.png");
    public static final float APPEAR_TICKS = 6.0F;
    private static final float SCALE = 2.6F;

    public GravityBombRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(GravityBombEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        if (entity.getState() == GravityBombEntity.STATE_EXPLODING) {
            DxPropMesh mesh = DxPropMesh.get("dxlan_grav_exit");
            if (mesh == null) {
                return;
            }
            float elapsed = (entity.tickCount - entity.getStateAt() + tickDelta) / 20.0F;
            int frame = Mth.clamp((int) (elapsed * 30.0F), 0, Math.max(0, mesh.getFrameCount() - 1));
            draw(entity, matrices, vertexConsumers, light, mesh, frame);
        } else {
            float age = entity.tickCount + tickDelta;
            if (age < APPEAR_TICKS) {
                DxPropMesh mesh = DxPropMesh.get("dxlan_grav_appear");
                if (mesh == null) {
                    return;
                }
                int frame = Mth.clamp((int) (age * 10.0F / APPEAR_TICKS), 0, Math.max(0, mesh.getFrameCount() - 1));
                draw(entity, matrices, vertexConsumers, light, mesh, frame);
            } else {
                DxPropMesh mesh = DxPropMesh.get("dxlan_grav_idle");
                if (mesh == null) {
                    return;
                }
                int frames = Math.max(1, mesh.getFrameCount());
                int f = (int) ((age - APPEAR_TICKS) * 1.5F);
                int frame = ((f % frames) + frames) % frames;
                draw(entity, matrices, vertexConsumers, light, mesh, frame);
            }
        }
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private void draw(GravityBombEntity entity, PoseStack matrices, MultiBufferSource vertexConsumers,
                      int light, DxPropMesh mesh, int frame) {
        matrices.pushPose();
        matrices.mulPose(Axis.YP.rotationDegrees(entity.getYRot()));
        matrices.translate(0.0D, -SCALE * 0.5D, 0.0D);
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, SCALE, frame, 1.0F);
        matrices.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(GravityBombEntity entity) {
        return TEX;
    }
}
