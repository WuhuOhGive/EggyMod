package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public class DxlanStormRenderer extends EntityRenderer<DxlanStormEntity> {
    private static final Identifier TEX = BomberMod.id("textures/entity/dxlan_storm.png");
    /** Ticks the unfold clip lasts (0.5 s). */
    public static final float APPEAR_TICKS = 10.0F;
    private static final float BALL_SCALE = 1.1F;
    /** Unfolded zone is 2 * EXPAND_RADIUS across. */
    private static final float ZONE_SCALE = (float) (DxlanStormEntity.EXPAND_RADIUS * 2.0D);

    public DxlanStormRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(DxlanStormEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        int state = entity.getState();
        int age = entity.age;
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
                frame = MathHelper.clamp((int) (elapsed * 16.0F / APPEAR_TICKS), 0, 15);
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
            frame = MathHelper.clamp((int) (elapsed * frames / DxlanStormEntity.EXIT_TICKS), 0, frames - 1);
            scale = ZONE_SCALE;
        }
        DxPropMesh mesh = DxPropMesh.get(name);
        if (mesh == null) {
            return;
        }
        matrices.push();
        if (spin) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getYaw() + (age + t) * 16.0F));
        } else {
            // Meshes are floor-normalised (base at local y = 0): sit the zone on the ground.
            matrices.translate(0.0D, 0.02D, 0.0D);
        }
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, scale, frame, 1.0F);
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(DxlanStormEntity entity) {
        return TEX;
    }
}
