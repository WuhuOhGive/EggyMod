package com.su.eggymod.mixin;

import com.su.eggymod.AnimSpeed;

/**
 * Applies {@link AnimSpeed} to MmdSkin's model update loop.
 *
 * <p>{@code BaseModelInstance.update()} computes the frame delta and hands it to {@code onUpdate};
 * scaling that one float speeds up or slows down every layer of this particular model for the
 * ticks the basic-attack clip is playing. The mixin only touches the local delta variable, so the
 * native engine keeps its own physics and state machine untouched.</p>
 */
@org.spongepowered.asm.mixin.Mixin(targets = "com.shiroha.mmdskin.render.backend.BaseModelInstance")
public abstract class AnimSpeedMixin {

    @org.spongepowered.asm.mixin.Shadow
    protected String modelDir;

    @org.spongepowered.asm.mixin.injection.ModifyVariable(
            method = "update",
            at = @org.spongepowered.asm.mixin.injection.At("STORE"),
            index = 3)
    private float eggymod$attackAnimSpeed(float delta) {
        float factor = AnimSpeed.factorFor(this.modelDir);
        if (Math.abs(factor - 1.0F) < 0.01F) {
            return delta;
        }
        return delta * factor;
    }
}
