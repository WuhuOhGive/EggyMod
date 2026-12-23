package com.su.eggmod.mixin;

import com.su.eggmod.DevilEgg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 魔鬼蛋 mode locks the hotbar: the mouse wheel must not change the selected slot either.
 * Number keys are already swallowed in {@code KeyBindingMixin}; this closes the wheel path
 * ({@code PlayerInventory.scrollInHotbar(double)}), so the selected slot stays where it was.
 */
@Mixin(targets = "net.minecraft.world.entity.player.Inventory")
public abstract class PlayerInventoryMixin {

    @Inject(method = "m_35988_(D)V", at = @At("HEAD"), cancellable = true)
    private void eggmod$noScrollHotbar(double scrollAmount, CallbackInfo ci) {
        if (DevilEgg.active()) {
            ci.cancel();
        }
    }
}
