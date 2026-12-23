package com.su.bomber;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Draws the bomb item with the same baked 3D mesh as the thrown entity.
 *
 * <p>Switched on by {@code "parent": "builtin/entity"} in models/item/bomb.json: vanilla then
 * hands the GUI slot, hotbar, both hands and dropped-item rendering to this renderer. Every
 * per-view transform (scale, rotation, translation) lives in that json's {@code display} block.
 * Vanilla's ItemRenderer applies those transforms and then shifts the origin by
 * {@code translate(-0.5,-0.5,-0.5)} before invoking us, because vanilla item models sit in
 * the {@code [0,1]^3} corner box. Our baked mesh is already centred on its own origin, so we
 * undo that half block with {@code translate(+0.5)} before drawing (and before the player's
 * hand tuning). Do NOT apply the display transform again here: that pushes the model half a
 * block out and, in first person, through the near plane ("hole cut into the bomb").</p>
 *
 * <p>The hand tuning (F8 screen / {@code config/bomber.properties}) is applied in model
 * space on top of what the json already does, to the four hand modes only: first/third
 * person, left/right. GUI slots, ground items, item frames and head wear stay stock.</p>
 */
@Environment(EnvType.CLIENT)
public final class BombItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    /** One Minecraft model pixel: 1/16 of a block. */
    private static final float PIXEL = 1.0F / 16.0F;
    /** Fixed held-item size multiplier on top of the json display scale (1.0 = as authored). */
    private static final float HOLD_SCALE = 1.0F;

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        BombMesh mesh = BombMesh.get();
        if (mesh == null) {
            return;
        }

        matrices.push();
        // Undo vanilla's translate(-0.5,-0.5,-0.5): the mesh is centred on 0, not cornered in [0,1]^3.
        matrices.translate(0.5F, 0.5F, 0.5F);

        if (isHand(mode)) {
            // Hand tuning: offset in model pixels, then X/Y/Z rotation, then scale around the centre.
            matrices.translate(BomberConfig.holdOffsetX * PIXEL,
                    BomberConfig.holdOffsetY * PIXEL,
                    BomberConfig.holdOffsetZ * PIXEL);
            if (BomberConfig.holdRotX != 0.0F) {
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(BomberConfig.holdRotX));
            }
            if (BomberConfig.holdRotY != 0.0F) {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(BomberConfig.holdRotY));
            }
            if (BomberConfig.holdRotZ != 0.0F) {
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(BomberConfig.holdRotZ));
            }
            matrices.scale(HOLD_SCALE, HOLD_SCALE, HOLD_SCALE);
        }

        // Mesh is one block tall at scale 1; the display json and HOLD_SCALE shrink it further.
        mesh.render(matrices, vertexConsumers, light, overlay, 1.0F, 1.0F);
        matrices.pop();
    }

    private static boolean isHand(ModelTransformationMode mode) {
        return mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;
    }
}
