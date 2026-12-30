package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class DxlanStormRenderer extends EntityRenderer<DxlanStormEntity> {
    private static final ResourceLocation TEX = new ResourceLocation(BomberMod.MOD_ID, "textures/entity/dxlan_storm.png");
    public static final float APPEAR_TICKS = 10.0F;
    private static final float BALL_SCALE = 1.1F;
    private static final float ZONE_SCALE = (float) (DxlanStormEntity.EXPAND_RADIUS * 2.0D);

    public DxlanStormRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(DxlanStormEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        int state = entity.getState();
        int age = entity.tickCount;
        float t = tickDelta;
        String name;
        int frame = -1;
        float scale;
        boolean spin = false;
        if (state == DxlanStormEntity.STATE_BALL) {
            name = "dxlan_storm_ball";
            scale = BALL_SCALE;
            spin = true;
        } else if (state == DxlanStormEntity.STATE_EXPAND) {
            float elapsed = entity.stateElapsed(t);
            if (elapsed < APPEAR_TICKS) {
                name = "dxlan_storm_appear";
                frame = Mth.clamp((int) (elapsed * 16.0F / APPEAR_TICKS), 0, 15);
            } else {
                name = "dxlan_storm_idle";
                int frames = 16;
                DxPropMesh probe = DxPropMesh.get(name);
                if (probe != null) {
                    frames = Math.max(1, probe.getFrameCount());
                }
                frame = ((int) ((elapsed - APPEAR_TICKS) * 1.5F)) % frames;
            }
            scale = ZONE_SCALE;
        } else {
            name = "dxlan_storm_exit";
            float elapsed = entity.stateElapsed(t);
            int frames = 16;
            DxPropMesh probe = DxPropMesh.get(name);
            if (probe != null) {
                frames = Math.max(1, probe.getFrameCount());
            }
            frame = Mth.clamp((int) (elapsed * frames / DxlanStormEntity.EXIT_TICKS), 0, frames - 1);
            scale = ZONE_SCALE;
        }
        DxPropMesh mesh = DxPropMesh.get(name);
        if (mesh == null) {
            return;
        }
        matrices.pushPose();
        if (spin) {
            matrices.mulPose(Axis.YP.rotationDegrees(entity.getYRot() + (age + t) * 16.0F));
        } else {
            // Meshes are floor-normalised (base at local y = 0): sit the zone on the ground.
            matrices.translate(0.0D, 0.02D, 0.0D);
        }
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, scale, frame, 1.0F);
        matrices.popPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DxlanStormEntity entity) {
        return TEX;
    }
}
