package com.su.bomber;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the bomb item with the same baked 3D mesh as the thrown entity. Vanilla has already
 * applied the json display transform and translate(-0.5,-0.5,-0.5), so undo the centring first.
 */
public final class BombItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final float PIXEL = 1.0F / 16.0F;
    private static final float HOLD_SCALE = 1.0F;

    public BombItemRenderer() {
        super(null, null);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext mode, PoseStack matrices,
                             MultiBufferSource vertexConsumers, int light, int overlay) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }

        matrices.pushPose();
        matrices.translate(0.5F, 0.5F, 0.5F);

        if (isHand(mode)) {
            matrices.translate(BomberConfig.holdOffsetX * PIXEL,
                    BomberConfig.holdOffsetY * PIXEL,
                    BomberConfig.holdOffsetZ * PIXEL);
            if (BomberConfig.holdRotX != 0.0F) {
                matrices.mulPose(Axis.XP.rotationDegrees(BomberConfig.holdRotX));
            }
            if (BomberConfig.holdRotY != 0.0F) {
                matrices.mulPose(Axis.YP.rotationDegrees(BomberConfig.holdRotY));
            }
            if (BomberConfig.holdRotZ != 0.0F) {
                matrices.mulPose(Axis.ZP.rotationDegrees(BomberConfig.holdRotZ));
            }
            matrices.scale(HOLD_SCALE, HOLD_SCALE, HOLD_SCALE);
        }

        mesh.render(matrices, vertexConsumers, light, overlay, 1.0F, 1.0F);
        matrices.popPose();
    }

    private static boolean isHand(ItemDisplayContext mode) {
        return mode == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || mode == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }
}
