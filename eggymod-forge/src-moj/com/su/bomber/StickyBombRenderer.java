package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Sticky bomb renderer: tracking-bomb mesh in flight, stack icon billboard once attached. */
public class StickyBombRenderer extends EntityRenderer<StickyBombEntity> {

    private static final ResourceLocation[] ICONS = {
            new ResourceLocation("bomber", "textures/entity/sticky_01.png"),
            new ResourceLocation("bomber", "textures/entity/sticky_02.png"),
            new ResourceLocation("bomber", "textures/entity/sticky_03.png"),
            new ResourceLocation("bomber", "textures/entity/sticky_04.png")
    };
    private static final int FULL_BRIGHT = 0x00F000F0;

    public StickyBombRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(StickyBombEntity entity, float yaw, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light) {
        if (entity.isAttached()) {
            renderIcon(entity, tickDelta, matrices, vertexConsumers, light);
        } else {
            renderFlying(entity, tickDelta, matrices, vertexConsumers, light);
        }
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private void renderFlying(StickyBombEntity entity, float tickDelta, PoseStack matrices,
                              MultiBufferSource vertexConsumers, int light) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }
        float scale = TrackingBombEntity.RENDER_SCALE;
        matrices.pushPose();
        matrices.translate(0.0D, 0.25D, 0.0D);
        float spin = (entity.tickCount + tickDelta) * 42.0F;
        matrices.mulPose(Axis.YP.rotationDegrees((entity.getId() * 53 % 360) + spin * 0.5F));
        matrices.mulPose(Axis.XP.rotationDegrees(spin));
        matrices.mulPose(Axis.ZP.rotationDegrees(spin * 0.7F));
        mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, scale, 1.0F);
        matrices.popPose();
    }

    private void renderIcon(StickyBombEntity entity, float tickDelta, PoseStack matrices,
                            MultiBufferSource vertexConsumers, int light) {
        int stacks = Math.max(0, Math.min(3, entity.getStacks()));
        ResourceLocation tex = ICONS[stacks];

        Entity victim = entity.level().getEntity(entity.getVictimId());
        matrices.pushPose();
        if (victim != null) {
            Vec3 target = victim.getPosition(tickDelta);
            Vec3 base = entity.getPosition(tickDelta);
            matrices.translate(target.x - base.x,
                    target.y + victim.getBbHeight() + StickyBombEntity.ICON_HEIGHT - base.y,
                    target.z - base.z);
        }
        // The bomb model stays stuck on top of the victim's head, with the stack icon above it.
        BombMesh mesh = BombMesh.get();
        if (mesh != null) {
            matrices.pushPose();
            matrices.translate(0.0D, -(StickyBombEntity.ICON_HEIGHT - 0.16D), 0.0D);
            matrices.mulPose(Axis.YP.rotationDegrees((entity.tickCount + tickDelta) * 12.0F));
            mesh.render(matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY, 0.42F, 1.0F);
            matrices.popPose();
        }
        matrices.translate(0.0D, 0.22D, 0.0D);
        matrices.mulPose(this.entityRenderDispatcher.cameraOrientation());
        float s = 0.30F;
        // cameraOrientation points +X to screen-left and +Y up, so flip X only to keep the
        // icon upright and unmirrored.
        matrices.scale(-s, s, s);
        Matrix4f mat = matrices.last().pose();
        Matrix3f nrm = matrices.last().normal();
        VertexConsumer vc = vertexConsumers.getBuffer(RenderType.entityCutoutNoCull(tex));
        vc.vertex(mat, -1.0F, -1.0F, 0.0F).color(255, 255, 255, 255).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nrm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, 1.0F, -1.0F, 0.0F).color(255, 255, 255, 255).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nrm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, 1.0F, 1.0F, 0.0F).color(255, 255, 255, 255).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nrm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -1.0F, 1.0F, 0.0F).color(255, 255, 255, 255).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nrm, 0.0F, 0.0F, 1.0F).endVertex();
        matrices.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(StickyBombEntity entity) {
        return BombMesh.TEXTURE;
    }
}
