package com.su.bomber;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Renders the sticky bomb: while flying it reuses the tracking bomb mesh, once attached it draws
 * one of the four stack icons (01..04) as a camera-facing billboard above the victim's head.
 */
public class StickyBombRenderer extends EntityRenderer<StickyBombEntity> {

    private static final Identifier[] ICONS = {
            BomberMod.id("textures/entity/sticky_01.png"),
            BomberMod.id("textures/entity/sticky_02.png"),
            BomberMod.id("textures/entity/sticky_03.png"),
            BomberMod.id("textures/entity/sticky_04.png")
    };
    private static final int FULL_BRIGHT = 0x00F000F0;

    public StickyBombRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(StickyBombEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        if (entity.isAttached()) {
            renderIcon(entity, tickDelta, matrices, vertexConsumers, light);
        } else {
            renderFlying(entity, tickDelta, matrices, vertexConsumers, light);
        }
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private void renderFlying(StickyBombEntity entity, float tickDelta, MatrixStack matrices,
                              VertexConsumerProvider vertexConsumers, int light) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }
        float scale = TrackingBombEntity.RENDER_SCALE;
        matrices.push();
        matrices.translate(0.0D, 0.25D, 0.0D);
        float spin = (entity.age + tickDelta) * 42.0F;
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((entity.getId() * 53 % 360) + spin * 0.5F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(spin));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spin * 0.7F));
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, scale, 1.0F);
        matrices.pop();
    }

    private void renderIcon(StickyBombEntity entity, float tickDelta, MatrixStack matrices,
                            VertexConsumerProvider vertexConsumers, int light) {
        int stacks = Math.max(0, Math.min(3, entity.getStacks()));
        Identifier tex = ICONS[stacks];

        // Keep the icon glued to the victim's head even if the entity itself is still at the
        // spot where the bomb stuck (the client also follows the victim each tick).
        Entity victim = entity.getWorld().getEntityById(entity.getVictimId());
        matrices.push();
        if (victim != null) {
            Vec3d target = victim.getLerpedPos(tickDelta);
            Vec3d base = entity.getLerpedPos(tickDelta);
            matrices.translate(target.x - base.x,
                    target.y + victim.getHeight() + StickyBombEntity.ICON_HEIGHT - base.y,
                    target.z - base.z);
        }
        // The bomb model stays stuck on top of the victim's head, with the stack icon above it.
        BombMesh mesh = BombMesh.get();
        if (mesh != null) {
            matrices.push();
            matrices.translate(0.0D, -(StickyBombEntity.ICON_HEIGHT - 0.16D), 0.0D);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((entity.age + tickDelta) * 12.0F));
            mesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, 0.42F, 1.0F);
            matrices.pop();
        }
        matrices.translate(0.0D, 0.22D, 0.0D);
        matrices.multiply(this.dispatcher.getRotation());
        float s = 0.30F;
        // cameraOrientation points +X to screen-left and +Y up, so flip X only to keep the
        // icon upright and unmirrored.
        matrices.scale(-s, s, s);
        Matrix4f mat = matrices.peek().getPositionMatrix();
        Matrix3f nrm = matrices.peek().getNormalMatrix();
        VertexConsumer vc = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(tex));
        vc.vertex(mat, -1.0F, -1.0F, 0.0F).color(255, 255, 255, 255).texture(0.0F, 1.0F)
                .overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(nrm, 0.0F, 0.0F, 1.0F).next();
        vc.vertex(mat, 1.0F, -1.0F, 0.0F).color(255, 255, 255, 255).texture(1.0F, 1.0F)
                .overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(nrm, 0.0F, 0.0F, 1.0F).next();
        vc.vertex(mat, 1.0F, 1.0F, 0.0F).color(255, 255, 255, 255).texture(1.0F, 0.0F)
                .overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(nrm, 0.0F, 0.0F, 1.0F).next();
        vc.vertex(mat, -1.0F, 1.0F, 0.0F).color(255, 255, 255, 255).texture(0.0F, 0.0F)
                .overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(nrm, 0.0F, 0.0F, 1.0F).next();
        matrices.pop();
    }

    @Override
    public Identifier getTexture(StickyBombEntity entity) {
        return BombMesh.TEXTURE;
    }
}
